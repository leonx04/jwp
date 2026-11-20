//! Truy vấn SQL cho chuyển tiền.

use rusqlite::{Connection, OptionalExtension, Row, params};

use super::{
    logic::{CleanTransfer, DEFAULT_LIMIT, MAX_LIMIT},
    model::{Transfer, TransferFilter, TransferInput, TransferPair},
};
use crate::core::error::{AppError, AppResult};

const SELECT: &str = "
    SELECT id, from_account_id, to_account_id, amount, fee, note, occurred_at, title
    FROM transfers";

fn map_row(row: &Row<'_>) -> rusqlite::Result<Transfer> {
    Ok(Transfer {
        id: row.get(0)?,
        from_account_id: row.get(1)?,
        to_account_id: row.get(2)?,
        amount: row.get(3)?,
        fee: row.get(4)?,
        note: row.get(5)?,
        occurred_at: row.get(6)?,
        title: row.get(7)?,
    })
}

pub fn get(conn: &Connection, id: i64) -> AppResult<Transfer> {
    let sql = format!("{SELECT} WHERE id = ?1");
    conn.query_row(&sql, params![id], map_row)
        .optional()?
        .ok_or_else(|| AppError::NotFound(format!("transfer {id}")))
}

/// Cả hai ví phải tồn tại và chưa lưu trữ.
fn check_accounts(conn: &Connection, input: &TransferInput) -> AppResult<()> {
    for id in [input.from_account_id, input.to_account_id] {
        let archived: Option<bool> = conn
            .query_row(
                "SELECT archived FROM accounts WHERE id = ?1",
                params![id],
                |r| r.get(0),
            )
            .optional()?;
        match archived {
            None => return Err(AppError::NotFound(format!("account {id}"))),
            Some(true) => return Err(AppError::InvalidInput("account archived".into())),
            Some(false) => {}
        }
    }
    Ok(())
}

pub fn insert(
    conn: &Connection,
    input: &TransferInput,
    clean: &CleanTransfer,
    now_ms: i64,
) -> AppResult<Transfer> {
    check_accounts(conn, input)?;
    conn.execute(
        "INSERT INTO transfers
            (from_account_id, to_account_id, amount, fee, note, occurred_at, title,
             created_at, updated_at)
         VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?8)",
        params![
            input.from_account_id,
            input.to_account_id,
            input.amount,
            input.fee,
            clean.note,
            input.occurred_at,
            clean.title,
            now_ms
        ],
    )?;
    get(conn, conn.last_insert_rowid())
}

pub fn update(
    conn: &Connection,
    id: i64,
    input: &TransferInput,
    clean: &CleanTransfer,
    now_ms: i64,
) -> AppResult<Transfer> {
    get(conn, id)?; // báo not_found sớm
    check_accounts(conn, input)?;
    conn.execute(
        "UPDATE transfers
         SET from_account_id = ?2, to_account_id = ?3, amount = ?4, fee = ?5,
             note = ?6, occurred_at = ?7, title = ?8, updated_at = ?9
         WHERE id = ?1",
        params![
            id,
            input.from_account_id,
            input.to_account_id,
            input.amount,
            input.fee,
            clean.note,
            input.occurred_at,
            clean.title,
            now_ms
        ],
    )?;
    get(conn, id)
}

pub fn delete(conn: &Connection, id: i64) -> AppResult<()> {
    let changed = conn.execute("DELETE FROM transfers WHERE id = ?1", params![id])?;
    if changed == 0 {
        return Err(AppError::NotFound(format!("transfer {id}")));
    }
    Ok(())
}

