//! Truy vấn SQL cho danh mục.

use rusqlite::{Connection, OptionalExtension, Row, params};

use super::model::Category;
use crate::core::{
    error::{AppError, AppResult},
    flow::Flow,
    validate::{check_color, clean_name},
};

pub const MAX_NAME_LEN: usize = 40;

const SELECT: &str = "SELECT id, key, name, kind, color, archived FROM categories";

fn map_row(row: &Row<'_>) -> rusqlite::Result<Category> {
    Ok(Category {
        id: row.get(0)?,
        key: row.get(1)?,
        name: row.get(2)?,
        kind: row.get::<_, Flow>(3)?,
        color: row.get(4)?,
        archived: row.get(5)?,
    })
}

pub fn list(conn: &Connection, include_archived: bool) -> AppResult<Vec<Category>> {
    let sql = format!("{SELECT} WHERE (?1 OR archived = 0) ORDER BY kind DESC, sort_order, id");
    let mut stmt = conn.prepare(&sql)?;
    let rows = stmt.query_map(params![include_archived], map_row)?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

pub fn get(conn: &Connection, id: i64) -> AppResult<Category> {
    let sql = format!("{SELECT} WHERE id = ?1");
    conn.query_row(&sql, params![id], map_row)
        .optional()?
        .ok_or_else(|| AppError::NotFound(format!("category {id}")))
}

pub fn insert(
    conn: &Connection,
    name: &str,
    kind: Flow,
    color: Option<&str>,
    now_ms: i64,
) -> AppResult<Category> {
    let name = clean_name(name, MAX_NAME_LEN)?;
    let color = check_color(color)?;
    let next_order: i64 = conn.query_row(
        "SELECT COALESCE(MAX(sort_order), 0) + 1 FROM categories WHERE kind = ?1",
        params![kind],
        |r| r.get(0),
    )?;
    conn.execute(
        "INSERT INTO categories (name, kind, color, sort_order, created_at, updated_at)
         VALUES (?1, ?2, ?3, ?4, ?5, ?5)",
        params![name, kind, color, next_order, now_ms],
    )?;
    get(conn, conn.last_insert_rowid())
}

/// Sửa danh mục tự tạo. Danh mục mặc định (có `key`) không đổi tên được.
pub fn update(
    conn: &Connection,
    id: i64,
    name: &str,
    color: Option<&str>,
    now_ms: i64,
) -> AppResult<Category> {
    let existing = get(conn, id)?;
    if existing.key.is_some() {
        return Err(AppError::InvalidInput("built-in category".into()));
    }
    let name = clean_name(name, MAX_NAME_LEN)?;
    let color = check_color(color)?;
    conn.execute(
        "UPDATE categories SET name = ?2, color = ?3, updated_at = ?4 WHERE id = ?1",
        params![id, name, color, now_ms],
    )?;
    get(conn, id)
}

/// Ẩn hoặc hiện danh mục (giữ lại để lịch sử giao dịch vẫn hiển thị đúng).
pub fn set_archived(
    conn: &Connection,
    id: i64,
    archived: bool,
    now_ms: i64,
) -> AppResult<Category> {
    let changed = conn.execute(
        "UPDATE categories SET archived = ?2, updated_at = ?3 WHERE id = ?1",
        params![id, archived, now_ms],
    )?;
    if changed == 0 {
        return Err(AppError::NotFound(format!("category {id}")));
    }
    get(conn, id)
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::core::db::open_in_memory;

    #[test]
    fn defaults_are_seeded_for_both_kinds() {
        let conn = open_in_memory().unwrap();
        let all = list(&conn, false).unwrap();
        assert!(
            all.iter()
                .any(|c| c.key.as_deref() == Some("food") && c.kind == Flow::Expense)
        );
        assert!(
            all.iter()
                .any(|c| c.key.as_deref() == Some("salary") && c.kind == Flow::Income)
        );
        assert!(all.iter().all(|c| c.name.is_none()));
    }

    #[test]
    fn custom_category_can_be_created_and_renamed() {
        let conn = open_in_memory().unwrap();
        let c = insert(&conn, "  Cà phê ", Flow::Expense, Some("#AA5500"), 1).unwrap();
        assert_eq!(c.name.as_deref(), Some("Cà phê"));
        assert_eq!(c.color.as_deref(), Some("#aa5500"));
        let renamed = update(&conn, c.id, "Trà sữa", None, 2).unwrap();
        assert_eq!(renamed.name.as_deref(), Some("Trà sữa"));
    }

    #[test]
    fn built_in_category_cannot_be_renamed_but_can_be_archived() {
        let conn = open_in_memory().unwrap();
        let food = list(&conn, false)
            .unwrap()
            .into_iter()
            .find(|c| c.key.as_deref() == Some("food"))
            .unwrap();
        assert_eq!(
            update(&conn, food.id, "x", None, 1).unwrap_err().code(),
            "invalid_input"
        );
        assert!(set_archived(&conn, food.id, true, 1).unwrap().archived);
        assert!(list(&conn, false).unwrap().iter().all(|c| c.id != food.id));
    }

    #[test]
    fn rejects_empty_name_and_missing_id() {
        let conn = open_in_memory().unwrap();
        assert!(insert(&conn, "  ", Flow::Income, None, 1).is_err());
        assert_eq!(get(&conn, 9999).unwrap_err().code(), "not_found");
    }
}
