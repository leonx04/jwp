//! Lưu trữ và gợi ý phong bì.

use std::collections::{BTreeMap, HashMap};

use rusqlite::{Connection, OptionalExtension, Row, params};

use super::model::{Envelope, EnvelopeInput, EnvelopeSuggestion};
use crate::core::{
    calendar::Date,
    error::{AppError, AppResult},
    money::MAX_AMOUNT,
    text::normalize_for_search,
    validate::clean_name,
};

const MAX_NAME_LEN: usize = 60;
const SELECT: &str = "SELECT id, name, amount, category_id FROM pay_envelopes";

/// Gợi ý phong bì: danh mục có mức mỗi kỳ từ mức này trở lên...
const SUGGEST_MIN_AMOUNT: i64 = 500_000;
/// ...và xuất hiện ở ít nhất từng này kỳ.
const SUGGEST_MIN_CYCLES: usize = 2;
const MAX_SUGGESTIONS: usize = 4;

fn map_row(row: &Row<'_>) -> rusqlite::Result<Envelope> {
    Ok(Envelope { id: row.get(0)?, name: row.get(1)?, amount: row.get(2)?, category_id: row.get(3)? })
}

pub fn list(conn: &Connection) -> AppResult<Vec<Envelope>> {
    let mut stmt = conn.prepare(&format!("{SELECT} ORDER BY sort_order, id"))?;
    let rows = stmt.query_map([], map_row)?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

fn get(conn: &Connection, id: i64) -> AppResult<Envelope> {
    conn.query_row(&format!("{SELECT} WHERE id = ?1"), params![id], map_row)
        .optional()?
        .ok_or_else(|| AppError::NotFound(format!("envelope {id}")))
}

/// Kiểm tra dữ liệu; danh mục (nếu có) phải là danh mục chi và chưa thuộc phong bì khác.
fn check(conn: &Connection, input: &EnvelopeInput, own_id: Option<i64>) -> AppResult<String> {
    let name = clean_name(&input.name, MAX_NAME_LEN)?;
    if !(1..=MAX_AMOUNT).contains(&input.amount) {
        return Err(AppError::InvalidInput("envelope amount".into()));
    }
    if let Some(category) = input.category_id {
        let free: bool = conn.query_row(
            "SELECT EXISTS(SELECT 1 FROM categories WHERE id = ?1 AND kind = 'expense')
               AND NOT EXISTS(SELECT 1 FROM pay_envelopes WHERE category_id = ?1 AND id IS NOT ?2)",
            params![category, own_id],
            |r| r.get(0),
        )?;
        if !free {
            return Err(AppError::InvalidInput("envelope category".into()));
        }
    }
    Ok(name)
}

pub fn create(conn: &Connection, input: &EnvelopeInput, now_ms: i64) -> AppResult<Envelope> {
    let name = check(conn, input, None)?;
    conn.execute(
        "INSERT INTO pay_envelopes (name, amount, category_id, sort_order, created_at, updated_at)
         VALUES (?1, ?2, ?3, (SELECT COALESCE(MAX(sort_order), 0) + 1 FROM pay_envelopes), ?4, ?4)",
        params![name, input.amount, input.category_id, now_ms],
    )?;
    get(conn, conn.last_insert_rowid())
}

pub fn update(conn: &Connection, id: i64, input: &EnvelopeInput, now_ms: i64) -> AppResult<Envelope> {
    get(conn, id)?;
    let name = check(conn, input, Some(id))?;
    conn.execute(
        "UPDATE pay_envelopes SET name = ?2, amount = ?3, category_id = ?4, updated_at = ?5 WHERE id = ?1",
        params![id, name, input.amount, input.category_id, now_ms],
    )?;
    get(conn, id)
}

pub fn delete(conn: &Connection, id: i64) -> AppResult<()> {
    if conn.execute("DELETE FROM pay_envelopes WHERE id = ?1", params![id])? == 0 {
        return Err(AppError::NotFound(format!("envelope {id}")));
    }
    Ok(())
}

/// Tên danh mục (đã bỏ dấu) xuất hiện nguyên cụm trong tên một lịch chi.
fn covered_by_schedule(category_key: &str, schedule_titles: &[String]) -> bool {
    let needle = format!(" {category_key} ");
    !category_key.is_empty() && schedule_titles.iter().any(|title| format!(" {title} ").contains(&needle))
}

/// Danh mục chi lớn lặp lại qua các kỳ (`boundaries`: mốc đầu của từng kỳ đã qua, tăng dần, kèm mốc kết thúc),
/// chưa có phong bì và không phải khoản đã nằm trong lịch chi.
pub fn suggest(conn: &Connection, boundaries: &[Date]) -> AppResult<Vec<EnvelopeSuggestion>> {
    let mut per_category: HashMap<i64, BTreeMap<usize, i64>> = HashMap::new();
    let mut stmt = conn.prepare(
        "SELECT t.category_id, SUM(t.amount) FROM transactions t
         WHERE t.kind = 'expense' AND t.is_adjustment = 0 AND t.category_id IS NOT NULL
           AND t.occurred_at >= ?1 AND t.occurred_at < ?2
           AND NOT EXISTS(SELECT 1 FROM schedule_occurrences o WHERE o.transaction_id = t.id)
         GROUP BY t.category_id",
    )?;
    for (index, window) in boundaries.windows(2).enumerate() {
        let from = crate::core::calendar::local_start_ms(window[0]);
        let to = crate::core::calendar::local_start_ms(window[1]);
        let rows = stmt.query_map(params![from, to], |r| Ok((r.get::<_, i64>(0)?, r.get::<_, i64>(1)?)))?;
        for row in rows {
            let (category, sum) = row?;
            per_category.entry(category).or_default().insert(index, sum);
        }
    }

    // Tên các lịch chi đang chạy: "SPayLater tháng 11" đã lo phần tiền của danh mục "Spaylater" dù lịch xếp danh mục khác
    let mut titles = conn.prepare("SELECT title_key FROM schedules WHERE active = 1 AND kind = 'expense' AND title_key <> ''")?;
    let scheduled: Vec<String> = titles.query_map([], |r| r.get(0))?.collect::<Result<Vec<_>, _>>()?;

    let mut out = Vec::new();
    for (category_id, cycles) in per_category {
        if cycles.len() < SUGGEST_MIN_CYCLES {
            continue;
        }
        let mut amounts: Vec<i64> = cycles.values().copied().collect();
        amounts.sort_unstable();
        let amount = amounts[(amounts.len() - 1) / 2];
        if amount < SUGGEST_MIN_AMOUNT {
            continue;
        }
        // Danh mục tự đặt mới có tên để đề xuất; đã có phong bì, đã lưu trữ hoặc đã có lịch chi thì bỏ
        let name: Option<String> = conn
            .query_row(
                "SELECT name FROM categories c WHERE c.id = ?1 AND c.archived = 0 AND c.name IS NOT NULL
                   AND NOT EXISTS(SELECT 1 FROM pay_envelopes e WHERE e.category_id = c.id)
                   AND NOT EXISTS(SELECT 1 FROM schedules s WHERE s.category_id = c.id AND s.active = 1 AND s.kind = 'expense')",
                params![category_id],
                |r| r.get(0),
            )
            .optional()?;
        if let Some(name) = name.filter(|n| !covered_by_schedule(&normalize_for_search(n), &scheduled)) {
            out.push(EnvelopeSuggestion {
                category_id,
                name,
                amount,
                cycles: u32::try_from(cycles.len()).unwrap_or(u32::MAX),
            });
        }
    }
    out.sort_by(|a, b| b.amount.cmp(&a.amount).then(a.category_id.cmp(&b.category_id)));
    out.truncate(MAX_SUGGESTIONS);
    Ok(out)
}
