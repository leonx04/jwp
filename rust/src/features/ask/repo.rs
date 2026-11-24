//! Tính câu trả lời từ giao dịch. Giống thống kê: bỏ qua khoản điều chỉnh số dư; chỉ tính ví "tính vào tổng"
//! trừ khi câu hỏi nhắc đúng một ví.

use rusqlite::{Connection, ToSql, params_from_iter};

use super::model::Question;
use crate::{
    core::{error::AppResult, flow::Flow},
    features::transactions::{model::Transaction, repo as transactions},
};

/// Điều kiện lọc chung cho các truy vấn bên dưới; trả về mệnh đề `WHERE` và các giá trị theo thứ tự.
fn filters(q: &Question, flow: Flow, from: i64, to: i64) -> (String, Vec<Box<dyn ToSql>>) {
    let mut clauses = vec![
        "t.kind = ?".to_owned(),
        "t.occurred_at >= ?".to_owned(),
        "t.occurred_at < ?".to_owned(),
        "t.is_adjustment = 0".to_owned(),
    ];
    let mut values: Vec<Box<dyn ToSql>> = vec![Box::new(flow), Box::new(from), Box::new(to)];
    match q.account_id {
        Some(id) => {
            clauses.push("t.account_id = ?".to_owned());
            values.push(Box::new(id));
        }
        None => clauses.push("a.include_in_total = 1".to_owned()),
    }
    if let Some(id) = q.category_id {
        clauses.push("t.category_id = ?".to_owned());
        values.push(Box::new(id));
    }
    if let Some(keyword) = &q.keyword {
        // Từ khoá chỉ gồm chữ và số (đã bỏ dấu) nên không cần thoát ký tự đặc biệt của LIKE
        clauses.push("t.search_key LIKE ?".to_owned());
        values.push(Box::new(format!("%{keyword}%")));
    }
    (clauses.join(" AND "), values)
}

/// Tổng tiền và số giao dịch của một chiều trong `[from, to)` theo các điều kiện của câu hỏi.
pub fn total(conn: &Connection, q: &Question, flow: Flow, from: i64, to: i64) -> AppResult<(i64, i64)> {
    let (clause, values) = filters(q, flow, from, to);
    let sql = format!(
        "SELECT COALESCE(SUM(t.amount), 0), COUNT(*) FROM transactions t
         JOIN accounts a ON a.id = t.account_id WHERE {clause}"
    );
    Ok(conn.query_row(&sql, params_from_iter(values.iter().map(|v| v.as_ref())), |r| Ok((r.get(0)?, r.get(1)?)))?)
}

/// Khoản chi lớn nhất theo các điều kiện của câu hỏi.
pub fn biggest(conn: &Connection, q: &Question, from: i64, to: i64) -> AppResult<Option<Transaction>> {
    let (clause, values) = filters(q, Flow::Expense, from, to);
    let sql = format!(
        "SELECT t.id FROM transactions t JOIN accounts a ON a.id = t.account_id
         WHERE {clause} ORDER BY t.amount DESC, t.occurred_at DESC, t.id DESC LIMIT 1"
    );
    let id: Option<i64> = conn
        .query_row(&sql, params_from_iter(values.iter().map(|v| v.as_ref())), |r| r.get(0))
        .ok();
    id.map(|id| transactions::get(conn, id)).transpose()
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use rusqlite::params;

    use super::*;
    use crate::{
        core::db::open_in_memory,
        features::ask::model::{AskKind, AskPeriod},
    };

    fn q(category: Option<i64>, account: Option<i64>, keyword: Option<&str>) -> Question {
        Question {
            kind: AskKind::Spent,
            period: AskPeriod::ThisMonth,
            category_id: category,
            account_id: account,
            keyword: keyword.map(str::to_owned),
        }
    }

    fn setup() -> Connection {
        let conn = open_in_memory().unwrap();
        conn.execute("INSERT INTO accounts (name, kind, created_at, updated_at) VALUES ('A', 'cash', 1, 1)", []).unwrap();
        conn.execute("INSERT INTO accounts (name, kind, include_in_total, created_at, updated_at) VALUES ('Ẩn', 'cash', 0, 1, 1)", []).unwrap();
        conn
    }

    #[allow(clippy::too_many_arguments)] // mỗi tham số là một cột của giao dịch dựng cho test
    fn add(conn: &Connection, account: i64, cat: Option<i64>, kind: &str, amount: i64, at: i64, title: &str, adjustment: bool) {
        conn.execute(
            "INSERT INTO transactions (account_id, category_id, kind, amount, occurred_at, title, title_key, search_key, is_adjustment, created_at, updated_at)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, '', ?7, ?8, 1, 1)",
            params![account, cat, kind, amount, at, title, crate::core::text::normalize_for_search(title), adjustment],
        )
        .unwrap();
    }

    #[test]
    fn totals_respect_flow_range_and_adjustments() {
        let conn = setup();
        add(&conn, 1, None, "expense", 100, 10, "a", false);
        add(&conn, 1, None, "expense", 50, 20, "b", false);
        add(&conn, 1, None, "income", 999, 15, "c", false);
        add(&conn, 1, None, "expense", 7, 100, "ngoài khoảng", false);
        add(&conn, 1, None, "expense", 5_000, 12, "điều chỉnh", true);
        assert_eq!(total(&conn, &q(None, None, None), Flow::Expense, 0, 50).unwrap(), (150, 2));
        assert_eq!(total(&conn, &q(None, None, None), Flow::Income, 0, 50).unwrap(), (999, 1));
        assert_eq!(total(&conn, &q(None, None, None), Flow::Expense, 200, 300).unwrap(), (0, 0));
    }

    #[test]
    fn hidden_wallets_only_count_when_asked_for_directly() {
        let conn = setup();
        add(&conn, 1, None, "expense", 100, 10, "a", false);
        add(&conn, 2, None, "expense", 40, 11, "b", false);
        assert_eq!(total(&conn, &q(None, None, None), Flow::Expense, 0, 50).unwrap().0, 100);
        assert_eq!(total(&conn, &q(None, Some(2), None), Flow::Expense, 0, 50).unwrap().0, 40);
    }

    #[test]
    fn category_and_keyword_filters() {
        let conn = setup();
        add(&conn, 1, Some(5), "expense", 100, 10, "Phở bò", false);
        add(&conn, 1, Some(5), "expense", 30, 11, "Cà phê", false);
        add(&conn, 1, Some(6), "expense", 700, 12, "Đổ xăng", false);
        assert_eq!(total(&conn, &q(Some(5), None, None), Flow::Expense, 0, 50).unwrap(), (130, 2));
        assert_eq!(total(&conn, &q(None, None, Some("do xang")), Flow::Expense, 0, 50).unwrap(), (700, 1));
        // search_key trong DB đã bỏ dấu; từ khoá cũng đã bỏ dấu khi hiểu câu hỏi
        assert_eq!(total(&conn, &q(None, None, Some("khong co")), Flow::Expense, 0, 50).unwrap(), (0, 0));
    }

    #[test]
    fn biggest_returns_the_largest_expense() {
        let conn = setup();
        add(&conn, 1, None, "expense", 100, 10, "nhỏ", false);
        add(&conn, 1, None, "expense", 900, 11, "lớn", false);
        add(&conn, 1, None, "income", 5_000, 12, "thu", false);
        let top = biggest(&conn, &q(None, None, None), 0, 50).unwrap().unwrap();
        assert_eq!(top.amount, 900);
        assert!(biggest(&conn, &q(None, None, None), 100, 200).unwrap().is_none());
    }
}
