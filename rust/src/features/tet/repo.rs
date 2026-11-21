//! Tải chi tiêu để ước tính Tết trước.

use rusqlite::{Connection, params};

use super::{
    logic::{
        AFTER_DAYS, BEFORE_DAYS, DatedAmount, estimate_extra_spend, next_tet, tet_date_of_year,
    },
    model::TetSpend,
};
use crate::core::{
    calendar::{Date, local_start_ms},
    error::AppResult,
};

/// Lịch sử cần tải: kỳ Tết trước cộng 60 ngày thường trước đó, dư một ít.
const HISTORY_DAYS: i64 = 100;

/// Tết trước (Tết gần nhất đã qua, kể cả vừa qua trong tuần) chi thêm bao nhiêu so với ngày thường.
/// `None` nếu chưa đủ lịch sử. Chỉ tính chi thật (bỏ khoản điều chỉnh số dư, giao dịch sổ nợ và ví không tính vào tổng).
pub fn last_tet_extra(conn: &Connection, today: Date) -> AppResult<Option<TetSpend>> {
    let Some(upcoming) = next_tet(today) else {
        return Ok(None);
    };
    let Some(previous) = tet_date_of_year(upcoming.year - 1) else {
        return Ok(None);
    };
    let from = local_start_ms(previous.add_days(-BEFORE_DAYS - HISTORY_DAYS));
    let to = local_start_ms(previous.add_days(AFTER_DAYS + 1));
    let mut stmt = conn.prepare(
        "SELECT t.occurred_at, t.amount
         FROM transactions t JOIN accounts a ON a.id = t.account_id
         WHERE t.kind = 'expense' AND t.is_adjustment = 0 AND a.include_in_total = 1
           AND t.occurred_at >= ?1 AND t.occurred_at < ?2",
    )?;
    let expenses = stmt
        .query_map(params![from, to], |r| {
            Ok(DatedAmount {
                occurred_at: r.get(0)?,
                amount: r.get(1)?,
            })
        })?
        .collect::<Result<Vec<_>, _>>()?;
    Ok(estimate_extra_spend(&expenses, previous))
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::core::db::open_in_memory;

    #[test]
    fn no_history_gives_none_and_enough_history_gives_estimate() {
        let conn = open_in_memory().unwrap();
        let today = Date {
            year: 2026,
            month: 11,
            day: 21,
        };
        assert_eq!(last_tet_extra(&conn, today).unwrap(), None);

        conn.execute(
            "INSERT INTO accounts (name, kind, created_at, updated_at) VALUES ('A', 'cash', 1, 1)",
            [],
        )
        .unwrap();
        // Tết trước của "Tết sắp tới 6/2/2027" là 17/2/2026
        let previous = Date {
            year: 2026,
            month: 2,
            day: 17,
        };
        let add = |date: Date, amount: i64, adj: i64| {
            conn.execute(
                "INSERT INTO transactions (account_id, kind, amount, occurred_at, is_adjustment, created_at, updated_at)
                 VALUES (1, 'expense', ?1, ?2, ?3, 1, 1)",
                params![amount, local_start_ms(date) + 3_600_000 * 12, adj],
            )
            .unwrap();
        };
        for i in 0..60 {
            add(previous.add_days(-BEFORE_DAYS - 1 - i), 100_000, 0);
        }
        add(previous.add_days(-2), 2_000_000, 0);
        add(previous.add_days(-1), 9_000_000, 1); // điều chỉnh số dư: bỏ qua
        add(previous.add_days(-5), 5_000_000, 0);
        let got = last_tet_extra(&conn, today).unwrap().unwrap();
        assert_eq!(got.total, 7_000_000);
        // thường ngày 100k × 29 ngày = 2,9tr; chi trong kỳ Tết 7tr → chi thêm 4,1tr
        assert_eq!(got.extra, 7_000_000 - 2_900_000);
    }
}
