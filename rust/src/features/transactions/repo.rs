//! Truy vấn SQL cho giao dịch.

use rusqlite::{Connection, OptionalExtension, Row, params};

use super::{
    logic::{self, CleanFilter, CleanTransaction, LIKE_ESCAPE},
    model::{FlowSummary, Transaction, TransactionFilter, TransactionInput},
};
use crate::{
    core::{
        error::{AppError, AppResult},
        flow::Flow,
        text::{normalize_for_search, search_key},
    },
    features::accounts::repo as accounts,
};

const SELECT: &str = "
    SELECT id, account_id, category_id, kind, amount, note, occurred_at, is_adjustment, title
    FROM transactions";

fn map_row(row: &Row<'_>) -> rusqlite::Result<Transaction> {
    Ok(Transaction {
        id: row.get(0)?,
        account_id: row.get(1)?,
        category_id: row.get(2)?,
        kind: row.get::<_, Flow>(3)?,
        amount: row.get(4)?,
        note: row.get(5)?,
        occurred_at: row.get(6)?,
        is_adjustment: row.get(7)?,
        title: row.get(8)?,
    })
}

pub fn get(conn: &Connection, id: i64) -> AppResult<Transaction> {
    let sql = format!("{SELECT} WHERE id = ?1");
    conn.query_row(&sql, params![id], map_row)
        .optional()?
        .ok_or_else(|| AppError::NotFound(format!("transaction {id}")))
}

/// Ví phải tồn tại và chưa lưu trữ; danh mục (nếu có) phải cùng chiều thu/chi và chưa ẩn.
fn check_references(conn: &Connection, input: &TransactionInput) -> AppResult<()> {
    let archived: Option<bool> = conn
        .query_row(
            "SELECT archived FROM accounts WHERE id = ?1",
            params![input.account_id],
            |r| r.get(0),
        )
        .optional()?;
    match archived {
        None => return Err(AppError::NotFound(format!("account {}", input.account_id))),
        Some(true) => return Err(AppError::InvalidInput("account archived".into())),
        Some(false) => {}
    }

    if let Some(category_id) = input.category_id {
        let row: Option<(Flow, bool)> = conn
            .query_row(
                "SELECT kind, archived FROM categories WHERE id = ?1",
                params![category_id],
                |r| Ok((r.get(0)?, r.get(1)?)),
            )
            .optional()?;
        match row {
            None => return Err(AppError::NotFound(format!("category {category_id}"))),
            Some((kind, archived)) if kind != input.kind || archived => {
                return Err(AppError::InvalidInput("category kind or archived".into()));
            }
            Some(_) => {}
        }
    }
    Ok(())
}

pub fn insert(
    conn: &Connection,
    input: &TransactionInput,
    clean: &CleanTransaction,
    now_ms: i64,
) -> AppResult<Transaction> {
    check_references(conn, input)?;
    conn.execute(
        "INSERT INTO transactions
            (account_id, category_id, kind, amount, note, occurred_at, title, title_key,
             search_key, created_at, updated_at)
         VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?10)",
        params![
            input.account_id,
            input.category_id,
            input.kind,
            input.amount,
            clean.note,
            input.occurred_at,
            clean.title,
            clean.title_key,
            clean.search_key,
            now_ms
        ],
    )?;
    get(conn, conn.last_insert_rowid())
}

/// Điền lại khoá tìm kiếm cho dòng chưa có (vd dòng tạo trước khi có cột `search_key`).
/// Chạy mỗi lần mở DB; rẻ vì chỉ chạm các dòng còn thiếu.
pub fn reindex_search_keys(conn: &Connection) -> AppResult<()> {
    let pending: Vec<(i64, String, Option<String>)> = {
        let mut stmt = conn.prepare(
            "SELECT id, title, note FROM transactions
             WHERE search_key = '' AND (title <> '' OR note IS NOT NULL)",
        )?;
        let rows = stmt.query_map([], |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?)))?;
        rows.collect::<Result<_, _>>()?
    };
    if pending.is_empty() {
        return Ok(());
    }
    let tx = conn.unchecked_transaction()?;
    for (id, title, note) in pending {
        tx.execute(
            "UPDATE transactions SET title_key = ?2, search_key = ?3 WHERE id = ?1",
            params![
                id,
                normalize_for_search(&title),
                search_key(&title, note.as_deref())
            ],
        )?;
    }
    tx.commit()?;
    Ok(())
}

