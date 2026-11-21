//! Truy vấn SQL cho nhật ký đổ xăng.

use rusqlite::{Connection, OptionalExtension, params};

use super::{
    logic::{Fill, check_amount, clean, stats},
    model::{FuelInput, FuelLog, FuelStats, LastFuel},
};
use crate::{
    core::{
        error::{AppError, AppResult},
        flow::Flow,
    },
    features::transactions::repo as transactions,
};

pub fn get(conn: &Connection, transaction_id: i64) -> AppResult<Option<FuelLog>> {
    Ok(conn
        .query_row(
            "SELECT transaction_id, price_per_liter, milli_liters, odometer_km
             FROM fuel_logs WHERE transaction_id = ?1",
            params![transaction_id],
            |r| {
                Ok(FuelLog {
                    transaction_id: r.get(0)?,
                    price_per_liter: r.get(1)?,
                    milli_liters: r.get(2)?,
                    odometer_km: r.get(3)?,
                })
            },
        )
        .optional()?)
}

/// Ghi (hoặc thay) nhật ký đổ xăng của một khoản chi. Số lít bỏ trống thì tính từ số tiền và giá.
pub fn set(conn: &Connection, transaction_id: i64, input: &FuelInput) -> AppResult<FuelLog> {
    let tx = transactions::get(conn, transaction_id)?;
    if tx.kind != Flow::Expense {
        return Err(AppError::InvalidInput("fuel needs an expense".into()));
    }
    check_amount(tx.amount)?;
    let (price, milli, km) = clean(input, tx.amount)?;
    conn.execute(
        "INSERT INTO fuel_logs (transaction_id, price_per_liter, milli_liters, odometer_km)
         VALUES (?1, ?2, ?3, ?4)
         ON CONFLICT (transaction_id) DO UPDATE SET
            price_per_liter = excluded.price_per_liter, milli_liters = excluded.milli_liters,
            odometer_km = excluded.odometer_km",
        params![transaction_id, price, milli, km],
    )?;
    get(conn, transaction_id)?
        .ok_or_else(|| AppError::NotFound(format!("fuel log {transaction_id}")))
}

/// Bỏ nhật ký đổ xăng của một giao dịch (giao dịch giữ nguyên).
pub fn clear(conn: &Connection, transaction_id: i64) -> AppResult<()> {
    conn.execute(
        "DELETE FROM fuel_logs WHERE transaction_id = ?1",
        params![transaction_id],
    )?;
    Ok(())
}

/// Lần đổ xăng gần nhất có ghi giá; bỏ qua giao dịch `exclude` (đang sửa).
pub fn last(conn: &Connection, exclude: Option<i64>) -> AppResult<Option<LastFuel>> {
    Ok(conn
        .query_row(
            "SELECT f.price_per_liter, t.occurred_at
             FROM fuel_logs f JOIN transactions t ON t.id = f.transaction_id
             WHERE (?1 IS NULL OR f.transaction_id <> ?1)
             ORDER BY t.occurred_at DESC, t.id DESC LIMIT 1",
            params![exclude],
            |r| {
                Ok(LastFuel {
                    price_per_liter: r.get(0)?,
                    occurred_at: r.get(1)?,
                })
            },
        )
        .optional()?)
}

