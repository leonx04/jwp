//! Lưu danh sách ảnh đính kèm theo giao dịch.

use rusqlite::{Connection, OptionalExtension, params};

use super::{
    logic::{MAX_PER_TRANSACTION, check_file_name},
    model::Attachment,
};
use crate::core::error::{AppError, AppResult};

fn row(r: &rusqlite::Row<'_>) -> rusqlite::Result<Attachment> {
    Ok(Attachment {
        id: r.get(0)?,
        transaction_id: r.get(1)?,
        file_name: r.get(2)?,
        created_at: r.get(3)?,
    })
}

pub fn list(conn: &Connection, transaction_id: i64) -> AppResult<Vec<Attachment>> {
    let mut stmt = conn.prepare(
        "SELECT id, transaction_id, file_name, created_at FROM transaction_attachments
         WHERE transaction_id = ?1 ORDER BY id",
    )?;
    let rows = stmt.query_map(params![transaction_id], row)?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

/// Gắn một file ảnh vào giao dịch. Giao dịch không có, đủ số ảnh, hoặc tên file đã dùng thì lỗi.
pub fn add(conn: &Connection, transaction_id: i64, file_name: &str, now_ms: i64) -> AppResult<Attachment> {
    let name = check_file_name(file_name)?;
    let exists: Option<i64> = conn
        .query_row("SELECT id FROM transactions WHERE id = ?1", params![transaction_id], |r| r.get(0))
        .optional()?;
    if exists.is_none() {
        return Err(AppError::NotFound("transaction".into()));
    }
    let count: i64 = conn.query_row(
        "SELECT COUNT(*) FROM transaction_attachments WHERE transaction_id = ?1",
        params![transaction_id],
        |r| r.get(0),
    )?;
    if usize::try_from(count).unwrap_or(usize::MAX) >= MAX_PER_TRANSACTION {
        return Err(AppError::InvalidInput("too many attachments".into()));
    }
    conn.execute(
        "INSERT INTO transaction_attachments (transaction_id, file_name, created_at) VALUES (?1, ?2, ?3)",
        params![transaction_id, name, now_ms],
    )?;
    Ok(conn.query_row(
        "SELECT id, transaction_id, file_name, created_at FROM transaction_attachments WHERE id = last_insert_rowid()",
        [],
        row,
    )?)
}

/// Bỏ một ảnh khỏi giao dịch; trả về tên file để app xoá file.
pub fn remove(conn: &Connection, id: i64) -> AppResult<String> {
    let name: Option<String> = conn
        .query_row("SELECT file_name FROM transaction_attachments WHERE id = ?1", params![id], |r| r.get(0))
        .optional()?;
    let name = name.ok_or_else(|| AppError::NotFound("attachment".into()))?;
    conn.execute("DELETE FROM transaction_attachments WHERE id = ?1", params![id])?;
    Ok(name)
}

/// Mọi tên file còn được dùng, để app dọn file mồ côi (giao dịch đã bị xoá).
pub fn all_file_names(conn: &Connection) -> AppResult<Vec<String>> {
    let mut stmt = conn.prepare("SELECT file_name FROM transaction_attachments")?;
    let rows = stmt.query_map([], |r| r.get(0))?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::core::db;

    fn setup() -> (Connection, i64) {
        let conn = db::open_in_memory().unwrap();
        conn.execute(
            "INSERT INTO accounts (name, kind, initial_balance, created_at, updated_at) VALUES ('v','cash',0,1,1)",
            [],
        )
        .unwrap();
        conn.execute(
            "INSERT INTO transactions (account_id, kind, amount, title, occurred_at, created_at, updated_at, search_key)
             VALUES (1,'expense',100,'t',1,1,1,'t')",
            [],
        )
        .unwrap();
        (conn, 1)
    }

    #[test]
    fn add_list_remove_roundtrip() {
        let (conn, tx) = setup();
        let a = add(&conn, tx, "abc.jpg", 10).unwrap();
        add(&conn, tx, "def.png", 11).unwrap();
        assert_eq!(list(&conn, tx).unwrap().len(), 2);
        assert_eq!(remove(&conn, a.id).unwrap(), "abc.jpg");
        assert_eq!(all_file_names(&conn).unwrap(), vec!["def.png".to_owned()]);
        assert!(remove(&conn, a.id).is_err());
    }

    #[test]
    fn limits_and_duplicates_are_rejected() {
        let (conn, tx) = setup();
        for i in 0..MAX_PER_TRANSACTION {
            add(&conn, tx, &format!("f{i}.jpg"), 1).unwrap();
        }
        assert!(add(&conn, tx, "extra.jpg", 1).is_err());
        assert!(add(&conn, 99, "x.jpg", 1).is_err());
        let (conn2, tx2) = setup();
        add(&conn2, tx2, "same.jpg", 1).unwrap();
        assert!(add(&conn2, tx2, "same.jpg", 1).is_err());
    }

    #[test]
    fn deleting_the_transaction_drops_its_attachments() {
        let (conn, tx) = setup();
        add(&conn, tx, "abc.jpg", 1).unwrap();
        conn.execute("DELETE FROM transactions WHERE id = ?1", params![tx]).unwrap();
        assert!(all_file_names(&conn).unwrap().is_empty());
    }
}
