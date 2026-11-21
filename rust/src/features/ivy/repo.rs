//! Ghi dữ liệu Ivy vào DB trong một giao dịch SQL. Nhập lại cùng file không nhân đôi (nhận ra theo mã Ivy).

use std::collections::HashMap;

use rusqlite::{Connection, OptionalExtension, params};

use super::{
    logic::{clean_text, color_to_hex, instant_ms, money},
    model::{IvyBackup, IvyReport},
};
use crate::core::{
    error::AppResult,
    flow::Flow,
    text::{normalize_for_search, search_key},
};

/// Tiền tố mã gốc để phân biệt với dữ liệu nhập từ app JWP cũ.
const PREFIX: &str = "ivy:";

const MAX_ACCOUNT_NAME: usize = 60;
const MAX_CATEGORY_NAME: usize = 40;
const MAX_TAG_NAME: usize = 40;
const MAX_TITLE: usize = 80;
const MAX_NOTE: usize = 500;

/// Cắt chuỗi theo số ký tự (không phải byte).
fn truncate(text: &str, max: usize) -> String {
    text.chars().take(max).collect()
}

fn legacy(id: &str) -> String {
    format!("{PREFIX}{id}")
}

fn load_ids(conn: &Connection, sql: &str) -> AppResult<HashMap<String, i64>> {
    let mut stmt = conn.prepare(sql)?;
    let rows = stmt
        .query_map([], |r| Ok((r.get::<_, String>(0)?, r.get::<_, i64>(1)?)))?
        .collect::<Result<Vec<_>, _>>()?;
    Ok(rows.into_iter().collect())
}

fn next_order(conn: &Connection, table: &str) -> AppResult<i64> {
    // `table` chỉ nhận giá trị cố định trong file này
    Ok(conn.query_row(
        &format!("SELECT COALESCE(MAX(sort_order), 0) + 1 FROM {table}"),
        [],
        |r| r.get(0),
    )?)
}

/// Danh mục Ivy theo chiều thu/chi: tạo khi gặp lần đầu (một danh mục Ivy dùng cho cả thu và chi sẽ tách đôi).
#[allow(clippy::too_many_arguments)] // trạng thái dùng chung tách riêng để tránh mượn chồng
fn category_for(
    conn: &Connection,
    ivy_categories: &HashMap<&str, &super::model::IvyCategory>,
    categories: &mut HashMap<String, i64>,
    order: &mut i64,
    added: &mut i64,
    ivy_id: &str,
    flow: Flow,
    now_ms: i64,
) -> AppResult<Option<i64>> {
    let Some(c) = ivy_categories.get(ivy_id) else {
        return Ok(None);
    };
    let key = format!("{PREFIX}{ivy_id}:{}", flow.as_str());
    if let Some(id) = categories.get(&key) {
        return Ok(Some(*id));
    }
    let name = clean_text(Some(&c.name))
        .map_or_else(|| "Ivy".to_owned(), |n| truncate(&n, MAX_CATEGORY_NAME));
    conn.execute(
        "INSERT INTO categories (name, kind, color, sort_order, created_at, updated_at, legacy_id)
         VALUES (?1, ?2, ?3, ?4, ?5, ?5, ?6)",
        params![name, flow, color_to_hex(c.color), *order, now_ms, key],
    )?;
    *order += 1;
    let id = conn.last_insert_rowid();
    categories.insert(key, id);
    *added += 1;
    Ok(Some(id))
}

