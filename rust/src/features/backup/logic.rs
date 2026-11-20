//! Đọc file sao lưu của app JWP cũ và lập kế hoạch ánh xạ sang cấu trúc mới.
//! Thuần: không đụng DB, nên test được bằng JSON dựng tay.

use std::collections::{HashMap, HashSet};

use super::model::{
    BACKUP_APP, BackupData, ImportReport, JwpBackup, MAX_SCHEMA_VERSION, OldAccount, OldCategory,
    OldTransaction,
};
use crate::{
    core::{
        error::{AppError, AppResult},
        flow::Flow,
        validate::check_color,
    },
    features::accounts::model::AccountKind,
};

const MAX_ACCOUNT_NAME: usize = 60;
const MAX_CATEGORY_NAME: usize = 40;
const MAX_NOTE: usize = 500;
const MAX_TITLE: usize = 120;
/// Tên thay thế khi dữ liệu cũ có tên rỗng.
const FALLBACK_NAME: &str = "?";

const CASH_HINTS: &[&str] = &["tiền mặt", "tien mat", "cash"];
const EWALLET_HINTS: &[&str] = &[
    "momo",
    "zalopay",
    "zalo pay",
    "vnpay",
    "shopee",
    "airpay",
    "viettel money",
];

/// Một ví sẽ được tạo.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct PlannedAccount {
    pub legacy_id: String,
    pub name: String,
    pub kind: AccountKind,
    pub color: Option<String>,
    pub include_in_total: bool,
    pub archived: bool,
}

