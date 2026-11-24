//! Truy vấn SQL cho tag và liên kết tag–giao dịch.

use rusqlite::{Connection, OptionalExtension, Row, params};

use super::{logic::CleanTag, model::Tag};
use crate::core::error::{AppError, AppResult};

const SELECT: &str = "
    SELECT g.id, g.name, g.color,
           (SELECT COUNT(*) FROM transaction_tags tt WHERE tt.tag_id = g.id) AS usage_count
    FROM tags g";

fn map_row(row: &Row<'_>) -> rusqlite::Result<Tag> {
    Ok(Tag {
        id: row.get(0)?,
        name: row.get(1)?,
        color: row.get(2)?,
        usage_count: row.get(3)?,
    })
}

/// Mọi tag, dùng nhiều nhất trước, rồi theo tên.
pub fn list(conn: &Connection) -> AppResult<Vec<Tag>> {
    let sql = format!("{SELECT} ORDER BY usage_count DESC, g.name_key");
    let mut stmt = conn.prepare(&sql)?;
    let rows = stmt.query_map([], map_row)?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

/// Số nhãn gợi ý tối đa.
pub const MAX_SUGGESTIONS: u32 = 5;

/// Gợi ý nhãn cho một tiêu đề: các nhãn từng gắn vào giao dịch có cùng tiêu đề (không phân biệt dấu,
/// hoa thường), dùng nhiều lần nhất trước. Tiêu đề rỗng thì không gợi ý gì.
pub fn suggest_for_title(conn: &Connection, title: &str, limit: u32) -> AppResult<Vec<Tag>> {
    let key = crate::core::text::normalize_for_search(title);
    if key.is_empty() {
        return Ok(Vec::new());
    }
    let sql = format!(
        "{SELECT}
         JOIN (
             SELECT tt.tag_id AS tag_id, COUNT(*) AS uses
             FROM transaction_tags tt
             JOIN transactions t ON t.id = tt.transaction_id
             WHERE t.title_key = ?1
             GROUP BY tt.tag_id
         ) h ON h.tag_id = g.id
         ORDER BY h.uses DESC, usage_count DESC, g.name_key
         LIMIT ?2"
    );
    let mut stmt = conn.prepare(&sql)?;
    let rows = stmt.query_map(params![key, limit.min(MAX_SUGGESTIONS)], map_row)?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

pub fn get(conn: &Connection, id: i64) -> AppResult<Tag> {
    let sql = format!("{SELECT} WHERE g.id = ?1");
    conn.query_row(&sql, params![id], map_row)
        .optional()?
        .ok_or_else(|| AppError::NotFound(format!("tag {id}")))
}

/// Tên (đã bỏ dấu) phải chưa có tag nào khác dùng.
fn ensure_unique(conn: &Connection, name_key: &str, own_id: Option<i64>) -> AppResult<()> {
    let taken: bool = conn.query_row(
        "SELECT EXISTS(SELECT 1 FROM tags WHERE name_key = ?1 AND (?2 IS NULL OR id <> ?2))",
        params![name_key, own_id],
        |r| r.get(0),
    )?;
    if taken {
        Err(AppError::InvalidInput("duplicate tag name".into()))
    } else {
        Ok(())
    }
}

pub fn insert(conn: &Connection, data: &CleanTag, now_ms: i64) -> AppResult<Tag> {
    ensure_unique(conn, &data.name_key, None)?;
    conn.execute(
        "INSERT INTO tags (name, name_key, color, created_at, updated_at)
         VALUES (?1, ?2, ?3, ?4, ?4)",
        params![data.name, data.name_key, data.color, now_ms],
    )?;
    get(conn, conn.last_insert_rowid())
}

pub fn update(conn: &Connection, id: i64, data: &CleanTag, now_ms: i64) -> AppResult<Tag> {
    get(conn, id)?; // báo not_found sớm
    ensure_unique(conn, &data.name_key, Some(id))?;
    conn.execute(
        "UPDATE tags SET name = ?2, name_key = ?3, color = ?4, updated_at = ?5 WHERE id = ?1",
        params![id, data.name, data.name_key, data.color, now_ms],
    )?;
    get(conn, id)
}

/// Xoá tag; liên kết với giao dịch tự mất, giao dịch giữ nguyên.
pub fn delete(conn: &Connection, id: i64) -> AppResult<()> {
    let changed = conn.execute("DELETE FROM tags WHERE id = ?1", params![id])?;
    if changed == 0 {
        return Err(AppError::NotFound(format!("tag {id}")));
    }
    Ok(())
}

/// Mã các tag của một giao dịch.
pub fn ids_of(conn: &Connection, transaction_id: i64) -> AppResult<Vec<i64>> {
    let mut stmt = conn
        .prepare("SELECT tag_id FROM transaction_tags WHERE transaction_id = ?1 ORDER BY tag_id")?;
    let rows = stmt.query_map(params![transaction_id], |r| r.get(0))?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

/// Đặt đúng tập tag cho một giao dịch (thay toàn bộ). Mọi tag phải tồn tại; trùng mã được bỏ.
pub fn set_for_transaction(
    conn: &Connection,
    transaction_id: i64,
    tag_ids: &[i64],
) -> AppResult<()> {
    let mut unique: Vec<i64> = tag_ids.to_vec();
    unique.sort_unstable();
    unique.dedup();
    for id in &unique {
        let exists: bool = conn.query_row(
            "SELECT EXISTS(SELECT 1 FROM tags WHERE id = ?1)",
            params![id],
            |r| r.get(0),
        )?;
        if !exists {
            return Err(AppError::NotFound(format!("tag {id}")));
        }
    }
    conn.execute(
        "DELETE FROM transaction_tags WHERE transaction_id = ?1",
        params![transaction_id],
    )?;
    for id in unique {
        conn.execute(
            "INSERT INTO transaction_tags (transaction_id, tag_id) VALUES (?1, ?2)",
            params![transaction_id, id],
        )?;
    }
    Ok(())
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::core::db::open_in_memory;
    use crate::features::tags::{logic::clean, model::TagInput};

    fn tag(conn: &Connection, name: &str) -> Tag {
        let data = clean(&TagInput {
            name: name.into(),
            color: None,
        })
        .unwrap();
        insert(conn, &data, 1).unwrap()
    }

    fn make_tx(conn: &Connection) -> i64 {
        conn.execute(
            "INSERT INTO accounts (name, kind, created_at, updated_at) VALUES ('A', 'cash', 1, 1)",
            [],
        )
        .unwrap();
        conn.execute(
            "INSERT INTO transactions (account_id, kind, amount, occurred_at, created_at, updated_at)
             VALUES (1, 'expense', 10, 1, 1, 1)",
            [],
        )
        .unwrap();
        conn.last_insert_rowid()
    }

    fn add_tx(conn: &Connection, title: &str) -> i64 {
        conn.execute(
            "INSERT INTO transactions (account_id, kind, amount, occurred_at, title, title_key, created_at, updated_at)
             VALUES (1, 'expense', 10, 1, ?1, ?2, 1, 1)",
            params![title, crate::core::text::normalize_for_search(title)],
        )
        .unwrap();
        conn.last_insert_rowid()
    }

    fn attach(conn: &Connection, tx: i64, tag: i64) {
        conn.execute(
            "INSERT INTO transaction_tags (transaction_id, tag_id) VALUES (?1, ?2)",
            params![tx, tag],
        )
        .unwrap();
    }

    #[test]
    fn suggests_tags_used_with_the_same_title_most_often_first() {
        let conn = open_in_memory().unwrap();
        make_tx(&conn);
        let (food, work, trip) = (tag(&conn, "Ăn sáng"), tag(&conn, "Công việc"), tag(&conn, "Du lịch"));
        let (a, b, c) = (add_tx(&conn, "Phở bò"), add_tx(&conn, "phở bo"), add_tx(&conn, "Cà phê"));
        attach(&conn, a, food.id);
        attach(&conn, a, work.id);
        attach(&conn, b, food.id);
        attach(&conn, c, trip.id);
        let got = suggest_for_title(&conn, "PHỞ BÒ", 5).unwrap();
        let names: Vec<_> = got.iter().map(|t| t.name.as_str()).collect();
        assert_eq!(names, ["Ăn sáng", "Công việc"]); // "Ăn sáng" dùng 2 lần, "Công việc" 1 lần
        assert!(suggest_for_title(&conn, "chưa từng có", 5).unwrap().is_empty());
        assert!(suggest_for_title(&conn, "   ", 5).unwrap().is_empty());
        assert_eq!(suggest_for_title(&conn, "phở bò", 1).unwrap().len(), 1);
    }

    #[test]
    fn create_list_update_delete() {
        let conn = open_in_memory().unwrap();
        let a = tag(&conn, "Du lịch");
        tag(&conn, "Ăn ngoài");
        assert_eq!(list(&conn).unwrap().len(), 2);

        let data = clean(&TagInput {
            name: "Du lịch hè".into(),
            color: Some("#ff8800".into()),
        })
        .unwrap();
        let updated = update(&conn, a.id, &data, 2).unwrap();
        assert_eq!(updated.name, "Du lịch hè");
        assert_eq!(updated.color.as_deref(), Some("#ff8800"));

        delete(&conn, a.id).unwrap();
        assert_eq!(list(&conn).unwrap().len(), 1);
        assert_eq!(delete(&conn, a.id).unwrap_err().code(), "not_found");
    }

    #[test]
    fn duplicate_names_are_rejected_ignoring_accents_and_case() {
        let conn = open_in_memory().unwrap();
        let first = tag(&conn, "Du lịch");
        let dup = clean(&TagInput {
            name: "DU LICH".into(),
            color: None,
        })
        .unwrap();
        assert_eq!(insert(&conn, &dup, 2).unwrap_err().code(), "invalid_input");
        // đổi tên chính nó thành cùng khoá thì được
        assert!(update(&conn, first.id, &dup, 3).is_ok());
    }

    #[test]
    fn set_for_transaction_replaces_and_counts_usage() {
        let conn = open_in_memory().unwrap();
        let a = tag(&conn, "A");
        let b = tag(&conn, "B");
        let tx = make_tx(&conn);

        set_for_transaction(&conn, tx, &[a.id, b.id, a.id]).unwrap(); // trùng mã được bỏ
        assert_eq!(ids_of(&conn, tx).unwrap(), vec![a.id, b.id]);
        assert_eq!(get(&conn, a.id).unwrap().usage_count, 1);

        set_for_transaction(&conn, tx, &[b.id]).unwrap();
        assert_eq!(ids_of(&conn, tx).unwrap(), vec![b.id]);
        assert_eq!(get(&conn, a.id).unwrap().usage_count, 0);
    }

    #[test]
    fn unknown_tag_is_rejected_and_nothing_changes() {
        let conn = open_in_memory().unwrap();
        let a = tag(&conn, "A");
        let tx = make_tx(&conn);
        set_for_transaction(&conn, tx, &[a.id]).unwrap();
        assert_eq!(
            set_for_transaction(&conn, tx, &[9999]).unwrap_err().code(),
            "not_found"
        );
        assert_eq!(ids_of(&conn, tx).unwrap(), vec![a.id]);
    }

    #[test]
    fn deleting_a_tag_unlinks_but_keeps_transactions() {
        let conn = open_in_memory().unwrap();
        let a = tag(&conn, "A");
        let tx = make_tx(&conn);
        set_for_transaction(&conn, tx, &[a.id]).unwrap();
        delete(&conn, a.id).unwrap();
        assert!(ids_of(&conn, tx).unwrap().is_empty());
        let still: i64 = conn
            .query_row("SELECT COUNT(*) FROM transactions", [], |r| r.get(0))
            .unwrap();
        assert_eq!(still, 1);
    }
}