/// Nhập toàn bộ nội dung file Ivy.
pub fn import(conn: &Connection, backup: &IvyBackup, now_ms: i64) -> AppResult<IvyReport> {
    let tx = conn.unchecked_transaction()?;
    let mut report = IvyReport {
        ignored_budgets: i64::try_from(backup.budgets.len()).unwrap_or(i64::MAX),
        ignored_schedules: i64::try_from(backup.planned_payment_rules.len()).unwrap_or(i64::MAX),
        ..IvyReport::default()
    };

    // ---- Ví ----
    let mut accounts = load_ids(
        &tx,
        "SELECT legacy_id, id FROM accounts WHERE legacy_id LIKE 'ivy:%'",
    )?;
    let mut order = next_order(&tx, "accounts")?;
    for a in &backup.accounts {
        if a.is_deleted {
            report.skipped_deleted += 1;
            continue;
        }
        let key = legacy(&a.id);
        if accounts.contains_key(&key) {
            report.already_present += 1;
            continue;
        }
        let name = clean_text(Some(&a.name))
            .map_or_else(|| "Ivy".to_owned(), |n| truncate(&n, MAX_ACCOUNT_NAME));
        tx.execute(
            "INSERT INTO accounts
                (name, kind, initial_balance, color, include_in_total, sort_order, created_at, updated_at, legacy_id)
             VALUES (?1, 'other', 0, ?2, ?3, ?4, ?5, ?5, ?6)",
            params![name, color_to_hex(a.color), a.include_in_balance, order, now_ms, key],
        )?;
        accounts.insert(key, tx.last_insert_rowid());
        order += 1;
        report.accounts_added += 1;
    }

    // ---- Danh mục (tạo theo chiều thu/chi khi gặp) ----
    let mut categories = load_ids(
        &tx,
        "SELECT legacy_id, id FROM categories WHERE legacy_id LIKE 'ivy:%'",
    )?;
    let mut cat_order = next_order(&tx, "categories")?;
    let ivy_categories: HashMap<&str, &super::model::IvyCategory> = backup
        .categories
        .iter()
        .filter(|c| !c.is_deleted)
        .map(|c| (c.id.as_str(), c))
        .collect();

    // ---- Giao dịch và chuyển tiền ----
    let mut tx_ids = load_ids(
        &tx,
        "SELECT legacy_id, id FROM transactions WHERE legacy_id LIKE 'ivy:%'",
    )?;
    let existing_transfers = load_ids(
        &tx,
        "SELECT legacy_id, id FROM transfers WHERE legacy_id LIKE 'ivy:%'",
    )?;
    for t in &backup.transactions {
        if t.is_deleted {
            report.skipped_deleted += 1;
            continue;
        }
        let Some(at) = instant_ms(t.date_time.as_ref()) else {
            report.skipped_upcoming += 1;
            continue;
        };
        let key = legacy(&t.id);
        let (Some(amount), Some(from)) = (
            money(t.amount),
            accounts.get(&legacy(&t.account_id)).copied(),
        ) else {
            report.skipped_invalid += 1;
            continue;
        };
        let title = clean_text(t.title.as_deref()).map(|v| truncate(&v, MAX_TITLE));
        let note = clean_text(t.description.as_deref()).map(|v| truncate(&v, MAX_NOTE));
        match t.kind.as_str() {
            "TRANSFER" => {
                let to = t
                    .to_account_id
                    .as_deref()
                    .and_then(|id| accounts.get(&legacy(id)).copied());
                let Some(to) = to.filter(|to| *to != from) else {
                    report.skipped_invalid += 1;
                    continue;
                };
                if existing_transfers.contains_key(&key) {
                    report.already_present += 1;
                    continue;
                }
                tx.execute(
                    "INSERT INTO transfers
                        (from_account_id, to_account_id, amount, fee, title, note, occurred_at,
                         created_at, updated_at, legacy_id)
                     VALUES (?1, ?2, ?3, 0, ?4, ?5, ?6, ?7, ?7, ?8)",
                    params![
                        from,
                        to,
                        amount,
                        title.clone().unwrap_or_default(),
                        note,
                        at,
                        now_ms,
                        key
                    ],
                )?;
                report.transfers_added += 1;
            }
            kind @ ("INCOME" | "EXPENSE") => {
                if tx_ids.contains_key(&key) {
                    report.already_present += 1;
                    continue;
                }
                let flow = if kind == "INCOME" {
                    Flow::Income
                } else {
                    Flow::Expense
                };
                let category = match t.category_id.as_deref() {
                    Some(id) => category_for(
                        &tx,
                        &ivy_categories,
                        &mut categories,
                        &mut cat_order,
                        &mut report.categories_added,
                        id,
                        flow,
                        now_ms,
                    )?,
                    None => None,
                };
                let title_text = title.clone().unwrap_or_default();
                // Giao dịch của khoản vay đã được sổ nợ ghi nhận: không tính vào thống kê thu chi
                let is_loan = t.loan_id.as_deref().is_some_and(|l| !l.is_empty());
                tx.execute(
                    "INSERT INTO transactions
                        (account_id, category_id, kind, amount, note, occurred_at, is_adjustment,
                         title, title_key, search_key, created_at, updated_at, legacy_id)
                     VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?11, ?12)",
                    params![
                        from,
                        category,
                        flow,
                        amount,
                        note,
                        at,
                        is_loan,
                        title_text,
                        normalize_for_search(&title_text),
                        search_key(&title_text, note.as_deref()),
                        now_ms,
                        key
                    ],
                )?;
                tx_ids.insert(key, tx.last_insert_rowid());
                report.transactions_added += 1;
            }
            _ => report.skipped_invalid += 1,
        }
    }

    // ---- Nhãn ----
    let mut tags = load_ids(
        &tx,
        "SELECT legacy_id, id FROM tags WHERE legacy_id LIKE 'ivy:%'",
    )?;
    for g in &backup.tags {
        if g.is_deleted {
            report.skipped_deleted += 1;
            continue;
        }
        let key = legacy(&g.id);
        if tags.contains_key(&key) {
            report.already_present += 1;
            continue;
        }
        let name = truncate(
            clean_text(Some(&g.name)).as_deref().unwrap_or("Ivy"),
            MAX_TAG_NAME,
        );
        let name_key = normalize_for_search(&name);
        // Trùng tên (không phân biệt dấu) với nhãn có sẵn thì dùng chung
        let same: Option<i64> = tx
            .query_row(
                "SELECT id FROM tags WHERE name_key = ?1",
                params![name_key],
                |r| r.get(0),
            )
            .optional()?;
        let id = match same {
            Some(id) => id,
            None => {
                tx.execute(
                    "INSERT INTO tags (name, name_key, created_at, updated_at, legacy_id) VALUES (?1, ?2, ?3, ?3, ?4)",
                    params![name, name_key, now_ms, key],
                )?;
                report.tags_added += 1;
                tx.last_insert_rowid()
            }
        };
        tags.insert(key, id);
    }
    for assoc in backup.tag_associations.iter().filter(|a| !a.is_deleted) {
        let (Some(tag), Some(txn)) = (
            tags.get(&legacy(&assoc.tag_id)),
            tx_ids.get(&legacy(&assoc.associated_id)),
        ) else {
            continue; // liên kết với thứ không nhập (ngân sách, giao dịch đã xoá...)
        };
        tx.execute(
            "INSERT OR IGNORE INTO transaction_tags (transaction_id, tag_id) VALUES (?1, ?2)",
            params![txn, tag],
        )?;
    }

    // ---- Khoản vay → sổ nợ ----
    let mut debts = load_ids(
        &tx,
        "SELECT legacy_id, id FROM debts WHERE legacy_id LIKE 'ivy:%'",
    )?;
    for l in &backup.loans {
        if l.is_deleted {
            report.skipped_deleted += 1;
            continue;
        }
        let key = legacy(&l.id);
        if debts.contains_key(&key) {
            report.already_present += 1;
            continue;
        }
        let direction = match l.kind.as_str() {
            "BORROW" => "borrowed",
            "LEND" => "lent",
            _ => {
                report.skipped_invalid += 1;
                continue;
            }
        };
        let Some(amount) = money(l.amount) else {
            report.skipped_invalid += 1;
            continue;
        };
        let name = truncate(clean_text(Some(&l.name)).as_deref().unwrap_or("Ivy"), 60);
        let person_key = normalize_for_search(&name);
        let person: i64 = match tx
            .query_row(
                "SELECT id FROM people WHERE name_key = ?1",
                params![person_key],
                |r| r.get(0),
            )
            .optional()?
        {
            Some(id) => id,
            None => {
                tx.execute(
                    "INSERT INTO people (name, name_key, created_at, updated_at) VALUES (?1, ?2, ?3, ?3)",
                    params![name, person_key, now_ms],
                )?;
                tx.last_insert_rowid()
            }
        };
        let at = instant_ms(l.date_time.as_ref()).unwrap_or(now_ms);
        tx.execute(
            "INSERT INTO debts (person_id, direction, amount, title, occurred_at, note, created_at, updated_at, legacy_id)
             VALUES (?1, ?2, ?3, '', ?4, ?5, ?6, ?6, ?7)",
            params![person, direction, amount, at, clean_text(l.note.as_deref()).map(|v| truncate(&v, MAX_NOTE)), now_ms, key],
        )?;
        debts.insert(key, tx.last_insert_rowid());
        report.debts_added += 1;
    }
    for r in &backup.loan_records {
        if r.is_deleted {
            report.skipped_deleted += 1;
            continue;
        }
        let Some(debt) = debts.get(&legacy(&r.loan_id)).copied() else {
            report.skipped_invalid += 1;
            continue;
        };
        let key = legacy(&r.id);
        let exists: bool = tx.query_row(
            "SELECT EXISTS(SELECT 1 FROM debt_records WHERE legacy_id = ?1)",
            params![key],
            |row| row.get(0),
        )?;
        if exists {
            report.already_present += 1;
            continue;
        }
        let Some(amount) = money(r.amount) else {
            report.skipped_invalid += 1;
            continue;
        };
        let kind = if r.interest {
            "interest"
        } else if r.loan_record_type.as_deref() == Some("INCREASE") {
            "increase"
        } else {
            "repay"
        };
        let at = instant_ms(r.date_time.as_ref()).unwrap_or(now_ms);
        tx.execute(
            "INSERT INTO debt_records (debt_id, type, amount, occurred_at, note, created_at, updated_at, legacy_id)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?6, ?7)",
            params![debt, kind, amount, at, clean_text(r.note.as_deref()).map(|v| truncate(&v, MAX_NOTE)), now_ms, key],
        )?;
        report.debt_records_added += 1;
    }
    // Khoản nợ đã trả hết thì đánh dấu tất toán
    tx.execute(
        "UPDATE debts SET closed_at = COALESCE(
             (SELECT MAX(occurred_at) FROM debt_records WHERE debt_id = debts.id), occurred_at)
         WHERE legacy_id LIKE 'ivy:%' AND closed_at IS NULL AND amount
             + COALESCE((SELECT SUM(amount) FROM debt_records WHERE debt_id = debts.id AND type <> 'repay'), 0)
             - COALESCE((SELECT SUM(amount) FROM debt_records WHERE debt_id = debts.id AND type = 'repay'), 0) <= 0",
        [],
    )?;

    tx.commit()?;
    Ok(report)
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::{core::db::open_in_memory, features::ivy::logic::parse};

    const SAMPLE: &str = r#"{
      "accounts": [
        {"id":"a1","name":"Tiền mặt","color":-49056},
        {"id":"a2","name":"Vietcombank","includeInBalance":false},
        {"id":"a3","name":"Đã xoá","isDeleted":true}
      ],
      "categories": [
        {"id":"c1","name":"Ăn uống","color":-16711936},
        {"id":"c2","name":"Lương"}
      ],
      "tags": [{"id":"g1","name":"Du lịch"},{"id":"g2","name":"Cũ","isDeleted":true}],
      "tagAssociations": [{"tagId":"g1","associatedId":"t1"},{"tagId":"g1","associatedId":"khong-co"}],
      "transactions": [
        {"id":"t1","accountId":"a1","type":"EXPENSE","amount":50000.0,"dateTime":1700000000000,"categoryId":"c1","title":"Phở","description":"ngon"},
        {"id":"t2","accountId":"a1","type":"INCOME","amount":15000000.0,"dateTime":1700000100000,"categoryId":"c2"},
        {"id":"t3","accountId":"a1","type":"TRANSFER","amount":300000.0,"toAccountId":"a2","dateTime":1700000200000,"title":"Gửi bank"},
        {"id":"t4","accountId":"a1","type":"EXPENSE","amount":10.0},
        {"id":"t5","accountId":"a1","type":"EXPENSE","amount":10.0,"dateTime":1700000300000,"isDeleted":true},
        {"id":"t6","accountId":"khong-co","type":"EXPENSE","amount":10.0,"dateTime":1700000300000},
        {"id":"t7","accountId":"a1","type":"EXPENSE","amount":0.0,"dateTime":1700000300000},
        {"id":"t8","accountId":"a1","type":"TRANSFER","amount":5.0,"toAccountId":"a1","dateTime":1700000300000},
        {"id":"t9","accountId":"a1","type":"EXPENSE","amount":20000.0,"dateTime":1700000400000,"loanId":"l1","title":"Cho An vay"},
        {"id":"t10","accountId":"a1","type":"EXPENSE","amount":7000.0,"dateTime":1700000500000,"categoryId":"c2"}
      ],
      "loans": [{"id":"l1","name":"An","amount":20000.0,"type":"LEND","dateTime":1700000400000}],
      "loanRecords": [{"id":"r1","loanId":"l1","amount":20000.0,"dateTime":1700000900000}],
      "budgets": [{}],
      "plannedPaymentRules": [{}, {}]
    }"#;

    fn run(conn: &Connection) -> IvyReport {
        import(conn, &parse(SAMPLE).unwrap(), 1).unwrap()
    }

    fn count(conn: &Connection, sql: &str) -> i64 {
        conn.query_row(sql, [], |r| r.get(0)).unwrap()
    }

    #[test]
    fn imports_accounts_categories_transactions_transfers_tags_and_loans() {
        let conn = open_in_memory().unwrap();
        let r = run(&conn);
        assert_eq!(r.accounts_added, 2);
        assert_eq!(r.transactions_added, 4); // t1, t2, t9, t10
        assert_eq!(r.transfers_added, 1);
        assert_eq!(r.tags_added, 1);
        assert_eq!((r.debts_added, r.debt_records_added), (1, 1));
        assert_eq!(r.skipped_deleted, 3); // ví, nhãn, t5
        assert_eq!(r.skipped_upcoming, 1); // t4
        assert_eq!(r.skipped_invalid, 3); // t6, t7, t8
        assert_eq!((r.ignored_budgets, r.ignored_schedules), (1, 2));
    }

    #[test]
    fn accounts_keep_colour_and_inclusion_and_balances_follow_transactions() {
        let conn = open_in_memory().unwrap();
        run(&conn);
        let (color, include): (Option<String>, bool) = conn
            .query_row(
                "SELECT color, include_in_total FROM accounts WHERE legacy_id = 'ivy:a2'",
                [],
                |r| Ok((r.get(0)?, r.get(1)?)),
            )
            .unwrap();
        assert_eq!((color, include), (None, false));
        let color: String = conn
            .query_row(
                "SELECT color FROM accounts WHERE legacy_id = 'ivy:a1'",
                [],
                |r| r.get(0),
            )
            .unwrap();
        assert_eq!(color, "#ff4060");
        // Tiền mặt: +15.000.000 −50.000 −20.000 −7.000 −300.000 (chuyển đi) = 14.623.000
        let balance = crate::features::accounts::repo::list(&conn, true)
            .unwrap()
            .into_iter()
            .find(|a| a.name == "Tiền mặt")
            .unwrap()
            .balance;
        assert_eq!(balance, 14_623_000);
    }

    #[test]
    fn categories_are_created_per_flow_only_when_used() {
        let conn = open_in_memory().unwrap();
        run(&conn);
        // "Lương" dùng ở một khoản thu (t2) và một khoản chi (t10): tách thành hai danh mục
        assert_eq!(
            count(
                &conn,
                "SELECT COUNT(*) FROM categories WHERE name = 'Lương'"
            ),
            2
        );
        assert_eq!(
            count(
                &conn,
                "SELECT COUNT(*) FROM categories WHERE name = 'Ăn uống'"
            ),
            1
        );
    }

    #[test]
    fn loan_transactions_are_excluded_from_stats_and_debt_is_closed() {
        let conn = open_in_memory().unwrap();
        run(&conn);
        assert_eq!(
            count(
                &conn,
                "SELECT is_adjustment FROM transactions WHERE legacy_id = 'ivy:t9'"
            ),
            1
        );
        assert_eq!(
            count(
                &conn,
                "SELECT is_adjustment FROM transactions WHERE legacy_id = 'ivy:t1'"
            ),
            0
        );
        // vay 20.000, đã trả 20.000 → tất toán
        assert_eq!(count(&conn, "SELECT closed_at IS NOT NULL FROM debts"), 1);
        assert_eq!(
            count(&conn, "SELECT COUNT(*) FROM people WHERE name = 'An'"),
            1
        );
    }

    #[test]
    fn tags_attach_only_to_imported_transactions() {
        let conn = open_in_memory().unwrap();
        run(&conn);
        assert_eq!(count(&conn, "SELECT COUNT(*) FROM transaction_tags"), 1);
    }

    #[test]
    fn importing_the_same_file_again_adds_nothing() {
        let conn = open_in_memory().unwrap();
        run(&conn);
        let before = [
            count(&conn, "SELECT COUNT(*) FROM transactions"),
            count(&conn, "SELECT COUNT(*) FROM transfers"),
            count(&conn, "SELECT COUNT(*) FROM categories"),
            count(&conn, "SELECT COUNT(*) FROM debt_records"),
        ];
        let again = run(&conn);
        assert_eq!(
            (
                again.accounts_added,
                again.transactions_added,
                again.transfers_added,
                again.debts_added,
                again.debt_records_added
            ),
            (0, 0, 0, 0, 0)
        );
        assert!(again.already_present > 5);
        let after = [
            count(&conn, "SELECT COUNT(*) FROM transactions"),
            count(&conn, "SELECT COUNT(*) FROM transfers"),
            count(&conn, "SELECT COUNT(*) FROM categories"),
            count(&conn, "SELECT COUNT(*) FROM debt_records"),
        ];
        assert_eq!(before, after);
    }

    #[test]
    fn existing_tag_with_same_name_is_reused() {
        let conn = open_in_memory().unwrap();
        conn.execute("INSERT INTO tags (name, name_key, created_at, updated_at) VALUES ('du lich', 'du lich', 1, 1)", []).unwrap();
        let r = run(&conn);
        assert_eq!(r.tags_added, 0);
        assert_eq!(count(&conn, "SELECT COUNT(*) FROM tags"), 1);
        assert_eq!(count(&conn, "SELECT COUNT(*) FROM transaction_tags"), 1);
    }

    #[test]
    fn long_text_is_truncated_not_rejected() {
        let conn = open_in_memory().unwrap();
        let long = "x".repeat(300);
        let json = format!(
            r#"{{"accounts":[{{"id":"a","name":"{long}"}}],"transactions":[{{"id":"t","accountId":"a","type":"EXPENSE","amount":5.0,"dateTime":1700000000000,"title":"{long}","description":"{long}"}}]}}"#
        );
        let r = import(&conn, &parse(&json).unwrap(), 1).unwrap();
        assert_eq!((r.accounts_added, r.transactions_added), (1, 1));
        let title: String = conn
            .query_row("SELECT title FROM transactions", [], |r| r.get(0))
            .unwrap();
        assert_eq!(title.chars().count(), MAX_TITLE);
    }
}