/// Một danh mục tự tạo sẽ được tạo. Danh mục cũ dùng cho cả thu lẫn chi được tách thành hai.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct PlannedCategory {
    pub legacy_id: String,
    pub name: String,
    pub kind: Flow,
    pub color: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct PlannedTransaction {
    pub legacy_id: String,
    pub account_legacy_id: String,
    pub category_legacy_id: Option<String>,
    pub kind: Flow,
    pub amount: i64,
    pub title: String,
    pub note: Option<String>,
    pub occurred_at: i64,
    pub is_adjustment: bool,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct PlannedTransfer {
    pub legacy_id: String,
    pub from_legacy_id: String,
    pub to_legacy_id: String,
    pub amount: i64,
    pub fee: i64,
    pub title: String,
    pub note: Option<String>,
    pub occurred_at: i64,
}

/// Toàn bộ việc cần ghi. `base_report` đã có sẵn các số đếm tính được trước khi ghi.
#[derive(Debug, Default)]
pub struct ImportPlan {
    pub accounts: Vec<PlannedAccount>,
    pub categories: Vec<PlannedCategory>,
    pub transactions: Vec<PlannedTransaction>,
    pub transfers: Vec<PlannedTransfer>,
    pub base_report: ImportReport,
}

/// Đọc JSON và kiểm tra đúng là file sao lưu JWP, không mới hơn bản đọc được.
pub fn parse(json: &str) -> AppResult<JwpBackup> {
    let backup: JwpBackup = serde_json::from_str(json)
        .map_err(|e| AppError::InvalidInput(format!("backup json: {e}")))?;
    if backup.app != BACKUP_APP {
        return Err(AppError::InvalidInput("not a JWP backup".into()));
    }
    if backup.schema_version > MAX_SCHEMA_VERSION {
        return Err(AppError::InvalidInput(format!(
            "backup schema v{} is newer than supported v{MAX_SCHEMA_VERSION}",
            backup.schema_version
        )));
    }
    Ok(backup)
}

/// Cắt theo số ký tự (không theo byte) để không làm hỏng chữ có dấu.
fn truncate_chars(text: &str, max: usize) -> String {
    text.chars().take(max).collect()
}

/// Tên đã cắt khoảng trắng và giới hạn độ dài; rỗng thì dùng tên thay thế.
fn clean_name(raw: &str, max: usize) -> String {
    let name = truncate_chars(raw.trim(), max);
    if name.trim().is_empty() {
        FALLBACK_NAME.to_owned()
    } else {
        name
    }
}

/// Đoán loại ví từ tên (app cũ không lưu loại ví).
fn infer_kind(old: &OldAccount) -> AccountKind {
    if old.is_credit == Some(true) {
        return AccountKind::Credit;
    }
    let name = old.name.to_lowercase();
    if CASH_HINTS.iter().any(|h| name.contains(h)) {
        AccountKind::Cash
    } else if EWALLET_HINTS.iter().any(|h| name.contains(h)) {
        AccountKind::Ewallet
    } else {
        AccountKind::Bank
    }
}

/// Chữ đã cắt khoảng trắng và giới hạn độ dài; rỗng thì `None`.
fn trimmed_limited(raw: Option<&str>, max: usize) -> Option<String> {
    let text = truncate_chars(raw?.trim(), max);
    if text.trim().is_empty() {
        None
    } else {
        Some(text)
    }
}

fn flow_of(kind: &str) -> Option<Flow> {
    match kind {
        "income" => Some(Flow::Income),
        "expense" => Some(Flow::Expense),
        _ => None,
    }
}

fn plan_accounts(accounts: &[OldAccount]) -> Vec<PlannedAccount> {
    let mut seen = HashSet::new();
    accounts
        .iter()
        .filter(|a| seen.insert(a.id.clone()))
        .map(|a| PlannedAccount {
            legacy_id: a.id.clone(),
            name: clean_name(&a.name, MAX_ACCOUNT_NAME),
            kind: infer_kind(a),
            color: check_color(a.color.as_deref()).ok().flatten(),
            include_in_total: a.include_in_balance.unwrap_or(true),
            archived: a.archived.unwrap_or(false),
        })
        .collect()
}

/// Số lần mỗi danh mục được dùng cho thu / chi, để biết nó thuộc chiều nào.
#[derive(Default, Clone, Copy)]
struct Usage {
    income: u32,
    expense: u32,
}

/// Quyết định từng danh mục cũ thành một hay hai danh mục mới.
/// Trả về danh mục sẽ tạo và bảng tra `(mã danh mục cũ, chiều) → mã gốc mới`.
fn plan_categories(
    categories: &[OldCategory],
    transactions: &[OldTransaction],
) -> (Vec<PlannedCategory>, HashMap<(String, Flow), String>) {
    let mut usage: HashMap<&str, Usage> = HashMap::new();
    for tx in transactions {
        let (Some(flow), Some(category)) = (flow_of(&tx.kind), tx.category_id.as_deref()) else {
            continue;
        };
        let entry = usage.entry(category).or_default();
        match flow {
            Flow::Income => entry.income += 1,
            Flow::Expense => entry.expense += 1,
        }
    }

    let mut planned = Vec::new();
    let mut lookup = HashMap::new();
    let mut seen = HashSet::new();
    for old in categories.iter().filter(|c| seen.insert(c.id.clone())) {
        let used = usage.get(old.id.as_str()).copied().unwrap_or_default();
        let name = clean_name(&old.name, MAX_CATEGORY_NAME);
        let color = check_color(old.color.as_deref()).ok().flatten();
        // Chiều chính: chiều được dùng nhiều hơn; chưa dùng thì coi là chi.
        let primary = if used.income > used.expense {
            Flow::Income
        } else {
            Flow::Expense
        };
        let other = if primary == Flow::Income {
            Flow::Expense
        } else {
            Flow::Income
        };
        let other_uses = if other == Flow::Income {
            used.income
        } else {
            used.expense
        };

        planned.push(PlannedCategory {
            legacy_id: old.id.clone(),
            name: name.clone(),
            kind: primary,
            color: color.clone(),
        });
        lookup.insert((old.id.clone(), primary), old.id.clone());

        // Dùng cho cả hai chiều: tạo thêm một danh mục cho chiều còn lại.
        if other_uses > 0 {
            let split_id = format!("{}#{}", old.id, other.as_str());
            planned.push(PlannedCategory {
                legacy_id: split_id.clone(),
                name,
                kind: other,
                color,
            });
            lookup.insert((old.id.clone(), other), split_id);
        }
    }
    (planned, lookup)
}

/// Lập kế hoạch nhập từ file đã đọc.
pub fn plan(backup: JwpBackup) -> ImportPlan {
    let BackupData {
        accounts,
        categories,
        transactions,
        tags,
        schedules,
        debts,
        budgets,
        goals,
    } = backup.data;

    let planned_accounts = plan_accounts(&accounts);
    let account_ids: HashSet<&str> = planned_accounts
        .iter()
        .map(|a| a.legacy_id.as_str())
        .collect();
    let (planned_categories, category_lookup) = plan_categories(&categories, &transactions);

    // Phí chuyển khoản: giao dịch con của một lần chuyển tiền → cộng vào phí của lần chuyển đó.
    let transfer_ids: HashSet<&str> = transactions
        .iter()
        .filter(|t| t.kind == "transfer")
        .map(|t| t.id.as_str())
        .collect();
    let mut fees: HashMap<&str, i64> = HashMap::new();
    let mut fee_children: HashSet<&str> = HashSet::new();
    for tx in &transactions {
        if let Some(parent) = tx.parent_id.as_deref().filter(|p| transfer_ids.contains(p)) {
            *fees.entry(parent).or_default() += tx.amount.max(0);
            fee_children.insert(tx.id.as_str());
        }
    }

    let mut report = ImportReport {
        fees_merged: i64::try_from(fee_children.len()).unwrap_or(i64::MAX),
        ignored_tags: i64::try_from(tags.len()).unwrap_or(i64::MAX),
        ignored_schedules: i64::try_from(schedules.len()).unwrap_or(i64::MAX),
        ignored_debts: i64::try_from(debts.len()).unwrap_or(i64::MAX),
        ignored_budgets: i64::try_from(budgets.len()).unwrap_or(i64::MAX),
        ignored_goals: i64::try_from(goals.len()).unwrap_or(i64::MAX),
        ..ImportReport::default()
    };

    let mut planned_transactions = Vec::new();
    let mut planned_transfers = Vec::new();
    let mut seen = HashSet::new();
    for tx in &transactions {
        if fee_children.contains(tx.id.as_str()) || !seen.insert(tx.id.as_str()) {
            continue;
        }
        let title = trimmed_limited(tx.title.as_deref(), MAX_TITLE).unwrap_or_default();
        let note = trimmed_limited(tx.note.as_deref(), MAX_NOTE);
        let valid_account = account_ids.contains(tx.account_id.as_str());

        if tx.kind == "transfer" {
            let to = tx
                .to_account_id
                .as_deref()
                .filter(|id| account_ids.contains(id));
            match to {
                Some(to) if valid_account && tx.amount > 0 && to != tx.account_id => {
                    planned_transfers.push(PlannedTransfer {
                        legacy_id: tx.id.clone(),
                        from_legacy_id: tx.account_id.clone(),
                        to_legacy_id: to.to_owned(),
                        amount: tx.amount,
                        fee: fees.get(tx.id.as_str()).copied().unwrap_or(0),
                        title,
                        note,
                        occurred_at: tx.date,
                    });
                }
                _ => report.skipped_invalid += 1,
            }
            continue;
        }

        let Some(flow) = flow_of(&tx.kind) else {
            report.skipped_invalid += 1;
            continue;
        };
        if !valid_account || tx.amount <= 0 || tx.date <= 0 {
            report.skipped_invalid += 1;
            continue;
        }
        let category_legacy_id = tx
            .category_id
            .as_ref()
            .and_then(|c| category_lookup.get(&(c.clone(), flow)).cloned());
        planned_transactions.push(PlannedTransaction {
            legacy_id: tx.id.clone(),
            account_legacy_id: tx.account_id.clone(),
            category_legacy_id,
            kind: flow,
            amount: tx.amount,
            title,
            note,
            occurred_at: tx.date,
            is_adjustment: tx.is_adjustment.unwrap_or(false),
        });
    }

    ImportPlan {
        accounts: planned_accounts,
        categories: planned_categories,
        transactions: planned_transactions,
        transfers: planned_transfers,
        base_report: report,
    }
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use serde_json::{Value, json};

    use super::*;

    fn backup(data: Value) -> JwpBackup {
        parse(&json!({ "app": "JWP", "schemaVersion": 1, "data": data }).to_string()).unwrap()
    }

    fn account(id: &str, name: &str) -> Value {
        json!({ "id": id, "name": name, "color": "#FF8800" })
    }

    fn tx(id: &str, kind: &str, amount: i64, account: &str) -> Value {
        json!({ "id": id, "type": kind, "amount": amount, "accountId": account, "date": 1_700_000_000_000_i64 })
    }

    #[test]
    fn rejects_files_that_are_not_jwp_backups() {
        assert!(parse("không phải json").is_err());
        assert!(parse(r#"{"app":"Ivy","schemaVersion":1}"#).is_err());
        assert!(parse(r#"{"app":"JWP","schemaVersion":99}"#).is_err());
        assert!(parse(r#"{"app":"JWP","schemaVersion":1}"#).is_ok());
    }

    #[test]
    fn account_kind_is_inferred_from_name_and_credit_flag() {
        let plan = plan(backup(json!({
            "accounts": [
                account("a", "Tiền mặt"),
                account("b", "Momo"),
                account("c", "MB Bank"),
                { "id": "d", "name": "SPayLater", "isCredit": true },
            ]
        })));
        let kinds: Vec<_> = plan.accounts.iter().map(|a| a.kind).collect();
        assert_eq!(
            kinds,
            [
                AccountKind::Cash,
                AccountKind::Ewallet,
                AccountKind::Bank,
                AccountKind::Credit
            ]
        );
    }

    #[test]
    fn account_flags_and_color_are_mapped() {
        let plan = plan(backup(json!({
            "accounts": [{ "id": "a", "name": "Quỹ", "color": "#abcdef", "includeInBalance": false, "archived": true }]
        })));
        let a = &plan.accounts[0];
        assert!(!a.include_in_total);
        assert!(a.archived);
        assert_eq!(a.color.as_deref(), Some("#abcdef"));
    }

    #[test]
    fn bad_color_and_empty_name_fall_back() {
        let plan = plan(backup(json!({
            "accounts": [{ "id": "a", "name": "  ", "color": "xanh" }]
        })));
        assert_eq!(plan.accounts[0].name, FALLBACK_NAME);
        assert_eq!(plan.accounts[0].color, None);
    }

    #[test]
    fn long_names_are_truncated_by_characters() {
        let long = "ế".repeat(100);
        let plan = plan(backup(json!({ "accounts": [{ "id": "a", "name": long }] })));
        assert_eq!(plan.accounts[0].name.chars().count(), MAX_ACCOUNT_NAME);
    }

    #[test]
    fn category_kind_follows_usage() {
        let plan = plan(backup(json!({
            "accounts": [account("a", "Ví")],
            "categories": [
                { "id": "c1", "name": "Lương" },
                { "id": "c2", "name": "Ăn uống" },
                { "id": "c3", "name": "Chưa dùng" },
            ],
            "transactions": [
                { "id": "t1", "type": "income", "amount": 5, "accountId": "a", "categoryId": "c1", "date": 1 },
                { "id": "t2", "type": "expense", "amount": 5, "accountId": "a", "categoryId": "c2", "date": 1 },
            ]
        })));
        let kind = |id: &str| {
            plan.categories
                .iter()
                .find(|c| c.legacy_id == id)
                .unwrap()
                .kind
        };
        assert_eq!(kind("c1"), Flow::Income);
        assert_eq!(kind("c2"), Flow::Expense);
        assert_eq!(kind("c3"), Flow::Expense);
        assert_eq!(plan.categories.len(), 3);
    }

    #[test]
    fn category_used_for_both_flows_is_split_in_two() {
        let plan = plan(backup(json!({
            "accounts": [account("a", "Ví")],
            "categories": [{ "id": "c", "name": "Khác" }],
            "transactions": [
                { "id": "t1", "type": "expense", "amount": 5, "accountId": "a", "categoryId": "c", "date": 1 },
                { "id": "t2", "type": "expense", "amount": 5, "accountId": "a", "categoryId": "c", "date": 2 },
                { "id": "t3", "type": "income", "amount": 5, "accountId": "a", "categoryId": "c", "date": 3 },
            ]
        })));
        assert_eq!(plan.categories.len(), 2);
        let by_id = |id: &str| {
            plan.transactions
                .iter()
                .find(|t| t.legacy_id == id)
                .unwrap()
        };
        assert_eq!(by_id("t1").category_legacy_id.as_deref(), Some("c"));
        assert_eq!(by_id("t3").category_legacy_id.as_deref(), Some("c#income"));
        // mỗi giao dịch trỏ tới danh mục đúng chiều
        for t in &plan.transactions {
            let cat = plan
                .categories
                .iter()
                .find(|c| Some(&c.legacy_id) == t.category_legacy_id.as_ref());
            assert_eq!(cat.unwrap().kind, t.kind);
        }
    }

    #[test]
    fn title_and_note_stay_separate() {
        let plan = plan(backup(json!({
            "accounts": [account("a", "Ví")],
            "transactions": [
                { "id": "t1", "type": "expense", "amount": 5, "accountId": "a", "title": "Phở", "note": "quán A", "date": 1 },
                { "id": "t2", "type": "expense", "amount": 5, "accountId": "a", "title": " ", "date": 2 },
            ]
        })));
        assert_eq!(plan.transactions[0].title, "Phở");
        assert_eq!(plan.transactions[0].note.as_deref(), Some("quán A"));
        assert_eq!(plan.transactions[1].title, "");
        assert_eq!(plan.transactions[1].note, None);
    }

    #[test]
    fn invalid_rows_are_skipped_and_counted() {
        let plan = plan(backup(json!({
            "accounts": [account("a", "Ví")],
            "transactions": [
                tx("zero", "expense", 0, "a"),
                tx("orphan", "expense", 5, "không-có"),
                tx("odd", "lạ", 5, "a"),
                tx("ok", "expense", 5, "a"),
            ]
        })));
        assert_eq!(plan.transactions.len(), 1);
        assert_eq!(plan.base_report.skipped_invalid, 3);
    }

    #[test]
    fn transfer_absorbs_its_fee_child() {
        let plan = plan(backup(json!({
            "accounts": [account("a", "MB"), account("b", "Momo")],
            "transactions": [
                { "id": "t", "type": "transfer", "amount": 300_000, "accountId": "a", "toAccountId": "b", "date": 5 },
                { "id": "f", "type": "expense", "amount": 1_100, "accountId": "a", "parentId": "t", "date": 5 },
                tx("n", "expense", 10, "a"),
            ]
        })));
        assert_eq!(plan.transfers.len(), 1);
        assert_eq!(plan.transfers[0].fee, 1_100);
        assert_eq!(plan.transfers[0].amount, 300_000);
        assert_eq!(plan.base_report.fees_merged, 1);
        // phí con không thành giao dịch riêng, giao dịch thường vẫn còn
        assert_eq!(plan.transactions.len(), 1);
        assert_eq!(plan.transactions[0].legacy_id, "n");
    }

    #[test]
    fn broken_transfers_are_skipped() {
        let plan = plan(backup(json!({
            "accounts": [account("a", "A"), account("b", "B")],
            "transactions": [
                { "id": "t1", "type": "transfer", "amount": 5, "accountId": "a", "toAccountId": "a", "date": 1 },
                { "id": "t2", "type": "transfer", "amount": 5, "accountId": "a", "toAccountId": "x", "date": 1 },
                { "id": "t3", "type": "transfer", "amount": 0, "accountId": "a", "toAccountId": "b", "date": 1 },
            ]
        })));
        assert!(plan.transfers.is_empty());
        assert_eq!(plan.base_report.skipped_invalid, 3);
    }

    #[test]
    fn adjustment_flag_is_kept() {
        let plan = plan(backup(json!({
            "accounts": [account("a", "Ví")],
            "transactions": [
                { "id": "t", "type": "income", "amount": 5, "accountId": "a", "date": 1, "isAdjustment": true },
            ]
        })));
        assert!(plan.transactions[0].is_adjustment);
    }

    #[test]
    fn unsupported_tables_are_only_counted() {
        let plan = plan(backup(json!({
            "tags": [{}, {}],
            "schedules": [{}],
            "debts": [{}, {}, {}],
            "budgets": [{}],
            "goals": []
        })));
        let r = &plan.base_report;
        assert_eq!(
            (
                r.ignored_tags,
                r.ignored_schedules,
                r.ignored_debts,
                r.ignored_budgets,
                r.ignored_goals
            ),
            (2, 1, 3, 1, 0)
        );
    }

    #[test]
    fn duplicate_ids_in_file_are_planned_once() {
        let plan = plan(backup(json!({
            "accounts": [account("a", "Ví"), account("a", "Ví lặp")],
            "transactions": [tx("t", "expense", 5, "a"), tx("t", "expense", 5, "a")]
        })));
        assert_eq!(plan.accounts.len(), 1);
        assert_eq!(plan.transactions.len(), 1);
    }
}
