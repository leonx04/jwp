//! Truy vấn SQL cho ví.

use rusqlite::{Connection, OptionalExtension, Row, params};

use super::{
    logic::CleanAccount,
    model::{Account, AccountKind},
};
use crate::core::error::{AppError, AppResult};

/// Số dư = số dư ban đầu + thu − chi + tiền chuyển đến − (tiền chuyển đi + phí).
/// Dùng truy vấn con riêng cho từng bảng để các phép JOIN không nhân đôi dòng.
const SELECT_WITH_BALANCE: &str = "
    SELECT a.id, a.name, a.kind, a.initial_balance,
           a.initial_balance
             + COALESCE((SELECT SUM(CASE t.kind WHEN 'income' THEN t.amount ELSE -t.amount END)
                         FROM transactions t WHERE t.account_id = a.id), 0)
             + COALESCE((SELECT SUM(f.amount) FROM transfers f WHERE f.to_account_id = a.id), 0)
             - COALESCE((SELECT SUM(f.amount + f.fee) FROM transfers f
                         WHERE f.from_account_id = a.id), 0) AS balance,
           a.color, a.include_in_total, a.archived,
           a.credit_limit, a.statement_day, a.due_day, a.payment_account_id, a.icon
    FROM accounts a";

fn map_row(row: &Row<'_>) -> rusqlite::Result<Account> {
    Ok(Account {
        id: row.get(0)?,
        name: row.get(1)?,
        kind: row.get::<_, AccountKind>(2)?,
        initial_balance: row.get(3)?,
        balance: row.get(4)?,
        color: row.get(5)?,
        include_in_total: row.get(6)?,
        archived: row.get(7)?,
        credit_limit: row.get(8)?,
        statement_day: row.get(9)?,
        due_day: row.get(10)?,
        payment_account_id: row.get(11)?,
        icon: row.get(12)?,
    })
}

/// Ví thanh toán (nếu có) phải tồn tại và không phải chính ví đang sửa.
fn check_payment_account(
    conn: &Connection,
    own_id: Option<i64>,
    payment: Option<i64>,
) -> AppResult<()> {
    let Some(payment) = payment else {
        return Ok(());
    };
    if Some(payment) == own_id {
        return Err(AppError::InvalidInput("payment account is itself".into()));
    }
    let exists: bool = conn.query_row(
        "SELECT EXISTS(SELECT 1 FROM accounts WHERE id = ?1)",
        params![payment],
        |r| r.get(0),
    )?;
    if exists {
        Ok(())
    } else {
        Err(AppError::NotFound(format!("account {payment}")))
    }
}

/// Danh sách ví (mặc định bỏ ví đã lưu trữ), theo thứ tự hiển thị.
pub fn list(conn: &Connection, include_archived: bool) -> AppResult<Vec<Account>> {
    let sql = format!(
        "{SELECT_WITH_BALANCE}
         WHERE (?1 OR a.archived = 0)
         ORDER BY a.sort_order, a.id"
    );
    let mut stmt = conn.prepare(&sql)?;
    let rows = stmt.query_map(params![include_archived], map_row)?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

pub fn get(conn: &Connection, id: i64) -> AppResult<Account> {
    let sql = format!("{SELECT_WITH_BALANCE} WHERE a.id = ?1");
    conn.query_row(&sql, params![id], map_row)
        .optional()?
        .ok_or_else(|| AppError::NotFound(format!("account {id}")))
}

pub fn insert(
    conn: &Connection,
    kind: AccountKind,
    data: &CleanAccount,
    include_in_total: bool,
    now_ms: i64,
) -> AppResult<Account> {
    check_payment_account(conn, None, data.payment_account_id)?;
    let next_order: i64 = conn.query_row(
        "SELECT COALESCE(MAX(sort_order), 0) + 1 FROM accounts",
        [],
        |r| r.get(0),
    )?;
    conn.execute(
        "INSERT INTO accounts
            (name, kind, initial_balance, color, include_in_total, sort_order,
             credit_limit, statement_day, due_day, payment_account_id, icon, created_at, updated_at)
         VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?12, ?11, ?11)",
        params![
            data.name,
            kind,
            data.initial_balance,
            data.color,
            include_in_total,
            next_order,
            data.credit_limit,
            data.statement_day,
            data.due_day,
            data.payment_account_id,
            now_ms,
            data.icon
        ],
    )?;
    get(conn, conn.last_insert_rowid())
}

