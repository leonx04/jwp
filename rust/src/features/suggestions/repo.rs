//! Truy vấn gợi ý tiêu đề.

use rusqlite::{Connection, params};

use super::model::TitleSuggestion;
use crate::core::{error::AppResult, flow::Flow, text::normalize_for_search};

/// Số gợi ý tối đa trả về.
pub const MAX_SUGGESTIONS: u32 = 8;

/// Gợi ý tiêu đề theo tiền tố (bỏ dấu, không phân biệt hoa thường), dùng nhiều nhất trước,
/// bằng nhau thì lần dùng gần nhất trước. Tiền tố rỗng → các tiêu đề hay dùng nhất.
/// Mỗi (tiêu đề, loại) chỉ xuất hiện một lần, mang theo giá trị của lần dùng gần nhất.
pub fn suggest(
    conn: &Connection,
    prefix: &str,
    kind: Option<Flow>,
    limit: u32,
) -> AppResult<Vec<TitleSuggestion>> {
    let key = normalize_for_search(prefix);
    let pattern = format!("{}%", escape_like(&key));
    let mut stmt = conn.prepare(
        "SELECT t.title, t.kind, t.amount, t.account_id, t.category_id, g.uses
         FROM transactions t
         JOIN (
             SELECT title_key, kind, COUNT(*) AS uses, MAX(occurred_at * 1000000 + id) AS last_pos
             FROM transactions
             WHERE title <> '' AND is_adjustment = 0
               AND (?3 IS NULL OR kind = ?3)
               AND title_key LIKE ?1 ESCAPE '\\'
             GROUP BY title_key, kind
         ) g ON g.title_key = t.title_key AND g.kind = t.kind
            AND (t.occurred_at * 1000000 + t.id) = g.last_pos
         ORDER BY g.uses DESC, t.occurred_at DESC
         LIMIT ?2",
    )?;
    let rows = stmt.query_map(params![pattern, limit.min(MAX_SUGGESTIONS), kind], |r| {
        Ok(TitleSuggestion {
            title: r.get(0)?,
            kind: r.get(1)?,
            amount: r.get(2)?,
            account_id: r.get(3)?,
            category_id: r.get(4)?,
            uses: r.get(5)?,
        })
    })?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

fn escape_like(s: &str) -> String {
    s.replace('\\', "\\\\")
        .replace('%', "\\%")
        .replace('_', "\\_")
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::{
        core::db::open_in_memory,
        features::transactions::{logic::clean, model::TransactionInput, repo as transactions},
    };

    fn add(conn: &Connection, title: &str, kind: Flow, amount: i64, at: i64) {
        let input = TransactionInput {
            account_id: 1,
            category_id: None,
            kind,
            amount,
            title: title.into(),
            note: None,
            occurred_at: at,
        };
        let c = clean(&input).unwrap();
        transactions::insert(conn, &input, &c, at).unwrap();
    }

    fn setup() -> Connection {
        let conn = open_in_memory().unwrap();
        conn.execute(
            "INSERT INTO accounts (name, kind, created_at, updated_at) VALUES ('A', 'cash', 1, 1)",
            [],
        )
        .unwrap();
        conn
    }

    #[test]
    fn ranks_by_usage_and_carries_latest_amount() {
        let conn = setup();
        add(&conn, "Phở bò", Flow::Expense, 40_000, 1);
        add(&conn, "Phở bò", Flow::Expense, 50_000, 3);
        add(&conn, "Phở gà", Flow::Expense, 45_000, 2);

        let got = suggest(&conn, "pho", None, 8).unwrap();
        assert_eq!(got.len(), 2);
        assert_eq!(got[0].title, "Phở bò");
        assert_eq!(got[0].uses, 2);
        assert_eq!(got[0].amount, 50_000); // lần gần nhất
        assert_eq!(got[1].title, "Phở gà");
    }

    #[test]
    fn empty_prefix_lists_top_titles_and_respects_kind() {
        let conn = setup();
        add(&conn, "Lương", Flow::Income, 10_000_000, 1);
        add(&conn, "Cà phê", Flow::Expense, 30_000, 2);
        assert_eq!(suggest(&conn, "", None, 8).unwrap().len(), 2);
        let income = suggest(&conn, "", Some(Flow::Income), 8).unwrap();
        assert_eq!(income.len(), 1);
        assert_eq!(income[0].title, "Lương");
    }

    #[test]
    fn prefix_is_literal_and_untitled_rows_are_skipped() {
        let conn = setup();
        add(&conn, "", Flow::Expense, 1_000, 1);
        add(&conn, "50% off", Flow::Expense, 2_000, 2);
        assert!(suggest(&conn, "%", None, 8).unwrap().is_empty());
        assert_eq!(suggest(&conn, "50%", None, 8).unwrap().len(), 1);
        assert!(suggest(&conn, "zzz", None, 8).unwrap().is_empty());
        assert_eq!(suggest(&conn, "", None, 8).unwrap().len(), 1);
    }

    #[test]
    fn limit_is_capped() {
        let conn = setup();
        for i in 0..12 {
            add(&conn, &format!("Mục {i}"), Flow::Expense, 1_000, i + 1);
        }
        assert_eq!(
            suggest(&conn, "", None, 100).unwrap().len(),
            MAX_SUGGESTIONS as usize
        );
        assert_eq!(suggest(&conn, "", None, 3).unwrap().len(), 3);
    }
}
