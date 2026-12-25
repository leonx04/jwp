//! Ghi kế hoạch nhập vào DB. Toàn bộ trong MỘT transaction: lỗi giữa chừng thì không đổi gì.

use std::collections::HashMap;

use rusqlite::{Connection, params};

use super::{logic::ImportPlan, model::ImportReport};
use crate::core::{
    error::{AppError, AppResult},
    text::{normalize_for_search, search_key},
};
use crate::features::debts::repo as debts_repo;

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
    let mut run = Importer {
        tx: &tx,
        plan,
        now_ms,
        report: plan.base_report.clone(),
        accounts: IdMap::new(),
        categories: IdMap::new(),
        tx_ids: IdMap::new(),
    };
    run.accounts()?;
    run.categories()?;
    run.transactions()?;
    run.transfers()?;
    run.tags()?;
    run.budgets()?;
    run.goals()?;
    run.schedules()?;
    run.debts()?;
    run.hide_default_categories()?;
    let report = run.report;
    tx.commit()?;
    Ok(report)
}

/// Một lần ghi: giữ transaction, kế hoạch, báo cáo và các bảng tra mã đã có.
struct Importer<'a> {
    tx: &'a Connection,
    plan: &'a ImportPlan,
    now_ms: i64,
    report: ImportReport,
    accounts: IdMap,
    categories: IdMap,
    /// Mã gốc → id của giao dịch thu/chi (gồm cả phần vừa ghi).
    tx_ids: IdMap,
}

