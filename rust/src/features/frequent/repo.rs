//! Đọc lịch sử chi để chọn khoản hay dùng.

use std::collections::HashSet;

use rusqlite::{Connection, params};

use super::{
    logic::{LOOKBACK_MS, Spend, pick},
    model::FrequentEntry,
};
use crate::core::error::AppResult;

/// Số khoản hay dùng tối đa trả về.
pub const MAX_ENTRIES: u32 = 12;

pub fn list(conn: &Connection, now_ms: i64, limit: u32) -> AppResult<Vec<FrequentEntry>> {
    // Chỉ ví còn dùng và danh mục còn dùng: ghi một chạm không được trỏ vào thứ đã lưu trữ
    let mut stmt = conn.prepare(
        "SELECT t.title_key, t.title, t.amount, t.account_id,
                CASE WHEN c.archived = 0 THEN t.category_id END, t.occurred_at
         FROM transactions t
         JOIN accounts a ON a.id = t.account_id AND a.archived = 0
         LEFT JOIN categories c ON c.id = t.category_id
         WHERE t.kind = 'expense' AND t.is_adjustment = 0 AND t.title_key <> '' AND t.occurred_at >= ?1
         ORDER BY t.occurred_at DESC, t.id DESC",
    )?;
    let spends = stmt
        .query_map(params![now_ms - LOOKBACK_MS], |r| {
            Ok(Spend {
                title_key: r.get(0)?,
                title: r.get(1)?,
                amount: r.get(2)?,
                account_id: r.get(3)?,
                category_id: r.get(4)?,
                occurred_at: r.get(5)?,
            })
        })?
        .collect::<Result<Vec<_>, _>>()?;
    let mut scheduled = conn.prepare("SELECT title_key FROM schedules WHERE active = 1 AND title_key <> ''")?;
    let excluded = scheduled.query_map([], |r| r.get::<_, String>(0))?.collect::<Result<HashSet<_>, _>>()?;
    Ok(pick(&spends, &excluded, now_ms, limit.min(MAX_ENTRIES) as usize))
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::{
        core::{db::open_in_memory, flow::Flow},
        features::transactions::{logic::clean, model::TransactionInput, repo as transactions},
    };

    #[test]
    fn reads_only_live_wallets() {
        let conn = open_in_memory().unwrap();
        for name in ["A", "Cu"] {
            conn.execute(
                "INSERT INTO accounts (name, kind, created_at, updated_at) VALUES (?1, 'cash', 1, 1)",
                params![name],
            )
            .unwrap();
        }
        let now = 1_800_000_000_000;
        for (title, account) in [("Phở", 1), ("Cũ rích", 2)] {
            for day in 1..=3 {
                let input = TransactionInput {
                    account_id: account,
                    category_id: None,
                    kind: Flow::Expense,
                    amount: 30_000,
                    title: title.into(),
                    note: None,
                    occurred_at: now - day * 86_400_000,
                };
                let c = clean(&input).unwrap();
                transactions::insert(&conn, &input, &c, now).unwrap();
            }
        }
        // Lưu trữ ví sau khi đã có giao dịch
        conn.execute("UPDATE accounts SET archived = 1 WHERE name = 'Cu'", []).unwrap();
        let got = list(&conn, now, 50).unwrap();
        assert_eq!(got.iter().map(|e| e.title.as_str()).collect::<Vec<_>>(), ["Phở"]);
    }
}