pub fn update(
    conn: &Connection,
    id: i64,
    kind: AccountKind,
    data: &CleanAccount,
    include_in_total: bool,
    now_ms: i64,
) -> AppResult<Account> {
    check_payment_account(conn, Some(id), data.payment_account_id)?;
    let changed = conn.execute(
        "UPDATE accounts
         SET name = ?2, kind = ?3, initial_balance = ?4, color = ?5, include_in_total = ?6,
             credit_limit = ?7, statement_day = ?8, due_day = ?9, payment_account_id = ?10,
             updated_at = ?11, icon = ?12
         WHERE id = ?1",
        params![
            id,
            data.name,
            kind,
            data.initial_balance,
            data.color,
            include_in_total,
            data.credit_limit,
            data.statement_day,
            data.due_day,
            data.payment_account_id,
            now_ms,
            data.icon
        ],
    )?;
    if changed == 0 {
        return Err(AppError::NotFound(format!("account {id}")));
    }
    get(conn, id)
}

/// Đặt lại thứ tự hiển thị theo danh sách `ids` (vị trí trong danh sách = thứ tự mới).
/// Ví không có trong danh sách xếp sau tất cả ví được nêu.
pub fn reorder(conn: &Connection, ids: &[i64], now_ms: i64) -> AppResult<()> {
    let tx = conn.unchecked_transaction()?;
    for (index, id) in ids.iter().enumerate() {
        let position = i64::try_from(index).unwrap_or(i64::MAX - 1_000_000) + 1;
        let changed = tx.execute(
            "UPDATE accounts SET sort_order = ?2, updated_at = ?3 WHERE id = ?1",
            params![id, position, now_ms],
        )?;
        if changed == 0 {
            return Err(AppError::NotFound(format!("account {id}")));
        }
    }
    // Các ví không được nêu xếp sau theo id (thứ tự mới luôn lớn hơn mọi vị trí đã gán)
    let offset = i64::try_from(ids.len()).unwrap_or(0);
    tx.execute(
        "UPDATE accounts SET sort_order = ?1 + id
         WHERE id NOT IN (SELECT value FROM json_each(?2))",
        params![
            offset,
            serde_json::to_string(ids).unwrap_or_else(|_| "[]".into())
        ],
    )?;
    tx.commit()?;
    Ok(())
}

