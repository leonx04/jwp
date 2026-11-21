//! Tải giao dịch gần đây rồi đoán nguyên nhân lệch.

use rusqlite::{Connection, params};

use super::{
    logic::{ReconTx, hints},
    model::ReconcileResult,
};
use crate::{core::error::AppResult, features::accounts::repo as accounts};

/// Chỉ xét giao dịch trong ngần này ngày gần đây.
const LOOKBACK_DAYS: i64 = 60;

/// Đối chiếu ví `account_id` với số dư thật `real_balance`.
pub fn reconcile(
    conn: &Connection,
    account_id: i64,
    real_balance: i64,
    now_ms: i64,
) -> AppResult<ReconcileResult> {
    let app_balance = accounts::get(conn, account_id)?.balance;
    let diff = real_balance.saturating_sub(app_balance);
    let since = now_ms - LOOKBACK_DAYS * 86_400_000;
    let mut stmt = conn.prepare(
        "SELECT id, account_id, kind, amount, occurred_at FROM transactions
         WHERE is_adjustment = 0 AND occurred_at >= ?1 ORDER BY occurred_at, id",
    )?;
    let txs = stmt
        .query_map(params![since], |r| {
            Ok(ReconTx {
                id: r.get(0)?,
                account_id: r.get(1)?,
                kind: r.get(2)?,
                amount: r.get(3)?,
                occurred_at: r.get(4)?,
            })
        })?
        .collect::<Result<Vec<_>, _>>()?;
    Ok(ReconcileResult {
        app_balance,
        real_balance,
        diff,
        hints: hints(diff, account_id, &txs),
    })
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::{core::db::open_in_memory, features::reconcile::model::HintKind};

    #[test]
    fn reconcile_computes_diff_and_finds_duplicate() {
        let conn = open_in_memory().unwrap();
        conn.execute(
            "INSERT INTO accounts (name, kind, initial_balance, created_at, updated_at)
             VALUES ('A', 'cash', 1000000, 1, 1)",
            [],
        )
        .unwrap();
        let now = 1_790_000_000_000;
        for at in [now - 1000, now - 500] {
            conn.execute(
                "INSERT INTO transactions (account_id, kind, amount, occurred_at, created_at, updated_at)
                 VALUES (1, 'expense', 50000, ?1, 1, 1)",
                params![at],
            )
            .unwrap();
        }
        // app: 1.000.000 − 100.000 = 900.000; thật: 950.000 → app thiếu 50.000 (ghi trùng một khoản chi)
        let r = reconcile(&conn, 1, 950_000, now).unwrap();
        assert_eq!((r.app_balance, r.diff), (900_000, 50_000));
        assert_eq!(r.hints[0].kind, HintKind::Duplicate);
        assert_eq!(reconcile(&conn, 1, 900_000, now).unwrap().hints.len(), 0);
        assert_eq!(
            reconcile(&conn, 99, 1, now).unwrap_err().code(),
            "not_found"
        );
    }
}
