//! Truy vấn thống kê. Mọi hàm bỏ qua khoản điều chỉnh số dư và ví không tính vào tổng.

use rusqlite::{Connection, params};

use super::model::{CategoryTotal, MonthTotal};
use crate::{
    core::{
        calendar::{local_date, local_start_ms},
        error::AppResult,
        flow::Flow,
    },
    features::transactions::{model::Transaction, repo as transactions},
};

/// Số tháng tối đa của một chuỗi theo tháng.
pub const MAX_MONTHS: u32 = 60;

/// Số khoản chi lớn tối đa.
pub const MAX_TOP: u32 = 50;

/// Tổng theo danh mục trong `[from, to)`, lớn nhất trước.
pub fn category_breakdown(
    conn: &Connection,
    from: i64,
    to: i64,
    kind: Flow,
) -> AppResult<Vec<CategoryTotal>> {
    let mut stmt = conn.prepare(
        "SELECT t.category_id, SUM(t.amount) AS total, COUNT(*)
         FROM transactions t
         JOIN accounts a ON a.id = t.account_id
         WHERE t.kind = ?1 AND t.occurred_at >= ?2 AND t.occurred_at < ?3
           AND t.is_adjustment = 0 AND a.include_in_total = 1
         GROUP BY t.category_id
         ORDER BY total DESC, t.category_id",
    )?;
    let rows = stmt.query_map(params![kind, from, to], |r| {
        Ok(CategoryTotal {
            category_id: r.get(0)?,
            amount: r.get(1)?,
            count: r.get(2)?,
        })
    })?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

/// Thu / chi của `months` tháng gần nhất kết thúc ở tháng chứa `now_ms`, cũ nhất trước.
/// Tháng không có giao dịch vẫn có mặt (0, 0) để biểu đồ liền mạch.
pub fn monthly_series(conn: &Connection, now_ms: i64, months: u32) -> AppResult<Vec<MonthTotal>> {
    let months = months.clamp(1, MAX_MONTHS);
    let this_month = local_date(now_ms).first_of_month();
    let mut out = Vec::new();
    for back in (0..months).rev() {
        let first = this_month.add_months(-i32::try_from(back).unwrap_or(0));
        let from = local_start_ms(first);
        let to = local_start_ms(first.add_months(1));
        let (income, expense) = conn.query_row(
            "SELECT COALESCE(SUM(CASE WHEN t.kind = 'income' THEN t.amount END), 0),
                    COALESCE(SUM(CASE WHEN t.kind = 'expense' THEN t.amount END), 0)
             FROM transactions t
             JOIN accounts a ON a.id = t.account_id
             WHERE t.occurred_at >= ?1 AND t.occurred_at < ?2
               AND t.is_adjustment = 0 AND a.include_in_total = 1",
            params![from, to],
            |r| Ok((r.get(0)?, r.get(1)?)),
        )?;
        out.push(MonthTotal {
            year: first.year,
            month: first.month,
            income,
            expense,
        });
    }
    Ok(out)
}

/// Các khoản lớn nhất của một chiều trong `[from, to)`, lớn nhất trước.
pub fn top_transactions(
    conn: &Connection,
    from: i64,
    to: i64,
    kind: Flow,
    limit: u32,
) -> AppResult<Vec<Transaction>> {
    let mut stmt = conn.prepare(
        "SELECT t.id
         FROM transactions t
         JOIN accounts a ON a.id = t.account_id
         WHERE t.kind = ?1 AND t.occurred_at >= ?2 AND t.occurred_at < ?3
           AND t.is_adjustment = 0 AND a.include_in_total = 1
         ORDER BY t.amount DESC, t.occurred_at DESC, t.id DESC
         LIMIT ?4",
    )?;
    let ids = stmt
        .query_map(params![kind, from, to, limit.min(MAX_TOP)], |r| {
            r.get::<_, i64>(0)
        })?
        .collect::<Result<Vec<_>, _>>()?;
    ids.into_iter()
        .map(|id| transactions::get(conn, id))
        .collect()
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::core::{
        calendar::{Date, local_start_ms},
        db::open_in_memory,
    };

    fn ms(y: i32, m: u32, d: u32) -> i64 {
        local_start_ms(Date {
            year: y,
            month: m,
            day: d,
        }) + 3_600_000 * 9
    }

    fn setup() -> Connection {
        let conn = open_in_memory().unwrap();
        conn.execute(
            "INSERT INTO accounts (name, kind, created_at, updated_at) VALUES ('A', 'cash', 1, 1)",
            [],
        )
        .unwrap();
        conn.execute(
            "INSERT INTO accounts (name, kind, include_in_total, created_at, updated_at) VALUES ('Ẩn', 'cash', 0, 1, 1)",
            [],
        )
        .unwrap();
        conn
    }

    fn add(conn: &Connection, account: i64, cat: Option<i64>, kind: &str, amount: i64, at: i64) {
        conn.execute(
            "INSERT INTO transactions (account_id, category_id, kind, amount, occurred_at, created_at, updated_at)
             VALUES (?1, ?2, ?3, ?4, ?5, 1, 1)",
            params![account, cat, kind, amount, at],
        )
        .unwrap();
    }

    #[test]
    fn breakdown_groups_sorts_and_skips_excluded() {
        let conn = setup();
        add(&conn, 1, Some(1), "expense", 100, ms(2026, 11, 2));
        add(&conn, 1, Some(1), "expense", 50, ms(2026, 11, 3));
        add(&conn, 1, Some(2), "expense", 400, ms(2026, 11, 4));
        add(&conn, 1, None, "expense", 10, ms(2026, 11, 5));
        add(&conn, 2, Some(1), "expense", 9_999, ms(2026, 11, 5)); // ví không tính vào tổng
        add(&conn, 1, Some(1), "income", 7_000, ms(2026, 11, 6)); // khác chiều
        add(&conn, 1, Some(1), "expense", 5, ms(2026, 12, 1)); // ngoài khoảng
        conn.execute(
            "INSERT INTO transactions (account_id, category_id, kind, amount, occurred_at, is_adjustment, created_at, updated_at)
             VALUES (1, 1, 'expense', 800, ?1, 1, 1, 1)",
            params![ms(2026, 11, 7)],
        )
        .unwrap();

        let got = category_breakdown(
            &conn,
            local_start_ms(Date {
                year: 2026,
                month: 11,
                day: 1,
            }),
            local_start_ms(Date {
                year: 2026,
                month: 12,
                day: 1,
            }),
            Flow::Expense,
        )
        .unwrap();
        let view: Vec<_> = got
            .iter()
            .map(|c| (c.category_id, c.amount, c.count))
            .collect();
        assert_eq!(
            view,
            vec![(Some(2), 400, 1), (Some(1), 150, 2), (None, 10, 1)]
        );
    }

    #[test]
    fn monthly_series_fills_empty_months_oldest_first() {
        let conn = setup();
        add(&conn, 1, None, "expense", 100, ms(2026, 9, 15));
        add(&conn, 1, None, "income", 500, ms(2026, 11, 1));
        add(&conn, 1, None, "expense", 40, ms(2026, 11, 20));
        let got = monthly_series(&conn, ms(2026, 11, 21), 3).unwrap();
        let view: Vec<_> = got
            .iter()
            .map(|m| (m.year, m.month, m.income, m.expense))
            .collect();
        assert_eq!(
            view,
            vec![(2026, 9, 0, 100), (2026, 10, 0, 0), (2026, 11, 500, 40)]
        );
    }

    #[test]
    fn monthly_series_crosses_year_and_clamps_count() {
        let conn = setup();
        let got = monthly_series(&conn, ms(2026, 2, 10), 4).unwrap();
        let months: Vec<_> = got.iter().map(|m| (m.year, m.month)).collect();
        assert_eq!(months, vec![(2025, 11), (2025, 12), (2026, 1), (2026, 2)]);
        assert_eq!(monthly_series(&conn, ms(2026, 2, 10), 0).unwrap().len(), 1);
        assert_eq!(
            monthly_series(&conn, ms(2026, 2, 10), 1_000).unwrap().len(),
            MAX_MONTHS as usize
        );
    }

    #[test]
    fn month_boundary_uses_vietnam_time() {
        let conn = setup();
        // 00:30 ngày 1/12 giờ VN = 17:30 UTC ngày 30/11 → thuộc tháng 12
        add(
            &conn,
            1,
            None,
            "expense",
            77,
            local_start_ms(Date {
                year: 2026,
                month: 12,
                day: 1,
            }) + 1_800_000,
        );
        let got = monthly_series(&conn, ms(2026, 12, 5), 2).unwrap();
        assert_eq!((got[0].expense, got[1].expense), (0, 77));
    }

    #[test]
    fn top_transactions_sorted_limited_and_kind_filtered() {
        let conn = setup();
        for (i, amount) in [30, 900, 120, 500].iter().enumerate() {
            add(
                &conn,
                1,
                None,
                "expense",
                *amount,
                ms(2026, 11, 2 + u32::try_from(i).unwrap()),
            );
        }
        add(&conn, 1, None, "income", 99_999, ms(2026, 11, 9));
        let from = local_start_ms(Date {
            year: 2026,
            month: 11,
            day: 1,
        });
        let to = local_start_ms(Date {
            year: 2026,
            month: 12,
            day: 1,
        });
        let top = top_transactions(&conn, from, to, Flow::Expense, 3).unwrap();
        let amounts: Vec<_> = top.iter().map(|t| t.amount).collect();
        assert_eq!(amounts, vec![900, 500, 120]);
        assert!(
            top_transactions(&conn, from, to, Flow::Expense, 0)
                .unwrap()
                .is_empty()
        );
    }
}
