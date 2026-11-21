//! Truy vấn SQL cho danh mục.

use rusqlite::{Connection, OptionalExtension, Row, params};

use super::model::Category;
use crate::core::{
    error::{AppError, AppResult},
    flow::Flow,
    validate::{check_color, check_icon, clean_name},
};

pub const MAX_NAME_LEN: usize = 40;

const SELECT: &str = "SELECT id, key, name, kind, color, archived, icon FROM categories";

fn map_row(row: &Row<'_>) -> rusqlite::Result<Category> {
    Ok(Category {
        id: row.get(0)?,
        key: row.get(1)?,
        name: row.get(2)?,
        kind: row.get::<_, Flow>(3)?,
        color: row.get(4)?,
        archived: row.get(5)?,
        icon: row.get(6)?,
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
    icon: Option<&str>,
    now_ms: i64,
) -> AppResult<Category> {
    let name = clean_name(name, MAX_NAME_LEN)?;
    let color = check_color(color)?;
    let icon = check_icon(icon)?;
    let next_order: i64 = conn.query_row(
        "SELECT COALESCE(MAX(sort_order), 0) + 1 FROM categories WHERE kind = ?1",
        params![kind],
        |r| r.get(0),
    )?;
    conn.execute(
        "INSERT INTO categories (name, kind, color, icon, sort_order, created_at, updated_at)
         VALUES (?1, ?2, ?3, ?6, ?4, ?5, ?5)",
        params![name, kind, color, next_order, now_ms, icon],
    )?;
    get(conn, conn.last_insert_rowid())
}

/// Sửa danh mục. Danh mục tự tạo đổi được tên, màu, biểu tượng. Danh mục mặc định (có `key`)
/// không đổi tên được: để `name` rỗng và chỉ đổi màu, biểu tượng.
pub fn update(
    conn: &Connection,
    id: i64,
    name: &str,
    color: Option<&str>,
    icon: Option<&str>,
    now_ms: i64,
) -> AppResult<Category> {
    let existing = get(conn, id)?;
    let color = check_color(color)?;
    let icon = check_icon(icon)?;
    if existing.key.is_some() {
        if !name.trim().is_empty() {
            return Err(AppError::InvalidInput("built-in category".into()));
        }
        conn.execute(
            "UPDATE categories SET color = ?2, icon = ?3, updated_at = ?4 WHERE id = ?1",
            params![id, color, icon, now_ms],
        )?;
    } else {
        let name = clean_name(name, MAX_NAME_LEN)?;
        conn.execute(
            "UPDATE categories SET name = ?2, color = ?3, icon = ?4, updated_at = ?5 WHERE id = ?1",
            params![id, name, color, icon, now_ms],
        )?;
    }
    get(conn, id)
}

/// Đặt thứ tự hiển thị của các danh mục cùng chiều `kind` theo danh sách `ids`.
/// Danh mục cùng chiều không được nêu xếp sau; id sai chiều hoặc không tồn tại thì lỗi.
pub fn reorder(conn: &Connection, kind: Flow, ids: &[i64], now_ms: i64) -> AppResult<()> {
    let tx = conn.unchecked_transaction()?;
    for (index, id) in ids.iter().enumerate() {
        let position = i64::try_from(index).unwrap_or(i64::MAX - 1_000_000) + 1;
        let changed = tx.execute(
            "UPDATE categories SET sort_order = ?3, updated_at = ?4 WHERE id = ?1 AND kind = ?2",
            params![id, kind, position, now_ms],
        )?;
        if changed == 0 {
            return Err(AppError::NotFound(format!("category {id}")));
        }
    }
    let offset = i64::try_from(ids.len()).unwrap_or(0);
    tx.execute(
        "UPDATE categories SET sort_order = ?1 + id
         WHERE kind = ?3 AND id NOT IN (SELECT value FROM json_each(?2))",
        params![
            offset,
            serde_json::to_string(ids).unwrap_or_else(|_| "[]".into()),
            kind
        ],
    )?;
    tx.commit()?;
    Ok(())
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
        let c = insert(
            &conn,
            "  Cà phê ",
            Flow::Expense,
            Some("#AA5500"),
            Some("cafe-outline"),
            1,
        )
        .unwrap();
        assert_eq!(c.name.as_deref(), Some("Cà phê"));
        assert_eq!(c.color.as_deref(), Some("#aa5500"));
        let renamed = update(&conn, c.id, "Trà sữa", None, None, 2).unwrap();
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
            update(&conn, food.id, "x", None, None, 1)
                .unwrap_err()
                .code(),
            "invalid_input"
        );
        assert!(set_archived(&conn, food.id, true, 1).unwrap().archived);
        assert!(list(&conn, false).unwrap().iter().all(|c| c.id != food.id));
    }

    #[test]
    fn rejects_empty_name_and_missing_id() {
        let conn = open_in_memory().unwrap();
        assert!(insert(&conn, "  ", Flow::Income, None, None, 1).is_err());
        assert_eq!(get(&conn, 9999).unwrap_err().code(), "not_found");
    }

    #[test]
    fn icon_is_saved_validated_and_editable_on_built_in() {
        let conn = open_in_memory().unwrap();
        let c = insert(
            &conn,
            "Cà phê",
            Flow::Expense,
            None,
            Some("cafe-outline"),
            1,
        )
        .unwrap();
        assert_eq!(c.icon.as_deref(), Some("cafe-outline"));
        assert!(insert(&conn, "X", Flow::Expense, None, Some("Có Dấu"), 1).is_err());

        let food = list(&conn, false)
            .unwrap()
            .into_iter()
            .find(|c| c.key.as_deref() == Some("food"))
            .unwrap();
        assert_eq!(food.icon, None);
        // danh mục mặc định: tên rỗng thì chỉ đổi màu và biểu tượng
        let changed = update(
            &conn,
            food.id,
            "",
            Some("#112233"),
            Some("pizza-outline"),
            2,
        )
        .unwrap();
        assert_eq!(changed.icon.as_deref(), Some("pizza-outline"));
        assert_eq!(changed.color.as_deref(), Some("#112233"));
        assert!(changed.name.is_none());
    }

    #[test]
    fn reorder_applies_per_kind_and_rejects_wrong_kind() {
        let conn = open_in_memory().unwrap();
        let a = insert(&conn, "A", Flow::Expense, None, None, 1).unwrap();
        let b = insert(&conn, "B", Flow::Expense, None, None, 1).unwrap();
        let income_before: Vec<i64> = list(&conn, false)
            .unwrap()
            .into_iter()
            .filter(|c| c.kind == Flow::Income)
            .map(|c| c.id)
            .collect();

        reorder(&conn, Flow::Expense, &[b.id, a.id], 5).unwrap();
        let order: Vec<i64> = list(&conn, false)
            .unwrap()
            .into_iter()
            .filter(|c| c.kind == Flow::Expense)
            .map(|c| c.id)
            .collect();
        assert_eq!(&order[..2], &[b.id, a.id]);

        let income_after: Vec<i64> = list(&conn, false)
            .unwrap()
            .into_iter()
            .filter(|c| c.kind == Flow::Income)
            .map(|c| c.id)
            .collect();
        assert_eq!(income_before, income_after); // chiều khác không bị đụng

        // id thuộc chiều khác → lỗi, không đổi gì
        let income_id = income_after[0];
        assert_eq!(
            reorder(&conn, Flow::Expense, &[a.id, income_id], 6)
                .unwrap_err()
                .code(),
            "not_found"
        );
        let still: Vec<i64> = list(&conn, false)
            .unwrap()
            .into_iter()
            .filter(|c| c.kind == Flow::Expense)
            .map(|c| c.id)
            .collect();
        assert_eq!(&still[..2], &[b.id, a.id]);
    }
}
