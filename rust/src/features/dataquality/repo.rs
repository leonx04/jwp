//! Tải dữ liệu rồi chạy các phép kiểm tra.

use rusqlite::Connection;

use super::{
    logic::{CheckTx, find_issues},
    model::DataIssue,
};
use crate::core::error::AppResult;

/// Kiểm tra toàn bộ giao dịch (bỏ qua khoản điều chỉnh số dư và giao dịch sinh từ sổ nợ) và nhãn.
pub fn check(conn: &Connection, now_ms: i64) -> AppResult<Vec<DataIssue>> {
    let mut stmt = conn.prepare(
        "SELECT id, account_id, kind, amount, occurred_at, title_key, category_id
         FROM transactions WHERE is_adjustment = 0 ORDER BY occurred_at, id",
    )?;
    let txs = stmt
        .query_map([], |r| {
            Ok(CheckTx {
                id: r.get(0)?,
                account_id: r.get(1)?,
                kind: r.get(2)?,
                amount: r.get(3)?,
                occurred_at: r.get(4)?,
                title_key: r.get(5)?,
                category_id: r.get(6)?,
            })
        })?
        .collect::<Result<Vec<_>, _>>()?;

    let mut tag_stmt = conn.prepare(
        "SELECT g.id FROM tags g
         WHERE NOT EXISTS (SELECT 1 FROM transaction_tags tt WHERE tt.tag_id = g.id)
         ORDER BY g.id",
    )?;
    let unused = tag_stmt
        .query_map([], |r| r.get::<_, i64>(0))?
        .collect::<Result<Vec<_>, _>>()?;
    Ok(find_issues(&txs, &unused, now_ms))
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::{core::db::open_in_memory, features::dataquality::model::IssueKind};
    use rusqlite::params;

    #[test]
    fn check_reads_transactions_and_unused_tags_and_skips_adjustments() {
        let conn = open_in_memory().unwrap();
        conn.execute(
            "INSERT INTO accounts (name, kind, created_at, updated_at) VALUES ('A', 'cash', 1, 1)",
            [],
        )
        .unwrap();
        let now = 1_790_000_000_000;
        for (amount, adj) in [(100, 0), (200, 1)] {
            conn.execute(
                "INSERT INTO transactions (account_id, kind, amount, occurred_at, is_adjustment, created_at, updated_at)
                 VALUES (1, 'expense', ?1, ?2, ?3, 1, 1)",
                params![amount, now - 1000, adj],
            )
            .unwrap();
        }
        conn.execute(
            "INSERT INTO tags (name, name_key, created_at, updated_at) VALUES ('T', 't', 1, 1)",
            [],
        )
        .unwrap();
        let issues = check(&conn, now).unwrap();
        let un = issues
            .iter()
            .find(|i| i.kind == IssueKind::Uncategorized)
            .unwrap();
        assert_eq!(un.ids.len(), 1); // khoản điều chỉnh không bị tính
        assert!(issues.iter().any(|i| i.kind == IssueKind::UnusedTag));
    }
}