/// Đưa số dư ví về đúng `target` bằng một giao dịch bù chênh lệch (không danh mục).
/// Trả `None` nếu số dư đã khớp, không cần điều chỉnh.
pub fn adjust_balance(
    conn: &Connection,
    account_id: i64,
    target: i64,
    occurred_at: i64,
    now_ms: i64,
) -> AppResult<Option<Transaction>> {
    let account = accounts::get(conn, account_id)?;
    if account.archived {
        return Err(AppError::InvalidInput("account archived".into()));
    }
    if occurred_at <= 0 {
        return Err(AppError::InvalidInput("occurred_at".into()));
    }
    let Some((kind, amount)) = logic::adjustment(account.balance, target)? else {
        return Ok(None);
    };
    conn.execute(
        "INSERT INTO transactions
            (account_id, category_id, kind, amount, note, occurred_at, is_adjustment,
             created_at, updated_at)
         VALUES (?1, NULL, ?2, ?3, NULL, ?4, 1, ?5, ?5)",
        params![account_id, kind, amount, occurred_at, now_ms],
    )?;
    get(conn, conn.last_insert_rowid()).map(Some)
}

pub fn update(
    conn: &Connection,
    id: i64,
    input: &TransactionInput,
    clean: &CleanTransaction,
    now_ms: i64,
) -> AppResult<Transaction> {
    get(conn, id)?; // báo not_found sớm
    check_references(conn, input)?;
    conn.execute(
        "UPDATE transactions
         SET account_id = ?2, category_id = ?3, kind = ?4, amount = ?5,
             note = ?6, occurred_at = ?7, title = ?8, title_key = ?9, search_key = ?10,
             updated_at = ?11
         WHERE id = ?1",
        params![
            id,
            input.account_id,
            input.category_id,
            input.kind,
            input.amount,
            clean.note,
            input.occurred_at,
            clean.title,
            clean.title_key,
            clean.search_key,
            now_ms
        ],
    )?;
    get(conn, id)
}

/// Tổng thu/chi trong `[from, to)`. Bỏ qua giao dịch điều chỉnh số dư và ví không tính vào tổng.
pub fn summary(conn: &Connection, from: i64, to: i64) -> AppResult<FlowSummary> {
    let (income, expense) = conn.query_row(
        "SELECT COALESCE(SUM(CASE WHEN t.kind = 'income' THEN t.amount END), 0),
                COALESCE(SUM(CASE WHEN t.kind = 'expense' THEN t.amount END), 0)
         FROM transactions t
         JOIN accounts a ON a.id = t.account_id
         WHERE t.occurred_at >= ?1 AND t.occurred_at < ?2
           AND t.is_adjustment = 0 AND a.include_in_total = 1",
        params![from, to],
        |r| Ok((r.get(0)?, r.get(1)?)),
    )?;
    Ok(FlowSummary { income, expense })
}

pub fn delete(conn: &Connection, id: i64) -> AppResult<()> {
    let changed = conn.execute("DELETE FROM transactions WHERE id = ?1", params![id])?;
    if changed == 0 {
        return Err(AppError::NotFound(format!("transaction {id}")));
    }
    Ok(())
}