impl Importer<'_> {
    /// Ví: nhập lại thì chỉ bổ sung biểu tượng còn thiếu, không đè biểu tượng người dùng chọn.
    fn accounts(&mut self) -> AppResult<()> {
        let (plan, tx, now_ms) = (self.plan, self.tx, self.now_ms);
        self.accounts = load_ids(
            tx,
            "SELECT legacy_id, id FROM accounts WHERE legacy_id IS NOT NULL",
        )?;
        let mut order = next_order(tx, "SELECT COALESCE(MAX(sort_order), 0) + 1 FROM accounts")?;
        for a in &plan.accounts {
            if self.accounts.contains_key(&a.legacy_id) {
                self.report.accounts_existing += 1;
                // Nhập lại bản sao lưu mới: bổ sung logo cho ví chưa có biểu tượng, không đè biểu tượng người dùng đã chọn
                if let Some(icon) = &a.icon {
                    tx.execute(
                        "UPDATE accounts SET icon = ?1 WHERE legacy_id = ?2 AND icon IS NULL",
                        params![icon, a.legacy_id],
                    )?;
                }
                continue;
            }
            tx.execute(
                "INSERT INTO accounts
                    (name, kind, initial_balance, color, include_in_total, archived, sort_order,
                     created_at, updated_at, legacy_id, icon)
                 VALUES (?1, ?2, 0, ?3, ?4, ?5, ?6, ?7, ?7, ?8, ?9)",
                params![
                    a.name,
                    a.kind,
                    a.color,
                    a.include_in_total,
                    a.archived,
                    order,
                    now_ms,
                    a.legacy_id,
                    a.icon
                ],
            )?;
            self.accounts
                .insert(a.legacy_id.clone(), tx.last_insert_rowid());
            order += 1;
            self.report.accounts_added += 1;
        }
        Ok(())
    }

    /// Danh mục.
    fn categories(&mut self) -> AppResult<()> {
        let (plan, tx, now_ms) = (self.plan, self.tx, self.now_ms);
        self.categories = load_ids(
            tx,
            "SELECT legacy_id, id FROM categories WHERE legacy_id IS NOT NULL",
        )?;
        let mut order = next_order(
            tx,
            "SELECT COALESCE(MAX(sort_order), 0) + 1 FROM categories",
        )?;
        for c in &plan.categories {
            if self.categories.contains_key(&c.legacy_id) {
                self.report.categories_existing += 1;
                continue;
            }
            tx.execute(
                "INSERT INTO categories (name, kind, color, sort_order, created_at, updated_at, legacy_id)
                 VALUES (?1, ?2, ?3, ?4, ?5, ?5, ?6)",
                params![c.name, c.kind, c.color, order, now_ms, c.legacy_id],
            )?;
            self.categories
                .insert(c.legacy_id.clone(), tx.last_insert_rowid());
            order += 1;
            self.report.categories_added += 1;
        }
        Ok(())
    }

    /// Giao dịch thu/chi. Xong thì nạp lại bảng mã giao dịch cho các bước sau cần tới.
    fn transactions(&mut self) -> AppResult<()> {
        let (plan, tx, now_ms) = (self.plan, self.tx, self.now_ms);
        let existing = load_ids(
            tx,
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
                    self.report.transactions_existing += 1;
                    continue;
                }
                let account = *self
                    .accounts
                    .get(&t.account_legacy_id)
                    .ok_or_else(|| missing("account", &t.account_legacy_id))?;
                let category = match &t.category_legacy_id {
                    Some(id) => Some(
                        *self
                            .categories
                            .get(id)
                            .ok_or_else(|| missing("category", id))?,
                    ),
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
                self.report.transactions_added += 1;
            }
        }
        self.tx_ids = load_ids(
            tx,
            "SELECT legacy_id, id FROM transactions WHERE legacy_id IS NOT NULL",
        )?;
        Ok(())
    }

    /// Chuyển tiền.
    fn transfers(&mut self) -> AppResult<()> {
        let (plan, tx, now_ms) = (self.plan, self.tx, self.now_ms);
        let existing = load_ids(
            tx,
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
                    self.report.transfers_existing += 1;
                    continue;
                }
                let from = *self
                    .accounts
                    .get(&t.from_legacy_id)
                    .ok_or_else(|| missing("account", &t.from_legacy_id))?;
                let to = *self
                    .accounts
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
                self.report.transfers_added += 1;
            }
        }
        Ok(())
    }

    /// Nhãn và gắn nhãn vào giao dịch.
    fn tags(&mut self) -> AppResult<()> {
        let (plan, tx, now_ms) = (self.plan, self.tx, self.now_ms);
        let mut tags = load_ids(
            tx,
            "SELECT legacy_id, id FROM tags WHERE legacy_id IS NOT NULL",
        )?;
        for t in &plan.tags {
            if tags.contains_key(&t.legacy_id) {
                continue;
            }
            let key = normalize_for_search(&t.name);
            // Đã có nhãn cùng tên (người dùng tự tạo): dùng lại, không tạo trùng.
            let same_name: Option<i64> = tx
                .query_row(
                    "SELECT id FROM tags WHERE name_key = ?1",
                    params![key],
                    |r| r.get(0),
                )
                .ok();
            if let Some(id) = same_name {
                tags.insert(t.legacy_id.clone(), id);
                continue;
            }
            tx.execute(
                "INSERT INTO tags (name, name_key, color, created_at, updated_at, legacy_id)
                 VALUES (?1, ?2, ?3, ?4, ?4, ?5)",
                params![t.name, key, t.color, now_ms, t.legacy_id],
            )?;
            tags.insert(t.legacy_id.clone(), tx.last_insert_rowid());
            self.report.tags_added += 1;
        }
        for (tx_legacy, tag_legacy) in &plan.transaction_tags {
            if let (Some(t), Some(g)) = (self.tx_ids.get(tx_legacy), tags.get(tag_legacy)) {
                tx.execute(
                    "INSERT OR IGNORE INTO transaction_tags (transaction_id, tag_id) VALUES (?1, ?2)",
                    params![t, g],
                )?;
            }
        }
        Ok(())
    }

    /// Ngân sách.
    fn budgets(&mut self) -> AppResult<()> {
        let (plan, tx, now_ms) = (self.plan, self.tx, self.now_ms);
        let mut budgets = load_ids(
            tx,
            "SELECT legacy_id, id FROM budgets WHERE legacy_id IS NOT NULL",
        )?;
        for b in &plan.budgets {
            if budgets.contains_key(&b.legacy_id) {
                continue;
            }
            tx.execute(
                "INSERT INTO budgets (name, amount, start_day, weekend_rule, created_at, updated_at, legacy_id)
                 VALUES (?1, ?2, ?3, ?4, ?5, ?5, ?6)",
                params![b.name, b.amount, b.start_day, b.weekend_rule, now_ms, b.legacy_id],
            )?;
            let id = tx.last_insert_rowid();
            budgets.insert(b.legacy_id.clone(), id);
            for c in b
                .category_legacy_ids
                .iter()
                .filter_map(|c| self.categories.get(c))
            {
                tx.execute(
                    "INSERT OR IGNORE INTO budget_categories (budget_id, category_id) VALUES (?1, ?2)",
                    params![id, c],
                )?;
            }
            for a in b
                .account_legacy_ids
                .iter()
                .filter_map(|a| self.accounts.get(a))
            {
                tx.execute(
                    "INSERT OR IGNORE INTO budget_accounts (budget_id, account_id) VALUES (?1, ?2)",
                    params![id, a],
                )?;
            }
            self.report.budgets_added += 1;
        }
        Ok(())
    }

    /// Mục tiêu.
    fn goals(&mut self) -> AppResult<()> {
        let (plan, tx, now_ms) = (self.plan, self.tx, self.now_ms);
        let goals = load_ids(
            tx,
            "SELECT legacy_id, id FROM goals WHERE legacy_id IS NOT NULL",
        )?;
        for g in &plan.goals {
            if goals.contains_key(&g.legacy_id) {
                continue;
            }
            let account = g
                .account_legacy_id
                .as_ref()
                .and_then(|a| self.accounts.get(a));
            tx.execute(
                "INSERT INTO goals
                    (name, target_amount, account_id, saved_amount, deadline, icon, color, note,
                     sort_order, created_at, updated_at, legacy_id)
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8,
                         (SELECT COALESCE(MAX(sort_order), 0) + 1 FROM goals), ?9, ?9, ?10)",
                params![
                    g.name,
                    g.target_amount,
                    account,
                    g.saved_amount,
                    g.deadline,
                    g.icon,
                    g.color,
                    g.note,
                    now_ms,
                    g.legacy_id
                ],
            )?;
            self.report.goals_added += 1;
        }
        Ok(())
    }

    /// Lịch định kỳ và các kỳ đã xử lý.
    fn schedules(&mut self) -> AppResult<()> {
        let (plan, tx, now_ms) = (self.plan, self.tx, self.now_ms);
        let mut schedules = load_ids(
            tx,
            "SELECT legacy_id, id FROM schedules WHERE legacy_id IS NOT NULL",
        )?;
        for s in &plan.schedules {
            if schedules.contains_key(&s.legacy_id) {
                continue;
            }
            let account = *self
                .accounts
                .get(&s.account_legacy_id)
                .ok_or_else(|| missing("account", &s.account_legacy_id))?;
            let category = match &s.category_legacy_id {
                Some(id) => Some(
                    *self
                        .categories
                        .get(id)
                        .ok_or_else(|| missing("category", id))?,
                ),
                None => None,
            };
            tx.execute(
                "INSERT INTO schedules
                    (kind, amount, is_estimate, account_id, category_id, title, title_key, note,
                     start_date, frequency, interval_n, weekdays, month_day, weekend_rule, end_type,
                     end_date, end_count, auto_post, remind_days_before, remind_time, active,
                     created_at, updated_at, legacy_id)
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13, ?14, ?15, ?16, ?17,
                         ?18, ?19, ?20, ?21, ?22, ?22, ?23)",
                params![
                    s.kind,
                    s.amount,
                    s.is_estimate,
                    account,
                    category,
                    s.title,
                    normalize_for_search(&s.title),
                    s.note,
                    s.start_date,
                    s.frequency,
                    s.interval,
                    s.weekdays,
                    s.month_day,
                    s.weekend_rule,
                    s.end_type,
                    s.end_date,
                    s.end_count,
                    s.auto_post,
                    s.remind_days_before,
                    s.remind_time,
                    s.active,
                    now_ms,
                    s.legacy_id
                ],
            )?;
            schedules.insert(s.legacy_id.clone(), tx.last_insert_rowid());
            self.report.schedules_added += 1;
        }
        for o in &plan.occurrences {
            let Some(schedule) = schedules.get(&o.schedule_legacy_id) else {
                continue;
            };
            let transaction = o
                .transaction_legacy_id
                .as_ref()
                .and_then(|t| self.tx_ids.get(t));
            tx.execute(
                "INSERT OR IGNORE INTO schedule_occurrences
                    (schedule_id, due_date, status, new_date, amount, transaction_id, updated_at)
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7)",
                params![
                    schedule,
                    o.due_date,
                    o.status,
                    o.new_date,
                    o.amount,
                    transaction,
                    now_ms
                ],
            )?;
        }
        Ok(())
    }

    /// Sổ nợ: người, khoản nợ, lần ghi nợ; rồi tính lại trạng thái tất toán.
    fn debts(&mut self) -> AppResult<()> {
        let (plan, tx, now_ms) = (self.plan, self.tx, self.now_ms);
        let mut people = load_ids(
            tx,
            "SELECT legacy_id, id FROM people WHERE legacy_id IS NOT NULL",
        )?;
        for p in &plan.people {
            if people.contains_key(&p.legacy_id) {
                continue;
            }
            let key = normalize_for_search(&p.name);
            let same_name: Option<i64> = tx
                .query_row(
                    "SELECT id FROM people WHERE name_key = ?1",
                    params![key],
                    |r| r.get(0),
                )
                .ok();
            if let Some(id) = same_name {
                people.insert(p.legacy_id.clone(), id);
                continue;
            }
            tx.execute(
                "INSERT INTO people (name, name_key, phone, note, created_at, updated_at, legacy_id)
                 VALUES (?1, ?2, ?3, ?4, ?5, ?5, ?6)",
                params![p.name, key, p.phone, p.note, now_ms, p.legacy_id],
            )?;
            people.insert(p.legacy_id.clone(), tx.last_insert_rowid());
            self.report.people_added += 1;
        }
        let mut debts = load_ids(
            tx,
            "SELECT legacy_id, id FROM debts WHERE legacy_id IS NOT NULL",
        )?;
        for d in &plan.debts {
            if debts.contains_key(&d.legacy_id) {
                continue;
            }
            let person = *people
                .get(&d.person_legacy_id)
                .ok_or_else(|| missing("person", &d.person_legacy_id))?;
            let account = d
                .account_legacy_id
                .as_ref()
                .and_then(|a| self.accounts.get(a));
            let transaction = d
                .transaction_legacy_id
                .as_ref()
                .and_then(|t| self.tx_ids.get(t));
            tx.execute(
                "INSERT INTO debts
                    (person_id, direction, amount, title, occurred_at, due_date, note, account_id,
                     transaction_id, closed_at, created_at, updated_at, legacy_id)
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?11, ?12)",
                params![
                    person,
                    d.direction,
                    d.amount,
                    d.title,
                    d.occurred_at,
                    d.due_date,
                    d.note,
                    account,
                    transaction,
                    d.closed_at,
                    now_ms,
                    d.legacy_id
                ],
            )?;
            debts.insert(d.legacy_id.clone(), tx.last_insert_rowid());
            self.report.debts_added += 1;
        }
        let existing_records = load_ids(
            tx,
            "SELECT legacy_id, id FROM debt_records WHERE legacy_id IS NOT NULL",
        )?;
        for r in &plan.debt_records {
            if existing_records.contains_key(&r.legacy_id) {
                continue;
            }
            let debt = *debts
                .get(&r.debt_legacy_id)
                .ok_or_else(|| missing("debt", &r.debt_legacy_id))?;
            let account = r
                .account_legacy_id
                .as_ref()
                .and_then(|a| self.accounts.get(a));
            let transaction = r
                .transaction_legacy_id
                .as_ref()
                .and_then(|t| self.tx_ids.get(t));
            tx.execute(
                "INSERT INTO debt_records
                    (debt_id, type, amount, occurred_at, note, account_id, transaction_id,
                     created_at, updated_at, legacy_id)
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?8, ?9)",
                params![
                    debt,
                    r.kind,
                    r.amount,
                    r.occurred_at,
                    r.note,
                    account,
                    transaction,
                    now_ms,
                    r.legacy_id
                ],
            )?;
        }

        // App cũ không lưu "đã tất toán": tính lại theo số còn nợ (về 0 thì đóng, vào ngày ghi cuối).
        for d in &plan.debts {
            if let Some(id) = debts.get(&d.legacy_id) {
                let last = plan
                    .debt_records
                    .iter()
                    .filter(|r| r.debt_legacy_id == d.legacy_id)
                    .map(|r| r.occurred_at)
                    .fold(d.occurred_at, i64::max);
                debts_repo::refresh_closed(tx, *id, last, now_ms)?;
            }
        }
        Ok(())
    }

    /// Đã có danh mục từ app cũ thì ẩn các danh mục mặc định chưa dùng (không xoá, bỏ ẩn được).
    fn hide_default_categories(&mut self) -> AppResult<()> {
        let (tx, now_ms) = (self.tx, self.now_ms);
        if self.report.categories_added > 0 {
            let hidden = tx.execute(
                "UPDATE categories SET archived = 1, updated_at = ?1
                 WHERE key IS NOT NULL AND archived = 0
                   AND id NOT IN (SELECT category_id FROM transactions WHERE category_id IS NOT NULL)",
                params![now_ms],
            )?;
            self.report.default_categories_hidden = i64::try_from(hidden).unwrap_or(i64::MAX);
        }
        Ok(())
    }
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
                "tags": [{ "id": "g1", "name": "Du lịch" }, { "id": "g2", "name": "du lich" }],
                "transactionTags": [
                    { "transactionId": "t2", "tagId": "g1" },
                    { "transactionId": "t1", "tagId": "g1" },
                    { "transactionId": "không-có", "tagId": "g1" },
                ],
                "budgets": [{ "id": "b1", "name": "Ăn uống", "amount": 2_000_000, "categoryIds": "food,xx", "startDay": 17, "weekendRule": "after" }],
                "schedules": [
                    { "id": "s1", "type": "expense", "amount": 3_000_000, "accountId": "b", "categoryId": "food",
                      "title": "Tiền nhà", "startDate": "2026-08-19", "frequency": "monthly", "weekendRule": "none", "endType": "never" },
                    { "id": "s2", "type": "expense", "amount": 1, "accountId": "không-có", "startDate": "2026-08-19", "frequency": "monthly" },
                ],
                "scheduleOccurrences": [
                    { "scheduleId": "s1", "dueDate": "2026-08-19", "status": "paid", "amount": 2_500_000, "transactionId": "t2" },
                ],
                "goals": [{ "id": "g1", "name": "Quỹ xe", "targetAmount": 30_000_000, "accountId": "a", "savedAmount": 0 }],
                "people": [{ "id": "p1", "name": "Phương" }],
                "debts": [{ "id": "d1", "personId": "p1", "direction": "borrowed", "amount": 1_000_000, "date": 1_700_000_000_000_i64, "accountId": "a" }],
                "debtRecords": [
                    { "id": "r1", "debtId": "d1", "type": "repay", "amount": 20_000, "date": 1_700_000_500_000_i64 },
                    { "id": "r2", "debtId": "d1", "type": "lạ", "amount": 1, "date": 1_700_000_500_000_i64 },
                ]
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
        // bỏ qua: giao dịch 0đ, lịch trỏ ví không có, lần ghi nợ loại lạ
        assert_eq!((report.fees_merged, report.skipped_invalid), (1, 3));
        // Nhãn trùng tên (không dấu) gộp làm một; lịch trỏ ví không có bị bỏ qua
        assert_eq!(
            (
                report.tags_added,
                report.budgets_added,
                report.schedules_added
            ),
            (1, 1, 1)
        );
        assert_eq!((report.people_added, report.debts_added), (1, 1));
        assert_eq!(report.goals_added, 1);
        // nhập lại không nhân đôi mục tiêu
        assert_eq!(run(&conn, &sample()).goals_added, 0);
        // nợ 1.000.000, mới trả 20.000 → vẫn còn nợ
        let open = debts_repo::list(
            &conn,
            crate::features::debts::model::DebtStatusFilter::Open,
            crate::core::calendar::Date::parse_iso("2026-11-21").unwrap(),
        )
        .unwrap();
        assert_eq!(open.len(), 1);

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
