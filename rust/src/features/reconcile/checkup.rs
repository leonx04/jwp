//! Đối chiếu nhanh tất cả ví và nhắc khi đã lâu chưa đối chiếu.

use rusqlite::Connection;

use super::model::{CheckupStatus, WalletBalance};
use crate::{
    core::error::AppResult,
    features::{settings::repo as settings, transactions::repo as transactions},
};

/// Khoá cài đặt: lần đối chiếu gần nhất (UTC ms) và thời điểm hoãn nhắc đến.
const KEY_LAST: &str = "reconcile_last_at";
const KEY_SNOOZE: &str = "reconcile_snooze_until";

const DAY_MS: i64 = 86_400_000;
/// Quá từng này ngày thì nhắc.
const DUE_AFTER_DAYS: i64 = 7;
/// Chưa đối chiếu lần nào: chỉ nhắc khi đã dùng đủ nhiều để số dư có thể lệch.
const MIN_TRANSACTIONS: i64 = 20;
/// "Để sau" hoãn nhắc từng này ngày.
const SNOOZE_DAYS: i64 = 3;

fn stored_ms(conn: &Connection, key: &str) -> AppResult<Option<i64>> {
    Ok(settings::get(conn, key)?.and_then(|v| v.parse().ok()))
}

pub fn status(conn: &Connection, now_ms: i64) -> AppResult<CheckupStatus> {
    let last = stored_ms(conn, KEY_LAST)?;
    let days_since = last.map(|at| u32::try_from((now_ms - at).max(0) / DAY_MS).unwrap_or(u32::MAX));
    let overdue = match days_since {
        Some(days) => i64::from(days) >= DUE_AFTER_DAYS,
        None => {
            let count: i64 = conn.query_row("SELECT COUNT(*) FROM transactions", [], |r| r.get(0))?;
            count >= MIN_TRANSACTIONS
        }
    };
    let snoozed = stored_ms(conn, KEY_SNOOZE)?.is_some_and(|until| now_ms < until);
    Ok(CheckupStatus { days_since, due: overdue && !snoozed })
}

pub fn snooze(conn: &Connection, now_ms: i64) -> AppResult<()> {
    settings::set(conn, KEY_SNOOZE, &(now_ms + SNOOZE_DAYS * DAY_MS).to_string(), now_ms)
}

/// Chốt đối chiếu: ghi điều chỉnh cho các ví có số dư thật khác app (trong một giao dịch DB), rồi ghi lại thời
/// điểm. `items` chỉ gồm ví người dùng đã nhập số; rỗng nghĩa là mọi ví đều khớp. Trả về số ví đã điều chỉnh.
pub fn confirm(conn: &Connection, items: &[WalletBalance], now_ms: i64) -> AppResult<u32> {
    let tx = conn.unchecked_transaction()?;
    let mut adjusted = 0;
    for item in items {
        if transactions::adjust_balance(&tx, item.account_id, item.real_balance, now_ms, now_ms)?.is_some() {
            adjusted += 1;
        }
    }
    settings::set(&tx, KEY_LAST, &now_ms.to_string(), now_ms)?;
    tx.commit()?;
    Ok(adjusted)
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::{core::db::open_in_memory, features::accounts::repo as accounts};

    const NOW: i64 = 1_800_000_000_000;

    fn setup() -> Connection {
        let conn = open_in_memory().unwrap();
        for name in ["A", "B"] {
            conn.execute(
                "INSERT INTO accounts (name, kind, initial_balance, created_at, updated_at) VALUES (?1, 'cash', 100000, 1, 1)",
                [name],
            )
            .unwrap();
        }
        conn
    }

    fn wallet(account_id: i64, real_balance: i64) -> WalletBalance {
        WalletBalance { account_id, real_balance }
    }

    #[test]
    fn new_user_is_not_nagged() {
        let conn = setup();
        assert_eq!(status(&conn, NOW).unwrap(), CheckupStatus { days_since: None, due: false });
    }

    #[test]
    fn confirm_adjusts_only_different_wallets_and_resets_the_clock() {
        let conn = setup();
        let adjusted = confirm(&conn, &[wallet(1, 90_000), wallet(2, 100_000)], NOW).unwrap();
        assert_eq!(adjusted, 1);
        assert_eq!(accounts::get(&conn, 1).unwrap().balance, 90_000);
        assert_eq!(status(&conn, NOW + 2 * DAY_MS).unwrap(), CheckupStatus { days_since: Some(2), due: false });
        assert!(status(&conn, NOW + 7 * DAY_MS).unwrap().due);
    }

    #[test]
    fn snooze_hides_the_reminder_for_a_few_days() {
        let conn = setup();
        confirm(&conn, &[], NOW).unwrap();
        let later = NOW + 8 * DAY_MS;
        snooze(&conn, later).unwrap();
        assert!(!status(&conn, later + DAY_MS).unwrap().due);
        assert!(status(&conn, later + 4 * DAY_MS).unwrap().due);
    }

    #[test]
    fn a_bad_wallet_rolls_back_everything() {
        let conn = setup();
        assert!(confirm(&conn, &[wallet(1, 5_000), wallet(99, 1)], NOW).is_err());
        assert_eq!(accounts::get(&conn, 1).unwrap().balance, 100_000);
        assert_eq!(status(&conn, NOW).unwrap().days_since, None);
    }
}