/// Danh sách giao dịch, mới nhất trước.
pub fn list(conn: &Connection, filter: &TransactionFilter) -> AppResult<Vec<Transaction>> {
    let CleanFilter {
        search_pattern,
        limit,
        offset,
    } = logic::clean_filter(filter);
    let sql = format!(
        "{SELECT}
         WHERE (?1 IS NULL OR account_id = ?1)
           AND (?2 IS NULL OR category_id = ?2)
           AND (?3 IS NULL OR kind = ?3)
           AND (?4 IS NULL OR occurred_at >= ?4)
           AND (?5 IS NULL OR occurred_at < ?5)
           AND (?6 IS NULL OR search_key LIKE ?6 ESCAPE '{LIKE_ESCAPE}'
                OR EXISTS(SELECT 1 FROM transaction_items i
                          WHERE i.transaction_id = transactions.id AND i.name_key LIKE ?6 ESCAPE '{LIKE_ESCAPE}'))
           AND (?7 IS NULL OR id IN (SELECT transaction_id FROM transaction_tags WHERE tag_id = ?7))
           AND (?8 IS NULL OR amount >= ?8)
           AND (?9 IS NULL OR amount <= ?9)
         ORDER BY occurred_at DESC, id DESC
         LIMIT ?10 OFFSET ?11"
    );
    let mut stmt = conn.prepare(&sql)?;
    let rows = stmt.query_map(
        params![
            filter.account_id,
            filter.category_id,
            filter.kind,
            filter.from,
            filter.to,
            search_pattern,
            filter.tag_id,
            filter.min_amount,
            filter.max_amount,
            limit,
            offset
        ],
        map_row,
    )?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::{
        core::db::open_in_memory,
        features::{
            accounts::{
                self,
                model::AccountKind,
                repo::{get as get_account, set_archived},
            },
            categories::repo as categories,
        },
    };

    fn make_account(conn: &Connection, name: &str) -> i64 {
        let data = accounts_clean(name);
        accounts::repo::insert(conn, AccountKind::Cash, &data, true, 1)
            .unwrap()
            .id
    }

    fn accounts_clean(name: &str) -> accounts::logic::CleanAccount {
        accounts::logic::CleanAccount {
            name: name.into(),
            ..Default::default()
        }
    }

    fn category_id(conn: &Connection, key: &str) -> i64 {
        categories::list(conn, false)
            .unwrap()
            .into_iter()
            .find(|c| c.key.as_deref() == Some(key))
            .unwrap()
            .id
    }

    fn input(account_id: i64, kind: Flow, amount: i64, at: i64) -> TransactionInput {
        TransactionInput {
            account_id,
            category_id: None,
            kind,
            amount,
            title: String::new(),
            note: None,
            occurred_at: at,
        }
    }

    fn add(conn: &Connection, input: &TransactionInput) -> Transaction {
        let clean = logic::clean(input).unwrap();
        insert(conn, input, &clean, 1).unwrap()
    }

    #[test]
    fn insert_get_update_delete_roundtrip() {
        let conn = open_in_memory().unwrap();
        let acc = make_account(&conn, "A");
        let food = category_id(&conn, "food");
        let mut data = input(acc, Flow::Expense, 45_000, 1000);
        data.category_id = Some(food);
        data.note = Some("  phở  ".into());
        let tx = add(&conn, &data);
        assert_eq!(tx.note.as_deref(), Some("phở"));
        assert_eq!(tx.category_id, Some(food));

        data.amount = 50_000;
        let clean = logic::clean(&data).unwrap();
        let updated = update(&conn, tx.id, &data, &clean, 2).unwrap();
        assert_eq!(updated.amount, 50_000);

        delete(&conn, tx.id).unwrap();
        assert_eq!(get(&conn, tx.id).unwrap_err().code(), "not_found");
        assert_eq!(delete(&conn, tx.id).unwrap_err().code(), "not_found");
    }

    #[test]
    fn transactions_change_account_balance() {
        let conn = open_in_memory().unwrap();
        let acc = make_account(&conn, "A");
        add(&conn, &input(acc, Flow::Income, 1_000_000, 1000));
        let spend = add(&conn, &input(acc, Flow::Expense, 250_000, 2000));
        assert_eq!(get_account(&conn, acc).unwrap().balance, 750_000);
        delete(&conn, spend.id).unwrap();
        assert_eq!(get_account(&conn, acc).unwrap().balance, 1_000_000);
    }

    #[test]
    fn adjust_balance_makes_balance_match_target() {
        let conn = open_in_memory().unwrap();
        let acc = make_account(&conn, "A");
        add(&conn, &input(acc, Flow::Income, 1_000, 1000));

        let up = adjust_balance(&conn, acc, 1_500, 2000, 1).unwrap().unwrap();
        assert_eq!(
            (up.kind, up.amount, up.is_adjustment),
            (Flow::Income, 500, true)
        );
        assert_eq!(get_account(&conn, acc).unwrap().balance, 1_500);

        let down = adjust_balance(&conn, acc, 200, 3000, 1).unwrap().unwrap();
        assert_eq!((down.kind, down.amount), (Flow::Expense, 1_300));
        assert_eq!(get_account(&conn, acc).unwrap().balance, 200);

        assert!(adjust_balance(&conn, acc, 200, 4000, 1).unwrap().is_none());
    }

    #[test]
    fn adjust_balance_rejects_archived_and_unknown() {
        let conn = open_in_memory().unwrap();
        let acc = make_account(&conn, "A");
        set_archived(&conn, acc, true, 2).unwrap();
        assert_eq!(
            adjust_balance(&conn, acc, 5, 1000, 1).unwrap_err().code(),
            "invalid_input"
        );
        assert_eq!(
            adjust_balance(&conn, 999, 5, 1000, 1).unwrap_err().code(),
            "not_found"
        );
    }

    #[test]
    fn summary_counts_range_and_skips_adjustments_and_excluded_accounts() {
        let conn = open_in_memory().unwrap();
        let acc = make_account(&conn, "A");
        add(&conn, &input(acc, Flow::Income, 1_000, 100));
        add(&conn, &input(acc, Flow::Expense, 300, 200));
        add(&conn, &input(acc, Flow::Expense, 50, 900)); // ngoài khoảng
        adjust_balance(&conn, acc, 10_000, 150, 1).unwrap(); // điều chỉnh: bỏ qua

        let hidden = make_account(&conn, "Quỹ riêng");
        conn.execute(
            "UPDATE accounts SET include_in_total = 0 WHERE id = ?1",
            params![hidden],
        )
        .unwrap();
        add(&conn, &input(hidden, Flow::Expense, 777, 120));

        let s = summary(&conn, 0, 500).unwrap();
        assert_eq!((s.income, s.expense), (1_000, 300));
        let empty = summary(&conn, 10_000, 20_000).unwrap();
        assert_eq!((empty.income, empty.expense), (0, 0));
    }

    #[test]
    fn manual_transactions_are_not_adjustments() {
        let conn = open_in_memory().unwrap();
        let acc = make_account(&conn, "A");
        assert!(!add(&conn, &input(acc, Flow::Income, 5, 1000)).is_adjustment);
    }

    #[test]
    fn rejects_unknown_or_archived_account() {
        let conn = open_in_memory().unwrap();
        let data = input(999, Flow::Expense, 10, 1000);
        let clean = logic::clean(&data).unwrap();
        assert_eq!(
            insert(&conn, &data, &clean, 1).unwrap_err().code(),
            "not_found"
        );

        let acc = make_account(&conn, "A");
        set_archived(&conn, acc, true, 2).unwrap();
        let data = input(acc, Flow::Expense, 10, 1000);
        assert_eq!(
            insert(&conn, &data, &clean, 1).unwrap_err().code(),
            "invalid_input"
        );
    }

    #[test]
    fn category_must_match_kind() {
        let conn = open_in_memory().unwrap();
        let acc = make_account(&conn, "A");
        let mut data = input(acc, Flow::Expense, 10, 1000);
        data.category_id = Some(category_id(&conn, "salary")); // danh mục thu
        let clean = logic::clean(&data).unwrap();
        assert_eq!(
            insert(&conn, &data, &clean, 1).unwrap_err().code(),
            "invalid_input"
        );
        data.category_id = Some(9999);
        assert_eq!(
            insert(&conn, &data, &clean, 1).unwrap_err().code(),
            "not_found"
        );
    }

    #[test]
    fn list_filters_orders_and_paginates() {
        let conn = open_in_memory().unwrap();
        let a = make_account(&conn, "A");
        let b = make_account(&conn, "B");
        let mut lunch = input(a, Flow::Expense, 30_000, 1000);
        lunch.note = Some("Ăn trưa 100%".into());
        add(&conn, &lunch);
        add(&conn, &input(a, Flow::Income, 500, 2000));
        add(&conn, &input(b, Flow::Expense, 70, 3000));

        let all = list(&conn, &TransactionFilter::default()).unwrap();
        assert_eq!(
            all.iter().map(|t| t.occurred_at).collect::<Vec<_>>(),
            [3000, 2000, 1000]
        );

        let only_a = list(
            &conn,
            &TransactionFilter {
                account_id: Some(a),
                ..Default::default()
            },
        )
        .unwrap();
        assert_eq!(only_a.len(), 2);

        let range = TransactionFilter {
            from: Some(1500),
            to: Some(3000),
            ..Default::default()
        };
        assert_eq!(list(&conn, &range).unwrap().len(), 1);

        let income = TransactionFilter {
            kind: Some(Flow::Income),
            ..Default::default()
        };
        assert_eq!(list(&conn, &income).unwrap().len(), 1);

        let page = TransactionFilter {
            limit: Some(1),
            offset: Some(1),
            ..Default::default()
        };
        assert_eq!(list(&conn, &page).unwrap()[0].occurred_at, 2000);
    }

    #[test]
    fn search_ignores_accents_in_title_and_note() {
        let conn = open_in_memory().unwrap();
        let a = make_account(&conn, "A");
        let mut cafe = input(a, Flow::Expense, 35_000, 1000);
        cafe.title = "Cà phê sáng".into();
        add(&conn, &cafe);
        let mut other = input(a, Flow::Expense, 10, 2000);
        other.title = "Xăng".into();
        other.note = Some("Đổ đầy bình".into());
        add(&conn, &other);

        let by = |s: &str| {
            let f = TransactionFilter {
                search: Some(s.into()),
                ..Default::default()
            };
            list(&conn, &f).unwrap().len()
        };
        assert_eq!(by("ca phe"), 1);
        assert_eq!(by("CÀ PHÊ"), 1);
        assert_eq!(by("do day"), 1); // tìm trong ghi chú, không dấu
        assert_eq!(by("xang"), 1);
        assert_eq!(by("khong co"), 0);
    }

    #[test]
    fn reindex_fills_keys_for_rows_created_without_them() {
        let conn = open_in_memory().unwrap();
        let a = make_account(&conn, "A");
        // Giả lập dòng cũ: có tiêu đề/ghi chú nhưng khoá tìm kiếm rỗng
        conn.execute(
            "INSERT INTO transactions (account_id, kind, amount, note, occurred_at, title, created_at, updated_at)
             VALUES (?1, 'expense', 5, 'Quán Bà Tư', 1000, 'Phở', 1, 1)",
            params![a],
        )
        .unwrap();
        let f = TransactionFilter {
            search: Some("pho".into()),
            ..Default::default()
        };
        assert_eq!(
            list(&conn, &f).unwrap().len(),
            0,
            "trước khi điền lại thì chưa tìm được"
        );
        reindex_search_keys(&conn).unwrap();
        assert_eq!(list(&conn, &f).unwrap().len(), 1);
        let f2 = TransactionFilter {
            search: Some("ba tu".into()),
            ..Default::default()
        };
        assert_eq!(list(&conn, &f2).unwrap().len(), 1);
        // chạy lại không đổi gì
        reindex_search_keys(&conn).unwrap();
    }

    #[test]
    fn title_roundtrips_through_insert_and_update() {
        let conn = open_in_memory().unwrap();
        let a = make_account(&conn, "A");
        let mut data = input(a, Flow::Expense, 10, 1000);
        data.title = "Phở".into();
        let tx = add(&conn, &data);
        assert_eq!(tx.title, "Phở");
        data.title = "Bún".into();
        let clean = logic::clean(&data).unwrap();
        assert_eq!(update(&conn, tx.id, &data, &clean, 2).unwrap().title, "Bún");
    }

    #[test]
    fn search_is_literal_not_wildcard() {
        let conn = open_in_memory().unwrap();
        let a = make_account(&conn, "A");
        let mut one = input(a, Flow::Expense, 10, 1000);
        one.note = Some("giảm 100% hôm nay".into());
        add(&conn, &one);
        let mut two = input(a, Flow::Expense, 10, 2000);
        two.note = Some("giảm 1000 đồng".into());
        add(&conn, &two);

        let hit = TransactionFilter {
            search: Some("100%".into()),
            ..Default::default()
        };
        let found = list(&conn, &hit).unwrap();
        assert_eq!(found.len(), 1);
        assert_eq!(found[0].occurred_at, 1000);
    }

    #[test]
    fn list_filters_by_tag_and_amount_range() {
        let conn = open_in_memory().unwrap();
        let acc = make_account(&conn, "A");
        let small = add(&conn, &input(acc, Flow::Expense, 10_000, 1));
        let big = add(&conn, &input(acc, Flow::Expense, 90_000, 2));
        conn.execute(
            "INSERT INTO tags (name, name_key, created_at, updated_at) VALUES ('T', 't', 1, 1)",
            [],
        )
        .unwrap();
        conn.execute(
            "INSERT INTO transaction_tags (transaction_id, tag_id) VALUES (?1, 1)",
            params![big.id],
        )
        .unwrap();

        let by_tag = TransactionFilter {
            tag_id: Some(1),
            ..Default::default()
        };
        assert_eq!(list(&conn, &by_tag).unwrap().len(), 1);
        let range = TransactionFilter {
            min_amount: Some(5_000),
            max_amount: Some(10_000),
            ..Default::default()
        };
        let got = list(&conn, &range).unwrap();
        assert_eq!(got.len(), 1);
        assert_eq!(got[0].id, small.id);
    }
}