/// Lưu trữ hoặc bỏ lưu trữ ví. Ví không bị xoá để giữ lịch sử giao dịch.
pub fn set_archived(conn: &Connection, id: i64, archived: bool, now_ms: i64) -> AppResult<Account> {
    let changed = conn.execute(
        "UPDATE accounts SET archived = ?2, updated_at = ?3 WHERE id = ?1",
        params![id, archived, now_ms],
    )?;
    if changed == 0 {
        return Err(AppError::NotFound(format!("account {id}")));
    }
    get(conn, id)
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::core::db::open_in_memory;

    fn clean(name: &str, balance: i64) -> CleanAccount {
        CleanAccount {
            name: name.into(),
            initial_balance: balance,
            ..Default::default()
        }
    }

    fn add_tx(conn: &Connection, account: i64, kind: &str, amount: i64) {
        conn.execute(
            "INSERT INTO transactions (account_id, kind, amount, occurred_at, created_at, updated_at)
             VALUES (?1, ?2, ?3, 1, 1, 1)",
            params![account, kind, amount],
        )
        .unwrap();
    }

    #[test]
    fn balance_is_initial_plus_income_minus_expense() {
        let conn = open_in_memory().unwrap();
        let a = insert(
            &conn,
            AccountKind::Cash,
            &clean("Tiền mặt", 100_000),
            true,
            1,
        )
        .unwrap();
        assert_eq!(a.balance, 100_000);
        add_tx(&conn, a.id, "income", 500_000);
        add_tx(&conn, a.id, "expense", 120_000);
        assert_eq!(get(&conn, a.id).unwrap().balance, 480_000);
    }

    #[test]
    fn accounts_do_not_mix_balances() {
        let conn = open_in_memory().unwrap();
        let a = insert(&conn, AccountKind::Cash, &clean("A", 0), true, 1).unwrap();
        let b = insert(&conn, AccountKind::Bank, &clean("B", 0), true, 1).unwrap();
        add_tx(&conn, a.id, "income", 100);
        assert_eq!(get(&conn, a.id).unwrap().balance, 100);
        assert_eq!(get(&conn, b.id).unwrap().balance, 0);
    }

    #[test]
    fn list_orders_and_hides_archived() {
        let conn = open_in_memory().unwrap();
        let a = insert(&conn, AccountKind::Cash, &clean("A", 0), true, 1).unwrap();
        insert(&conn, AccountKind::Bank, &clean("B", 0), true, 1).unwrap();
        set_archived(&conn, a.id, true, 2).unwrap();
        let names: Vec<_> = list(&conn, false)
            .unwrap()
            .into_iter()
            .map(|x| x.name)
            .collect();
        assert_eq!(names, ["B"]);
        assert_eq!(list(&conn, true).unwrap().len(), 2);
    }

    #[test]
    fn credit_fields_roundtrip_and_payment_account_is_checked() {
        let conn = open_in_memory().unwrap();
        let bank = insert(&conn, AccountKind::Bank, &clean("MB", 0), true, 1).unwrap();
        let mut data = clean("SPayLater", 0);
        data.credit_limit = Some(10_000_000);
        data.statement_day = Some(25);
        data.due_day = Some(10);
        data.payment_account_id = Some(bank.id);
        let card = insert(&conn, AccountKind::Credit, &data, true, 1).unwrap();
        assert_eq!(
            (
                card.credit_limit,
                card.statement_day,
                card.due_day,
                card.payment_account_id
            ),
            (Some(10_000_000), Some(25), Some(10), Some(bank.id))
        );

        // ví thanh toán không tồn tại hoặc chính nó
        data.payment_account_id = Some(9999);
        assert_eq!(
            update(&conn, card.id, AccountKind::Credit, &data, true, 2)
                .unwrap_err()
                .code(),
            "not_found"
        );
        data.payment_account_id = Some(card.id);
        assert_eq!(
            update(&conn, card.id, AccountKind::Credit, &data, true, 2)
                .unwrap_err()
                .code(),
            "invalid_input"
        );
    }

    #[test]
    fn reorder_applies_given_order_and_puts_others_last() {
        let conn = open_in_memory().unwrap();
        let a = insert(&conn, AccountKind::Cash, &clean("A", 0), true, 1).unwrap();
        let b = insert(&conn, AccountKind::Cash, &clean("B", 0), true, 1).unwrap();
        let c = insert(&conn, AccountKind::Cash, &clean("C", 0), true, 1).unwrap();
        reorder(&conn, &[c.id, a.id], 5).unwrap();
        let names: Vec<_> = list(&conn, true)
            .unwrap()
            .into_iter()
            .map(|x| x.name)
            .collect();
        assert_eq!(names, ["C", "A", "B"]);
        assert_eq!(reorder(&conn, &[9999], 5).unwrap_err().code(), "not_found");
        // B không bị đổi sau lỗi (transaction hoàn tác)
        assert_eq!(list(&conn, true).unwrap().last().map(|x| x.id), Some(b.id));
    }

    #[test]
    fn update_changes_fields_and_missing_is_not_found() {
        let conn = open_in_memory().unwrap();
        let a = insert(&conn, AccountKind::Cash, &clean("A", 0), true, 1).unwrap();
        let updated = update(
            &conn,
            a.id,
            AccountKind::Bank,
            &clean("Đổi tên", 10),
            false,
            2,
        )
        .unwrap();
        assert_eq!(updated.name, "Đổi tên");
        assert_eq!(updated.kind, AccountKind::Bank);
        assert!(!updated.include_in_total);
        let err = update(&conn, 999, AccountKind::Cash, &clean("x", 0), true, 2).unwrap_err();
        assert_eq!(err.code(), "not_found");
    }

    #[test]
    fn archived_account_keeps_history() {
        let conn = open_in_memory().unwrap();
        let a = insert(&conn, AccountKind::Cash, &clean("A", 0), true, 1).unwrap();
        add_tx(&conn, a.id, "income", 100);
        let archived = set_archived(&conn, a.id, true, 2).unwrap();
        assert!(archived.archived);
        assert_eq!(archived.balance, 100);
    }

    #[test]
    fn icon_roundtrips_and_bad_key_is_rejected() {
        let conn = open_in_memory().unwrap();
        let mut data = clean("A", 0);
        data.icon = Some("wallet-outline".into());
        let a = insert(&conn, AccountKind::Cash, &data, true, 1).unwrap();
        assert_eq!(a.icon.as_deref(), Some("wallet-outline"));
        data.icon = None;
        let cleared = update(&conn, a.id, AccountKind::Cash, &data, true, 2).unwrap();
        assert_eq!(cleared.icon, None);

        let bad = crate::features::accounts::model::AccountInput {
            name: "B".into(),
            kind: AccountKind::Cash,
            initial_balance: 0,
            color: None,
            include_in_total: true,
            credit_limit: None,
            statement_day: None,
            due_day: None,
            payment_account_id: None,
            icon: Some("Có Dấu".into()),
        };
        assert!(crate::features::accounts::logic::clean(&bad).is_err());
    }
}
