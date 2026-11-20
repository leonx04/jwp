//! Ghi kế hoạch nhập vào DB. Toàn bộ trong MỘT transaction: lỗi giữa chừng thì không đổi gì.

use std::collections::HashMap;

use rusqlite::{Connection, params};

use super::{logic::ImportPlan, model::ImportReport};
use crate::core::{
    error::{AppError, AppResult},
    text::{normalize_for_search, search_key},
};

/// Bảng tra mã gốc (của app cũ) → id mới.
type IdMap = HashMap<String, i64>;

fn load_ids(conn: &Connection, sql: &str) -> AppResult<IdMap> {
    let mut stmt = conn.prepare(sql)?;
    let rows = stmt.query_map([], |row| {
        Ok((row.get::<_, String>(0)?, row.get::<_, i64>(1)?))
    })?;
    Ok(rows.collect::<Result<IdMap, _>>()?)
}

fn next_order(conn: &Connection, sql: &str) -> AppResult<i64> {
    Ok(conn.query_row(sql, [], |r| r.get(0))?)
}

fn missing(what: &str, legacy_id: &str) -> AppError {
    AppError::Internal(format!("import: {what} {legacy_id} not mapped"))
}

/// Ghi kế hoạch. Bản ghi đã nhập trước đó (cùng `legacy_id`) được nhận ra và bỏ qua.
pub fn apply(conn: &Connection, plan: &ImportPlan, now_ms: i64) -> AppResult<ImportReport> {
    let tx = conn.unchecked_transaction()?;
    let mut report = plan.base_report.clone();

    // ---- Ví ----
    let mut accounts = load_ids(
        &tx,
        "SELECT legacy_id, id FROM accounts WHERE legacy_id IS NOT NULL",
    )?;
    let mut order = next_order(&tx, "SELECT COALESCE(MAX(sort_order), 0) + 1 FROM accounts")?;
    for a in &plan.accounts {
        if accounts.contains_key(&a.legacy_id) {
            report.accounts_existing += 1;
            continue;
        }
        tx.execute(
            "INSERT INTO accounts
                (name, kind, initial_balance, color, include_in_total, archived, sort_order,
                 created_at, updated_at, legacy_id)
             VALUES (?1, ?2, 0, ?3, ?4, ?5, ?6, ?7, ?7, ?8)",
            params![
                a.name,
                a.kind,
                a.color,
                a.include_in_total,
                a.archived,
                order,
                now_ms,
                a.legacy_id
            ],
        )?;
        accounts.insert(a.legacy_id.clone(), tx.last_insert_rowid());
        order += 1;
        report.accounts_added += 1;
    }

    // ---- Danh mục ----
    let mut categories = load_ids(
        &tx,
        "SELECT legacy_id, id FROM categories WHERE legacy_id IS NOT NULL",
    )?;
    let mut order = next_order(
        &tx,
        "SELECT COALESCE(MAX(sort_order), 0) + 1 FROM categories",
    )?;
    for c in &plan.categories {
        if categories.contains_key(&c.legacy_id) {
            report.categories_existing += 1;
            continue;
        }
        tx.execute(
            "INSERT INTO categories (name, kind, color, sort_order, created_at, updated_at, legacy_id)
             VALUES (?1, ?2, ?3, ?4, ?5, ?5, ?6)",
            params![c.name, c.kind, c.color, order, now_ms, c.legacy_id],
        )?;
        categories.insert(c.legacy_id.clone(), tx.last_insert_rowid());
        order += 1;
        report.categories_added += 1;
    }

    // ---- Giao dịch thu/chi ----
    let existing = load_ids(
        &tx,
        "SELECT legacy_id, id FROM transactions WHERE legacy_id IS NOT NULL",
    )?;
    {
        let mut insert = tx.prepare_cached(
            "INSERT INTO transactions
                (account_id, category_id, kind, amount, note, occurred_at, is_adjustment,
                 title, title_key, search_key, created_at, updated_at, legacy_id)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?11, ?12)",
        )?;
        for t in &plan.transactions {
            if existing.contains_key(&t.legacy_id) {
                report.transactions_existing += 1;
                continue;
            }
            let account = *accounts
                .get(&t.account_legacy_id)
                .ok_or_else(|| missing("account", &t.account_legacy_id))?;
            let category = match &t.category_legacy_id {
                Some(id) => Some(*categories.get(id).ok_or_else(|| missing("category", id))?),
                None => None,
            };
            insert.execute(params![
                account,
                category,
                t.kind,
                t.amount,
                t.note,
                t.occurred_at,
                t.is_adjustment,
                t.title,
                normalize_for_search(&t.title),
                search_key(&t.title, t.note.as_deref()),
                now_ms,
                t.legacy_id
            ])?;
            report.transactions_added += 1;
        }
    }

    // ---- Chuyển tiền ----
    let existing = load_ids(
        &tx,
        "SELECT legacy_id, id FROM transfers WHERE legacy_id IS NOT NULL",
    )?;
    {
        let mut insert = tx.prepare_cached(
            "INSERT INTO transfers
                (from_account_id, to_account_id, amount, fee, note, occurred_at, title,
                 created_at, updated_at, legacy_id)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?8, ?9)",
        )?;
        for t in &plan.transfers {
            if existing.contains_key(&t.legacy_id) {
                report.transfers_existing += 1;
                continue;
            }
            let from = *accounts
                .get(&t.from_legacy_id)
                .ok_or_else(|| missing("account", &t.from_legacy_id))?;
            let to = *accounts
                .get(&t.to_legacy_id)
                .ok_or_else(|| missing("account", &t.to_legacy_id))?;
            insert.execute(params![
                from,
                to,
                t.amount,
                t.fee,
                t.note,
                t.occurred_at,
                t.title,
                now_ms,
                t.legacy_id
            ])?;
            report.transfers_added += 1;
        }
    }

    // Đã có danh mục từ app cũ thì ẩn các danh mục mặc định chưa dùng (không xoá, bỏ ẩn được).
    if report.categories_added > 0 {
        let hidden = tx.execute(
            "UPDATE categories SET archived = 1, updated_at = ?1
             WHERE key IS NOT NULL AND archived = 0
               AND id NOT IN (SELECT category_id FROM transactions WHERE category_id IS NOT NULL)",
            params![now_ms],
        )?;
        report.default_categories_hidden = i64::try_from(hidden).unwrap_or(i64::MAX);
    }

    tx.commit()?;
    Ok(report)
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use serde_json::json;

    use super::*;
    use crate::{
        core::db::open_in_memory,
        features::{
            accounts::repo as accounts_repo,
            backup::logic::{parse, plan},
            categories::repo as categories_repo,
            transactions::{model::TransactionFilter, repo as transactions_repo},
            transfers::{model::TransferFilter, repo as transfers_repo},
        },
    };

    fn sample() -> String {
        json!({
            "app": "JWP", "schemaVersion": 1,
            "data": {
                "accounts": [
                    { "id": "a", "name": "Tiền mặt" },
                    { "id": "b", "name": "MB Bank", "includeInBalance": true },
                    { "id": "c", "name": "Quỹ cũ", "archived": true },
                ],
                "categories": [
                    { "id": "food", "name": "Ăn uống" },
                    { "id": "pay", "name": "Lương" },
                ],
                "transactions": [
                    { "id": "t1", "type": "income", "amount": 1_000_000, "accountId": "b", "categoryId": "pay", "title": "Lương T10", "date": 1_700_000_000_000_i64 },
                    { "id": "t2", "type": "expense", "amount": 45_000, "accountId": "a", "categoryId": "food", "title": "Phở", "date": 1_700_000_100_000_i64 },
                    { "id": "t3", "type": "expense", "amount": 0, "accountId": "a", "date": 1_700_000_200_000_i64 },
                    { "id": "x", "type": "transfer", "amount": 300_000, "accountId": "b", "toAccountId": "a", "date": 1_700_000_300_000_i64 },
                    { "id": "f", "type": "expense", "amount": 1_100, "accountId": "b", "parentId": "x", "date": 1_700_000_300_000_i64 },
                ],
                "tags": [{}], "schedules": [{}, {}]
            }
        })
        .to_string()
    }

    fn run(conn: &Connection, json: &str) -> ImportReport {
        apply(conn, &plan(parse(json).unwrap()), 42).unwrap()
    }

    fn balance(conn: &Connection, name: &str) -> i64 {
        accounts_repo::list(conn, true)
            .unwrap()
            .into_iter()
            .find(|a| a.name == name)
            .unwrap()
            .balance
    }

    #[test]
    fn import_creates_everything_and_balances_follow() {
        let conn = open_in_memory().unwrap();
        let report = run(&conn, &sample());

        assert_eq!((report.accounts_added, report.categories_added), (3, 2));
        assert_eq!((report.transactions_added, report.transfers_added), (2, 1));
        assert_eq!((report.fees_merged, report.skipped_invalid), (1, 1));
        assert_eq!((report.ignored_tags, report.ignored_schedules), (1, 2));

        // MB: +1.000.000 lương, chuyển đi 300.000 + phí 1.100 → 698.900
        assert_eq!(balance(&conn, "MB Bank"), 698_900);
        // Tiền mặt: −45.000 phở, +300.000 nhận chuyển → 255.000
        assert_eq!(balance(&conn, "Tiền mặt"), 255_000);
    }

    #[test]
    fn notes_and_categories_come_through() {
        let conn = open_in_memory().unwrap();
        run(&conn, &sample());
        let all = transactions_repo::list(&conn, &TransactionFilter::default()).unwrap();
        assert!(all.iter().any(|t| t.title == "Phở"));
        let pho = all.iter().find(|t| t.title == "Phở").unwrap();
        let category = categories_repo::get(&conn, pho.category_id.unwrap()).unwrap();
        assert_eq!(category.name.as_deref(), Some("Ăn uống"));
        let transfers = transfers_repo::list(&conn, &TransferFilter::default()).unwrap();
        assert_eq!((transfers[0].amount, transfers[0].fee), (300_000, 1_100));
    }

    #[test]
    fn importing_twice_adds_nothing() {
        let conn = open_in_memory().unwrap();
        run(&conn, &sample());
        let second = run(&conn, &sample());
        assert_eq!(
            (
                second.accounts_added,
                second.categories_added,
                second.transactions_added,
                second.transfers_added
            ),
            (0, 0, 0, 0)
        );
        assert_eq!(
            (
                second.accounts_existing,
                second.categories_existing,
                second.transactions_existing,
                second.transfers_existing
            ),
            (3, 2, 2, 1)
        );
        assert_eq!(balance(&conn, "MB Bank"), 698_900);
    }

    #[test]
    fn newer_file_adds_only_new_rows() {
        let conn = open_in_memory().unwrap();
        run(&conn, &sample());
        let mut newer: serde_json::Value = serde_json::from_str(&sample()).unwrap();
        newer["data"]["transactions"].as_array_mut().unwrap().push(
            json!({ "id": "t9", "type": "expense", "amount": 20_000, "accountId": "a", "date": 1_700_000_400_000_i64 }),
        );
        let report = run(&conn, &newer.to_string());
        assert_eq!(
            (report.transactions_added, report.transactions_existing),
            (1, 2)
        );
        assert_eq!(balance(&conn, "Tiền mặt"), 235_000);
    }

    #[test]
    fn unused_default_categories_are_hidden_but_used_ones_stay() {
        let conn = open_in_memory().unwrap();
        let report = run(&conn, &sample());
        assert_eq!(report.default_categories_hidden, 13);
        let visible = categories_repo::list(&conn, false).unwrap();
        assert!(
            visible.iter().all(|c| c.key.is_none()),
            "chỉ còn danh mục nhập từ app cũ"
        );
        // Hiện lại được: danh mục mặc định chỉ bị ẩn chứ không xoá
        assert_eq!(categories_repo::list(&conn, true).unwrap().len(), 15);
    }

    #[test]
    fn app_created_data_is_not_touched() {
        let conn = open_in_memory().unwrap();
        let own = accounts_repo::insert(
            &conn,
            crate::features::accounts::model::AccountKind::Cash,
            &crate::features::accounts::logic::CleanAccount {
                name: "Của tôi".into(),
                initial_balance: 500,
                ..Default::default()
            },
            true,
            1,
        )
        .unwrap();
        run(&conn, &sample());
        assert_eq!(accounts_repo::get(&conn, own.id).unwrap().balance, 500);
        assert_eq!(accounts_repo::list(&conn, true).unwrap().len(), 4);
    }

    #[test]
    fn failure_rolls_everything_back() {
        let conn = open_in_memory().unwrap();
        // Kế hoạch tham chiếu một ví không có trong kế hoạch → lỗi giữa chừng
        let mut broken = plan(parse(&sample()).unwrap());
        broken.transactions[0].account_legacy_id = "không-có".into();
        assert!(apply(&conn, &broken, 1).is_err());
        assert!(accounts_repo::list(&conn, true).unwrap().is_empty());
    }
}