/// Thống kê các lần đổ trong `[from, to)`.
pub fn stats_in(conn: &Connection, from: i64, to: i64) -> AppResult<FuelStats> {
    let mut stmt = conn.prepare(
        "SELECT t.occurred_at, t.amount, f.milli_liters, f.odometer_km
         FROM fuel_logs f JOIN transactions t ON t.id = f.transaction_id
         WHERE t.occurred_at >= ?1 AND t.occurred_at < ?2
         ORDER BY t.occurred_at",
    )?;
    let fills = stmt
        .query_map(params![from, to], |r| {
            Ok(Fill {
                occurred_at: r.get(0)?,
                amount: r.get(1)?,
                milli_liters: r.get(2)?,
                odometer_km: r.get(3)?,
            })
        })?
        .collect::<Result<Vec<_>, _>>()?;
    Ok(stats(&fills))
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::core::db::open_in_memory;

    fn setup() -> Connection {
        let conn = open_in_memory().unwrap();
        conn.execute(
            "INSERT INTO accounts (name, kind, created_at, updated_at) VALUES ('A', 'cash', 1, 1)",
            [],
        )
        .unwrap();
        conn
    }

    fn tx(conn: &Connection, kind: &str, amount: i64, at: i64) -> i64 {
        conn.execute(
            "INSERT INTO transactions (account_id, kind, amount, occurred_at, created_at, updated_at)
             VALUES (1, ?1, ?2, ?3, 1, 1)",
            params![kind, amount, at],
        )
        .unwrap();
        conn.last_insert_rowid()
    }

    fn input(price: i64, km: Option<i64>) -> FuelInput {
        FuelInput {
            price_per_liter: price,
            milli_liters: None,
            odometer_km: km,
        }
    }

    #[test]
    fn set_get_replace_and_clear() {
        let conn = setup();
        let t = tx(&conn, "expense", 60_000, 10);
        let log = set(&conn, t, &input(21_350, Some(5_000))).unwrap();
        assert_eq!(
            (log.price_per_liter, log.milli_liters, log.odometer_km),
            (21_350, 2_810, Some(5_000))
        );
        let replaced = set(&conn, t, &input(22_000, None)).unwrap();
        assert_eq!(
            (replaced.price_per_liter, replaced.odometer_km),
            (22_000, None)
        );
        clear(&conn, t).unwrap();
        assert_eq!(get(&conn, t).unwrap(), None);
    }

    #[test]
    fn needs_an_existing_expense() {
        let conn = setup();
        let income = tx(&conn, "income", 100, 1);
        assert_eq!(
            set(&conn, income, &input(1, None)).unwrap_err().code(),
            "invalid_input"
        );
        assert_eq!(
            set(&conn, 99, &input(1, None)).unwrap_err().code(),
            "not_found"
        );
        let expense = tx(&conn, "expense", 100, 1);
        assert_eq!(
            set(&conn, expense, &input(0, None)).unwrap_err().code(),
            "invalid_input"
        );
    }

    #[test]
    fn last_price_skips_the_transaction_being_edited() {
        let conn = setup();
        assert_eq!(last(&conn, None).unwrap(), None);
        let a = tx(&conn, "expense", 50_000, 100);
        let b = tx(&conn, "expense", 60_000, 200);
        set(&conn, a, &input(20_000, None)).unwrap();
        set(&conn, b, &input(21_000, None)).unwrap();
        assert_eq!(last(&conn, None).unwrap().unwrap().price_per_liter, 21_000);
        assert_eq!(
            last(&conn, Some(b)).unwrap().unwrap().price_per_liter,
            20_000
        );
        assert_eq!(last(&conn, Some(b)).unwrap().unwrap().occurred_at, 100);
    }

    #[test]
    fn deleting_the_transaction_removes_its_log() {
        let conn = setup();
        let t = tx(&conn, "expense", 50_000, 1);
        set(&conn, t, &input(20_000, None)).unwrap();
        conn.execute("DELETE FROM transactions WHERE id = ?1", params![t])
            .unwrap();
        let left: i64 = conn
            .query_row("SELECT COUNT(*) FROM fuel_logs", [], |r| r.get(0))
            .unwrap();
        assert_eq!(left, 0);
    }

    #[test]
    fn stats_cover_only_the_requested_range() {
        let conn = setup();
        let a = tx(&conn, "expense", 100_000, 100);
        let b = tx(&conn, "expense", 100_000, 200);
        let c = tx(&conn, "expense", 90_000, 300);
        let outside = tx(&conn, "expense", 5_000, 9_999);
        set(
            &conn,
            a,
            &FuelInput {
                price_per_liter: 25_000,
                milli_liters: Some(4_000),
                odometer_km: Some(1_000),
            },
        )
        .unwrap();
        set(
            &conn,
            b,
            &FuelInput {
                price_per_liter: 25_000,
                milli_liters: Some(4_000),
                odometer_km: Some(1_200),
            },
        )
        .unwrap();
        set(
            &conn,
            c,
            &FuelInput {
                price_per_liter: 22_500,
                milli_liters: Some(4_000),
                odometer_km: Some(1_400),
            },
        )
        .unwrap();
        set(&conn, outside, &input(1, None)).unwrap();
        let s = stats_in(&conn, 0, 1_000).unwrap();
        assert_eq!(
            (s.fills, s.total_amount, s.distance_km),
            (3, 290_000, Some(400))
        );
        assert_eq!(s.cost_per_100km, Some(50_000));
        assert_eq!(stats_in(&conn, 5_000, 6_000).unwrap().fills, 0);
    }
}
