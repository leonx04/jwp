//! Tình trạng ví trả sau / thẻ tín dụng.

use rusqlite::{Connection, OptionalExtension, params};

use super::{
    logic::{HIGH_UTILIZATION_PERCENT, due_after, last_close, previous_close, utilization_percent},
    model::CreditStatus,
};
use crate::{
    core::{
        calendar::{Date, local_start_ms},
        error::{AppError, AppResult},
    },
    features::accounts::{
        model::{Account, AccountKind},
        repo as accounts,
    },
};

/// Tổng chi − thu của ví trong `[from, to)`. Không tính khoản điều chỉnh và giao dịch sổ nợ.
fn net_charges(conn: &Connection, account_id: i64, from: i64, to: i64) -> AppResult<i64> {
    Ok(conn.query_row(
        "SELECT COALESCE(SUM(CASE kind WHEN 'expense' THEN amount ELSE -amount END), 0)
         FROM transactions
         WHERE account_id = ?1 AND is_adjustment = 0 AND occurred_at >= ?2 AND occurred_at < ?3",
        params![account_id, from, to],
        |r| r.get(0),
    )?)
}

/// Tiền chuyển vào ví (trả thẻ) từ thời điểm `from`.
fn payments_since(conn: &Connection, account_id: i64, from: i64) -> AppResult<i64> {
    Ok(conn.query_row(
        "SELECT COALESCE(SUM(amount), 0) FROM transfers WHERE to_account_id = ?1 AND occurred_at >= ?2",
        params![account_id, from],
        |r| r.get(0),
    )?)
}

fn custom_amount(conn: &Connection, account_id: i64, close: Date) -> AppResult<Option<i64>> {
    Ok(conn
        .query_row(
            "SELECT amount FROM credit_statement_overrides WHERE account_id = ?1 AND close_date = ?2",
            params![account_id, close.to_iso()],
            |r| r.get(0),
        )
        .optional()?)
}

/// Đặt số phải trả của kỳ sao kê gần nhất do người dùng nhập; `None` để quay về số tính từ giao dịch.
pub fn set_statement_amount(
    conn: &Connection,
    account_id: i64,
    amount: Option<i64>,
    today: Date,
    now_ms: i64,
) -> AppResult<CreditStatus> {
    let account = accounts::get(conn, account_id)?;
    let day = (account.kind == AccountKind::Credit)
        .then_some(account.statement_day)
        .flatten()
        .and_then(|d| u32::try_from(d).ok())
        .ok_or_else(|| AppError::InvalidInput("not a credit account with statement day".into()))?;
    let close = last_close(today, day);
    match amount {
        Some(value) if value < 0 => {
            return Err(AppError::InvalidInput("amount must not be negative".into()));
        }
        Some(value) => {
            conn.execute(
                "INSERT INTO credit_statement_overrides (account_id, close_date, amount, updated_at)
                 VALUES (?1, ?2, ?3, ?4)
                 ON CONFLICT (account_id, close_date) DO UPDATE SET
                    amount = excluded.amount, updated_at = excluded.updated_at",
                params![account_id, close.to_iso(), value, now_ms],
            )?;
        }
        None => {
            conn.execute(
                "DELETE FROM credit_statement_overrides WHERE account_id = ?1 AND close_date = ?2",
                params![account_id, close.to_iso()],
            )?;
        }
    }
    status_of(conn, &account, today)
}

fn status_of(conn: &Connection, account: &Account, today: Date) -> AppResult<CreditStatus> {
    let owed = (-account.balance).max(0);
    let percent = utilization_percent(owed, account.credit_limit);
    let statement_day = account.statement_day.and_then(|d| u32::try_from(d).ok());
    let due_day = account.due_day.and_then(|d| u32::try_from(d).ok());

    let mut statement_is_custom = false;
    let (close, statement_amount, paid) = match statement_day {
        Some(day) => {
            let close = last_close(today, day);
            let prev = previous_close(close, day);
            // Kỳ sao kê: sau ngày chốt trước đến hết ngày chốt này
            let from = local_start_ms(prev.add_days(1));
            let to = local_start_ms(close.add_days(1));
            let mut amount = net_charges(conn, account.id, from, to)?.max(0);
            if let Some(custom) = custom_amount(conn, account.id, close)? {
                amount = custom;
                statement_is_custom = true;
            }
            (Some(close), amount, payments_since(conn, account.id, to)?)
        }
        None => (None, 0, 0),
    };
    let remaining_due = (statement_amount - paid).max(0);
    let due = close.zip(due_day).map(|(close, day)| due_after(close, day));
    Ok(CreditStatus {
        account_id: account.id,
        account_name: account.name.clone(),
        owed,
        credit_limit: account.credit_limit,
        available: account.credit_limit.map(|l| l - owed),
        utilization_percent: percent,
        high_utilization: percent.is_some_and(|p| p >= HIGH_UTILIZATION_PERCENT),
        statement_close_date: close.map(Date::to_iso),
        statement_amount,
        statement_is_custom,
        paid_since_close: paid,
        remaining_due,
        due_date: due.map(Date::to_iso),
        days_to_due: due.map(|d| d.to_epoch_days() - today.to_epoch_days()),
    })
}

