//! Truy vấn phục vụ tự phân loại và gán danh mục hàng loạt.

use std::collections::HashMap;

use rusqlite::{Connection, params};

use super::{
    logic::{HistoryRow, suggest},
    model::{CategoryAssignment, CategoryChange, CategoryShare, CategorySuggestion, MixedGroup, UncategorizedGroup},
};
use crate::core::{
    error::{AppError, AppResult},
    flow::Flow,
    text::normalize_for_search,
};

/// Tiêu đề phải có ít nhất từng này giao dịch mới đáng nhắc "đang bị xếp lẫn".
const MIN_MIXED_COUNT: u32 = 3;

fn history(conn: &Connection, kind: Flow) -> AppResult<Vec<HistoryRow>> {
    let mut stmt = conn.prepare(
        "SELECT t.title_key, t.category_id, COUNT(*), MAX(t.occurred_at)
         FROM transactions t JOIN categories c ON c.id = t.category_id
         WHERE t.kind = ?1 AND c.kind = ?1 AND c.archived = 0 AND t.is_adjustment = 0 AND t.title_key <> ''
         GROUP BY t.title_key, t.category_id",
    )?;
    let rows = stmt.query_map(params![kind], |r| {
        Ok(HistoryRow { title_key: r.get(0)?, category_id: r.get(1)?, uses: r.get(2)?, last_at: r.get(3)? })
    })?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

/// Tên đã bỏ dấu của các danh mục tự đặt còn dùng (danh mục mặc định dịch theo khoá nên không so tên).
fn category_names(conn: &Connection, kind: Flow) -> AppResult<Vec<(i64, String)>> {
    let mut stmt = conn.prepare("SELECT id, name FROM categories WHERE kind = ?1 AND archived = 0 AND name IS NOT NULL")?;
    let rows = stmt.query_map(params![kind], |r| Ok((r.get::<_, i64>(0)?, r.get::<_, String>(1)?)))?;
    Ok(rows
        .collect::<Result<Vec<_>, _>>()?
        .into_iter()
        .map(|(id, name)| (id, normalize_for_search(&name)))
        .collect())
}

/// Danh mục đề xuất cho tiêu đề đang nhập.
pub fn suggest_for_title(conn: &Connection, title: &str, kind: Flow) -> AppResult<Option<CategorySuggestion>> {
    let key = normalize_for_search(title);
    if key.is_empty() {
        return Ok(None);
    }
    Ok(suggest(&history(conn, kind)?, &category_names(conn, kind)?, &key))
}

/// Giao dịch chưa có danh mục, gom theo tiêu đề; nhóm có đề xuất đứng trước, rồi nhóm nhiều giao dịch hơn.
/// Giao dịch không tiêu đề gộp thành một nhóm cho mỗi loại (không đề xuất, vì mỗi cái một nội dung).
pub fn uncategorized(conn: &Connection) -> AppResult<Vec<UncategorizedGroup>> {
    let mut stmt = conn.prepare(
        "SELECT title_key, kind, title, amount FROM transactions
         WHERE category_id IS NULL AND is_adjustment = 0
         ORDER BY occurred_at DESC, id DESC",
    )?;
    let rows = stmt.query_map([], |r| {
        Ok((r.get::<_, String>(0)?, r.get::<_, Flow>(1)?, r.get::<_, String>(2)?, r.get::<_, i64>(3)?))
    })?;
    let mut groups: Vec<UncategorizedGroup> = Vec::new();
    let mut index: HashMap<(String, Flow), usize> = HashMap::new();
    for row in rows {
        let (title_key, kind, title, amount) = row?;
        let at = *index.entry((title_key.clone(), kind)).or_insert_with(|| {
            // Dòng đầu tiên gặp là lần gần nhất
            groups.push(UncategorizedGroup { title, title_key, kind, count: 0, total: 0, suggestion: None });
            groups.len() - 1
        });
        groups[at].count += 1;
        groups[at].total = groups[at].total.saturating_add(amount);
    }
    for kind in [Flow::Expense, Flow::Income] {
        let known = history(conn, kind)?;
        let names = category_names(conn, kind)?;
        for group in groups.iter_mut().filter(|g| g.kind == kind) {
            group.suggestion = suggest(&known, &names, &group.title_key);
        }
    }
    groups.sort_by(|a, b| {
        (b.suggestion.is_some(), !b.title_key.is_empty(), b.count, b.total)
            .cmp(&(a.suggestion.is_some(), !a.title_key.is_empty(), a.count, a.total))
    });
    Ok(groups)
}

/// Tiêu đề đang bị xếp vào từ hai danh mục trở lên; nhiều giao dịch hơn đứng trước.
pub fn mixed(conn: &Connection) -> AppResult<Vec<MixedGroup>> {
    let mut stmt = conn.prepare(
        "SELECT t.title_key, t.kind, t.category_id, COUNT(*) AS uses,
                (SELECT x.title FROM transactions x WHERE x.title_key = t.title_key AND x.kind = t.kind
                 ORDER BY x.occurred_at DESC, x.id DESC LIMIT 1)
         FROM transactions t JOIN categories c ON c.id = t.category_id
         WHERE t.is_adjustment = 0 AND t.title_key <> '' AND c.archived = 0
         GROUP BY t.title_key, t.kind, t.category_id
         ORDER BY t.title_key, t.kind, uses DESC, MAX(t.occurred_at) DESC",
    )?;
    let rows = stmt.query_map([], |r| {
        Ok((r.get::<_, String>(0)?, r.get::<_, Flow>(1)?, r.get::<_, i64>(2)?, r.get::<_, u32>(3)?, r.get::<_, String>(4)?))
    })?;
    let mut groups: Vec<MixedGroup> = Vec::new();
    for row in rows {
        let (title_key, kind, category_id, uses, title) = row?;
        let same = groups.last().is_some_and(|g| g.title_key == title_key && g.kind == kind);
        if !same {
            groups.push(MixedGroup { title, title_key, kind, count: 0, shares: Vec::new() });
        }
        if let Some(group) = groups.last_mut() {
            group.count += uses;
            group.shares.push(CategoryShare { category_id, uses });
        }
    }
    groups.retain(|g| g.shares.len() > 1 && g.count >= MIN_MIXED_COUNT);
    groups.sort_by(|a, b| b.count.cmp(&a.count).then_with(|| a.title_key.cmp(&b.title_key)));
    Ok(groups)
}

/// Gán hàng loạt trong một giao dịch DB: hoặc xong hết, hoặc không đổi gì. Trả về danh mục cũ để hoàn tác.
pub fn assign(conn: &mut Connection, items: &[CategoryAssignment], now_ms: i64) -> AppResult<Vec<CategoryChange>> {
    let tx = conn.transaction()?;
    let mut changes = Vec::new();
    for item in items {
        if item.title_key.is_empty() {
            return Err(AppError::InvalidInput("cannot bulk assign untitled transactions".into()));
        }
        let fits: bool = tx.query_row(
            "SELECT EXISTS(SELECT 1 FROM categories WHERE id = ?1 AND kind = ?2 AND archived = 0)",
            params![item.category_id, item.kind],
            |r| r.get(0),
        )?;
        if !fits {
            return Err(AppError::InvalidInput("category does not match".into()));
        }
        let filter = "title_key = ?1 AND kind = ?2 AND is_adjustment = 0
                      AND category_id IS NOT ?3 AND (?4 = 0 OR category_id IS NULL)";
        {
            let mut stmt = tx.prepare(&format!("SELECT id, category_id FROM transactions WHERE {filter}"))?;
            let rows = stmt.query_map(
                params![item.title_key, item.kind, item.category_id, item.only_uncategorized],
                |r| Ok(CategoryChange { transaction_id: r.get(0)?, previous_category_id: r.get(1)? }),
            )?;
            for row in rows {
                changes.push(row?);
            }
        }
        tx.execute(
            &format!("UPDATE transactions SET category_id = ?3, updated_at = ?5 WHERE {filter}"),
            params![item.title_key, item.kind, item.category_id, item.only_uncategorized, now_ms],
        )?;
    }
    tx.commit()?;
    Ok(changes)
}

/// Hoàn tác một lần gán: trả mỗi giao dịch về danh mục cũ. Giao dịch hay danh mục đã bị xoá thì bỏ qua.
pub fn restore(conn: &mut Connection, changes: &[CategoryChange], now_ms: i64) -> AppResult<()> {
    let tx = conn.transaction()?;
    // Gán nhiều lần lên cùng giao dịch: trả ngược thứ tự để về đúng trạng thái đầu
    for change in changes.iter().rev() {
        tx.execute(
            "UPDATE transactions SET category_id = ?2, updated_at = ?3
             WHERE id = ?1 AND (?2 IS NULL OR EXISTS(SELECT 1 FROM categories WHERE id = ?2))",
            params![change.transaction_id, change.previous_category_id, now_ms],
        )?;
    }
    tx.commit()?;
    Ok(())
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::{
        core::db::open_in_memory,
        features::{
            categories::repo as categories,
            transactions::{logic::clean, model::TransactionInput, repo as transactions},
        },
    };

    fn setup() -> (Connection, i64, i64) {
        let conn = open_in_memory().unwrap();
        conn.execute("INSERT INTO accounts (name, kind, created_at, updated_at) VALUES ('A', 'cash', 1, 1)", []).unwrap();
        let food = categories::insert(&conn, "Ăn uống riêng", Flow::Expense, None, None, 1).unwrap().id;
        let bill = categories::insert(&conn, "Linh tinh", Flow::Expense, None, None, 1).unwrap().id;
        (conn, food, bill)
    }

    fn add(conn: &Connection, title: &str, category: Option<i64>, at: i64) -> i64 {
        let input = TransactionInput {
            account_id: 1,
            category_id: category,
            kind: Flow::Expense,
            amount: 10_000,
            title: title.into(),
            note: None,
            occurred_at: at,
        };
        let c = clean(&input).unwrap();
        transactions::insert(conn, &input, &c, at).unwrap().id
    }

    fn category_of(conn: &Connection, id: i64) -> Option<i64> {
        conn.query_row("SELECT category_id FROM transactions WHERE id = ?1", [id], |r| r.get(0)).unwrap()
    }

    #[test]
    fn suggests_from_history_ignoring_accents() {
        let (conn, food, _) = setup();
        add(&conn, "Ăn Sáng", Some(food), 1);
        let got = suggest_for_title(&conn, "an sang", Flow::Expense).unwrap().unwrap();
        assert_eq!(got.category_id, food);
        assert!(suggest_for_title(&conn, "an sang", Flow::Income).unwrap().is_none());
        assert!(suggest_for_title(&conn, "  ", Flow::Expense).unwrap().is_none());
    }

    #[test]
    fn groups_uncategorized_by_title_with_suggestions_first() {
        let (conn, food, _) = setup();
        add(&conn, "Ăn sáng", Some(food), 1);
        add(&conn, "ăn sáng", None, 2);
        add(&conn, "Ăn Sáng", None, 3);
        add(&conn, "Lạ hoắc", None, 4);
        add(&conn, "", None, 5);
        let got = uncategorized(&conn).unwrap();
        assert_eq!(got.len(), 3);
        assert_eq!((got[0].title.as_str(), got[0].count, got[0].total), ("Ăn Sáng", 2, 20_000));
        assert_eq!(got[0].suggestion.as_ref().map(|s| s.category_id), Some(food));
        assert!(got[1].suggestion.is_none());
        assert_eq!(got[2].title_key, ""); // nhóm không tiêu đề xuống cuối
    }

    #[test]
    fn finds_titles_spread_over_categories() {
        let (conn, food, bill) = setup();
        add(&conn, "Cà phê", Some(food), 1);
        add(&conn, "Cà phê", Some(food), 2);
        add(&conn, "cà phê", Some(bill), 3);
        add(&conn, "Phở", Some(food), 4);
        add(&conn, "Phở", Some(food), 5);
        add(&conn, "Phở", Some(food), 6);
        let got = mixed(&conn).unwrap();
        assert_eq!(got.len(), 1);
        assert_eq!(got[0].count, 3);
        assert_eq!(got[0].shares[0], CategoryShare { category_id: food, uses: 2 });
    }

    #[test]
    fn assign_only_uncategorized_then_unify_and_undo() {
        let (mut conn, food, bill) = setup();
        let a = add(&conn, "Cà phê", Some(bill), 1);
        let b = add(&conn, "Cà phê", None, 2);
        let item = |only| CategoryAssignment { title_key: "ca phe".into(), kind: Flow::Expense, category_id: food, only_uncategorized: only };

        let first = assign(&mut conn, &[item(true)], 10).unwrap();
        assert_eq!(first.len(), 1);
        assert_eq!((category_of(&conn, a), category_of(&conn, b)), (Some(bill), Some(food)));

        let second = assign(&mut conn, &[item(false)], 11).unwrap();
        assert_eq!(second.len(), 1);
        assert_eq!(category_of(&conn, a), Some(food));

        restore(&mut conn, &second, 12).unwrap();
        restore(&mut conn, &first, 13).unwrap();
        assert_eq!((category_of(&conn, a), category_of(&conn, b)), (Some(bill), None));
    }

    #[test]
    fn bad_assignment_changes_nothing() {
        let (mut conn, food, _) = setup();
        let a = add(&conn, "Cà phê", None, 1);
        let good = CategoryAssignment { title_key: "ca phe".into(), kind: Flow::Expense, category_id: food, only_uncategorized: true };
        let wrong_kind = CategoryAssignment { kind: Flow::Income, ..good.clone() };
        assert!(assign(&mut conn, &[good.clone(), wrong_kind], 2).is_err());
        assert_eq!(category_of(&conn, a), None);
        let untitled = CategoryAssignment { title_key: String::new(), ..good };
        assert!(assign(&mut conn, &[untitled], 3).is_err());
    }
}