/// Danh sách chuyển tiền, mới nhất trước.
pub fn list(conn: &Connection, filter: &TransferFilter) -> AppResult<Vec<Transfer>> {
    let limit = filter.limit.unwrap_or(DEFAULT_LIMIT).clamp(1, MAX_LIMIT);
    let sql = format!(
        "{SELECT}
         WHERE (?1 IS NULL OR from_account_id = ?1 OR to_account_id = ?1)
           AND (?2 IS NULL OR occurred_at >= ?2)
           AND (?3 IS NULL OR occurred_at < ?3)
         ORDER BY occurred_at DESC, id DESC
         LIMIT ?4 OFFSET ?5"
    );
    let mut stmt = conn.prepare(&sql)?;
    let rows = stmt.query_map(
        params![
            filter.account_id,
            filter.from,
            filter.to,
            limit,
            filter.offset.unwrap_or(0)
        ],
        map_row,
    )?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

/// Các cặp ví hay chuyển nhất (chỉ tính ví chưa lưu trữ), nhiều lần nhất trước.
pub fn frequent_pairs(conn: &Connection, limit: u32) -> AppResult<Vec<TransferPair>> {
    let mut stmt = conn.prepare(
        "SELECT t.from_account_id, t.to_account_id, COUNT(*) AS n
         FROM transfers t
         JOIN accounts a ON a.id = t.from_account_id AND a.archived = 0
         JOIN accounts b ON b.id = t.to_account_id AND b.archived = 0
         GROUP BY t.from_account_id, t.to_account_id
         ORDER BY n DESC, MAX(t.occurred_at) DESC
         LIMIT ?1",
    )?;
    let rows = stmt.query_map(params![limit.clamp(1, 20)], |r| {
        Ok(TransferPair {
            from_account_id: r.get(0)?,
            to_account_id: r.get(1)?,
            count: r.get(2)?,
        })
    })?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::{
        core::db::open_in_memory,
        features::accounts::{
            logic::CleanAccount,
            model::AccountKind,
            repo::{get as get_account, insert as insert_account, set_archived},
        },
    };

    fn account(conn: &Connection, name: &str, balance: i64) -> i64 {
        let data = CleanAccount {
            name: name.into(),
            initial_balance: balance,
            ..Default::default()
        };
        insert_account(conn, AccountKind::Bank, &data, true, 1)
            .unwrap()
            .id
    }

    fn input(from: i64, to: i64, amount: i64, fee: i64, at: i64) -> TransferInput {
        TransferInput {
            from_account_id: from,
            to_account_id: to,
            amount,
            fee,
            title: String::new(),
            note: None,
            occurred_at: at,
        }
    }

    fn add(conn: &Connection, input: &TransferInput) -> Transfer {
        let clean = super::super::logic::clean(input).unwrap();
        insert(conn, input, &clean, 1).unwrap()
    }

    fn balance(conn: &Connection, id: i64) -> i64 {
        get_account(conn, id).unwrap().balance
    }

    #[test]
    fn transfer_moves_money_and_fee_leaves_source_only() {
        let conn = open_in_memory().unwrap();
        let a = account(&conn, "MB", 1_000_000);
        let b = account(&conn, "Momo", 0);
        add(&conn, &input(a, b, 300_000, 5_000, 10));
        assert_eq!(balance(&conn, a), 695_000); // trừ 300.000 + phí 5.000
        assert_eq!(balance(&conn, b), 300_000); // chỉ được cộng 300.000
    }

    #[test]
    fn total_money_only_drops_by_fee() {
        let conn = open_in_memory().unwrap();
        let a = account(&conn, "A", 500);
        let b = account(&conn, "B", 200);
        let before = balance(&conn, a) + balance(&conn, b);
        add(&conn, &input(a, b, 100, 7, 10));
        assert_eq!(balance(&conn, a) + balance(&conn, b), before - 7);
    }

    #[test]
    fn update_and_delete_restore_balances() {
        let conn = open_in_memory().unwrap();
        let a = account(&conn, "A", 1_000);
        let b = account(&conn, "B", 0);
        let t = add(&conn, &input(a, b, 400, 0, 10));
        let data = input(a, b, 100, 0, 10);
        let clean = super::super::logic::clean(&data).unwrap();
        update(&conn, t.id, &data, &clean, 2).unwrap();
        assert_eq!((balance(&conn, a), balance(&conn, b)), (900, 100));
        delete(&conn, t.id).unwrap();
        assert_eq!((balance(&conn, a), balance(&conn, b)), (1_000, 0));
        assert_eq!(delete(&conn, t.id).unwrap_err().code(), "not_found");
    }

    #[test]
    fn rejects_unknown_or_archived_accounts() {
        let conn = open_in_memory().unwrap();
        let a = account(&conn, "A", 0);
        let b = account(&conn, "B", 0);
        let data = input(a, 999, 10, 0, 10);
        let clean = super::super::logic::clean(&data).unwrap();
        assert_eq!(
            insert(&conn, &data, &clean, 1).unwrap_err().code(),
            "not_found"
        );
        set_archived(&conn, b, true, 2).unwrap();
        let data = input(a, b, 10, 0, 10);
        assert_eq!(
            insert(&conn, &data, &clean, 1).unwrap_err().code(),
            "invalid_input"
        );
    }

    #[test]
    fn database_blocks_self_transfer_even_if_logic_is_bypassed() {
        let conn = open_in_memory().unwrap();
        let a = account(&conn, "A", 0);
        let result = conn.execute(
            "INSERT INTO transfers (from_account_id, to_account_id, amount, occurred_at, created_at, updated_at)
             VALUES (?1, ?1, 10, 1, 1, 1)",
            params![a],
        );
        assert!(result.is_err());
    }

    #[test]
    fn list_filters_by_account_and_orders() {
        let conn = open_in_memory().unwrap();
        let a = account(&conn, "A", 0);
        let b = account(&conn, "B", 0);
        let c = account(&conn, "C", 0);
        add(&conn, &input(a, b, 1, 0, 100));
        add(&conn, &input(b, c, 1, 0, 200));
        add(&conn, &input(c, a, 1, 0, 300));

        let all = list(&conn, &TransferFilter::default()).unwrap();
        assert_eq!(
            all.iter().map(|t| t.occurred_at).collect::<Vec<_>>(),
            [300, 200, 100]
        );

        let of_a = list(
            &conn,
            &TransferFilter {
                account_id: Some(a),
                ..Default::default()
            },
        )
        .unwrap();
        assert_eq!(of_a.len(), 2); // một lần đi, một lần đến

        let range = TransferFilter {
            from: Some(150),
            to: Some(300),
            ..Default::default()
        };
        assert_eq!(list(&conn, &range).unwrap().len(), 1);
    }

    #[test]
    fn frequent_pairs_rank_by_count_and_skip_archived() {
        let conn = open_in_memory().unwrap();
        let a = account(&conn, "A", 0);
        let b = account(&conn, "B", 0);
        let c = account(&conn, "C", 0);
        add(&conn, &input(a, b, 1, 0, 1));
        add(&conn, &input(a, b, 1, 0, 2));
        add(&conn, &input(b, c, 1, 0, 3));

        let pairs = frequent_pairs(&conn, 5).unwrap();
        assert_eq!(
            (
                pairs[0].from_account_id,
                pairs[0].to_account_id,
                pairs[0].count
            ),
            (a, b, 2)
        );
        assert_eq!(pairs.len(), 2);

        set_archived(&conn, c, true, 9).unwrap();
        assert_eq!(frequent_pairs(&conn, 5).unwrap().len(), 1);
    }
}