/// Tình trạng mọi ví trả sau đang dùng, sắp theo hạn thanh toán gần nhất.
pub fn statuses(conn: &Connection, today: Date) -> AppResult<Vec<CreditStatus>> {
    let mut out = Vec::new();
    for account in accounts::list(conn, false)? {
        if account.kind == AccountKind::Credit {
            out.push(status_of(conn, &account, today)?);
        }
    }
    out.sort_by_key(|s| (s.days_to_due.is_none(), s.days_to_due));
    Ok(out)
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::core::db::open_in_memory;

    const TODAY: Date = Date {
        year: 2026,
        month: 11,
        day: 25,
    };

    fn setup() -> Connection {
        let conn = open_in_memory().unwrap();
        // Thẻ: hạn mức 10tr, chốt ngày 20, đến hạn ngày 5
        conn.execute(
            "INSERT INTO accounts (name, kind, credit_limit, statement_day, due_day, created_at, updated_at)
             VALUES ('Thẻ', 'credit', 10000000, 20, 5, 1, 1)",
            [],
        )
        .unwrap();
        conn.execute(
            "INSERT INTO accounts (name, kind, initial_balance, created_at, updated_at)
             VALUES ('Tiền mặt', 'cash', 20000000, 1, 1)",
            [],
        )
        .unwrap();
        conn
    }

    fn ms(y: i32, m: u32, d: u32) -> i64 {
        local_start_ms(Date {
            year: y,
            month: m,
            day: d,
        }) + 3_600_000 * 10
    }

    fn spend(conn: &Connection, kind: &str, amount: i64, at: i64) {
        conn.execute(
            "INSERT INTO transactions (account_id, kind, amount, occurred_at, created_at, updated_at)
             VALUES (1, ?1, ?2, ?3, 1, 1)",
            params![kind, amount, at],
        )
        .unwrap();
    }

    #[test]
    fn custom_statement_amount_replaces_computed_and_can_be_cleared() {
        let conn = setup();
        spend(&conn, "expense", 2_000_000, ms(2026, 11, 1));
        let s = set_statement_amount(&conn, 1, Some(2_500_000), TODAY, 5).unwrap();
        assert_eq!(
            (s.statement_amount, s.remaining_due, s.statement_is_custom),
            (2_500_000, 2_500_000, true)
        );
        // Trả một phần: vẫn trừ vào số tự nhập
        conn.execute(
            "INSERT INTO transfers (from_account_id, to_account_id, amount, occurred_at, created_at, updated_at)
             VALUES (2, 1, 1000000, ?1, 1, 1)",
            params![ms(2026, 11, 22)],
        )
        .unwrap();
        assert_eq!(statuses(&conn, TODAY).unwrap()[0].remaining_due, 1_500_000);
        let back = set_statement_amount(&conn, 1, None, TODAY, 6).unwrap();
        assert_eq!((back.statement_amount, back.statement_is_custom), (2_000_000, false));
        assert!(set_statement_amount(&conn, 1, Some(-1), TODAY, 7).is_err());
        assert!(set_statement_amount(&conn, 2, Some(1), TODAY, 7).is_err());
    }

    #[test]
    fn statement_covers_the_cycle_between_two_closes() {
        let conn = setup();
        spend(&conn, "expense", 1_000_000, ms(2026, 10, 20)); // ngày chốt trước: thuộc kỳ trước
        spend(&conn, "expense", 2_000_000, ms(2026, 10, 21)); // kỳ này
        spend(&conn, "expense", 500_000, ms(2026, 11, 20)); // đúng ngày chốt: vẫn trong kỳ
        spend(&conn, "income", 300_000, ms(2026, 11, 1)); // hoàn tiền trừ vào kỳ
        spend(&conn, "expense", 400_000, ms(2026, 11, 22)); // sau chốt: kỳ sau
        let s = &statuses(&conn, TODAY).unwrap()[0];
        assert_eq!(s.statement_close_date.as_deref(), Some("2026-11-20"));
        assert_eq!(s.statement_amount, 2_200_000);
        assert_eq!(s.due_date.as_deref(), Some("2026-12-05"));
        assert_eq!(s.days_to_due, Some(10));
    }

    #[test]
    fn payments_after_close_reduce_remaining_due() {
        let conn = setup();
        spend(&conn, "expense", 2_000_000, ms(2026, 11, 10));
        conn.execute(
            "INSERT INTO transfers (from_account_id, to_account_id, amount, occurred_at, created_at, updated_at)
             VALUES (2, 1, 1500000, ?1, 1, 1)",
            params![ms(2026, 11, 24)],
        )
        .unwrap();
        let s = &statuses(&conn, TODAY).unwrap()[0];
        assert_eq!(
            (s.statement_amount, s.paid_since_close, s.remaining_due),
            (2_000_000, 1_500_000, 500_000)
        );
        // trả thừa thì không âm
        conn.execute(
            "INSERT INTO transfers (from_account_id, to_account_id, amount, occurred_at, created_at, updated_at)
             VALUES (2, 1, 9000000, ?1, 1, 1)",
            params![ms(2026, 11, 24)],
        )
        .unwrap();
        assert_eq!(statuses(&conn, TODAY).unwrap()[0].remaining_due, 0);
    }

    #[test]
    fn utilization_and_available_follow_the_balance() {
        let conn = setup();
        spend(&conn, "expense", 8_500_000, ms(2026, 11, 10));
        let s = &statuses(&conn, TODAY).unwrap()[0];
        assert_eq!(
            (s.owed, s.available, s.utilization_percent),
            (8_500_000, Some(1_500_000), Some(85))
        );
        assert!(s.high_utilization);
    }

    #[test]
    fn positive_or_unused_card_shows_no_debt() {
        let conn = setup();
        let s = &statuses(&conn, TODAY).unwrap()[0];
        assert_eq!(
            (
                s.owed,
                s.statement_amount,
                s.remaining_due,
                s.high_utilization
            ),
            (0, 0, 0, false)
        );
        assert_eq!(s.available, Some(10_000_000));
    }

    #[test]
    fn missing_statement_or_due_day_gives_no_dates() {
        let conn = open_in_memory().unwrap();
        conn.execute(
            "INSERT INTO accounts (name, kind, created_at, updated_at) VALUES ('Thẻ', 'credit', 1, 1)",
            [],
        )
        .unwrap();
        let s = &statuses(&conn, TODAY).unwrap()[0];
        assert_eq!(
            (
                s.statement_close_date.clone(),
                s.due_date.clone(),
                s.days_to_due
            ),
            (None, None, None)
        );
        assert_eq!(
            (s.credit_limit, s.available, s.utilization_percent),
            (None, None, None)
        );
    }

    #[test]
    fn only_credit_accounts_are_listed_and_sorted_by_due_date() {
        let conn = setup();
        conn.execute(
            "INSERT INTO accounts (name, kind, statement_day, due_day, created_at, updated_at)
             VALUES ('Trả sau', 'credit', 25, 28, 1, 1)",
            [],
        )
        .unwrap();
        let list = statuses(&conn, TODAY).unwrap();
        assert_eq!(list.len(), 2);
        // Trả sau: chốt 25/11, hạn 28/11 → còn 3 ngày, sớm hơn thẻ (5/12)
        assert_eq!(list[0].account_name, "Trả sau");
        assert_eq!(list[0].days_to_due, Some(3));
    }

    #[test]
    fn archived_cards_are_skipped() {
        let conn = setup();
        conn.execute("UPDATE accounts SET archived = 1 WHERE kind = 'credit'", [])
            .unwrap();
        assert!(statuses(&conn, TODAY).unwrap().is_empty());
    }
}
