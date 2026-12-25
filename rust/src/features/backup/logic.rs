//! Đọc file sao lưu của app JWP cũ và lập kế hoạch ánh xạ sang cấu trúc mới.
//! Thuần: không đụng DB, nên test được bằng JSON dựng tay.

use std::collections::{HashMap, HashSet};

use super::model::{
    BACKUP_APP, BackupData, ImportReport, JwpBackup, MAX_SCHEMA_VERSION, OldAccount, OldBudget,
    OldCategory, OldDebt, OldDebtRecord, OldGoal, OldOccurrence, OldPerson, OldSchedule, OldTag,
    OldTransaction, OldTransactionTag,
};
use crate::{
    core::{
        calendar::Date,
        error::{AppError, AppResult},
        flow::Flow,
        validate::{check_color, check_icon},
    },
    features::accounts::model::AccountKind,
};

const MAX_ACCOUNT_NAME: usize = 60;
const MAX_CATEGORY_NAME: usize = 40;
const MAX_NOTE: usize = 500;
const MAX_TITLE: usize = 120;
const MAX_TAG_NAME: usize = 40;
const MAX_BUDGET_NAME: usize = 60;
const MAX_PERSON_NAME: usize = 60;
const MAX_SCHEDULE_TITLE: usize = 80;
const MAX_GOAL_NAME: usize = 60;
const MAX_PHONE: usize = 30;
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
    /// Khoá biểu tượng mới (`bank:tpb`...), nếu app cũ dùng logo ngân hàng / ví.
    pub icon: Option<String>,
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
    pub tags: Vec<PlannedTag>,
    /// Cặp (mã giao dịch cũ, mã nhãn cũ).
    pub transaction_tags: Vec<(String, String)>,
    pub budgets: Vec<PlannedBudget>,
    pub goals: Vec<PlannedGoal>,
    pub schedules: Vec<PlannedSchedule>,
    pub occurrences: Vec<PlannedOccurrence>,
    pub people: Vec<PlannedPerson>,
    pub debts: Vec<PlannedDebt>,
    pub debt_records: Vec<PlannedDebtRecord>,
    pub base_report: ImportReport,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct PlannedTag {
    pub legacy_id: String,
    pub name: String,
    pub color: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct PlannedGoal {
    pub legacy_id: String,
    pub name: String,
    pub target_amount: i64,
    pub account_legacy_id: Option<String>,
    pub saved_amount: i64,
    pub deadline: Option<String>,
    pub icon: Option<String>,
    pub color: Option<String>,
    pub note: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct PlannedBudget {
    pub legacy_id: String,
    pub name: String,
    pub amount: i64,
    pub start_day: Option<i64>,
    pub weekend_rule: &'static str,
    pub category_legacy_ids: Vec<String>,
    pub account_legacy_ids: Vec<String>,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct PlannedSchedule {
    pub legacy_id: String,
    pub kind: Flow,
    pub amount: i64,
    pub is_estimate: bool,
    pub account_legacy_id: String,
    pub category_legacy_id: Option<String>,
    pub title: String,
    pub note: Option<String>,
    pub start_date: String,
    pub frequency: &'static str,
    pub interval: i64,
    pub weekdays: Option<String>,
    pub month_day: Option<i64>,
    pub weekend_rule: &'static str,
    pub end_type: &'static str,
    pub end_date: Option<String>,
    pub end_count: Option<i64>,
    pub auto_post: bool,
    pub remind_days_before: i64,
    pub remind_time: String,
    pub active: bool,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct PlannedOccurrence {
    pub schedule_legacy_id: String,
    pub due_date: String,
    pub status: &'static str,
    pub new_date: Option<String>,
    pub amount: Option<i64>,
    pub transaction_legacy_id: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct PlannedPerson {
    pub legacy_id: String,
    pub name: String,
    pub phone: Option<String>,
    pub note: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct PlannedDebt {
    pub legacy_id: String,
    pub person_legacy_id: String,
    pub direction: &'static str,
    pub amount: i64,
    pub title: String,
    pub occurred_at: i64,
    pub due_date: Option<String>,
    pub note: Option<String>,
    pub account_legacy_id: Option<String>,
    pub transaction_legacy_id: Option<String>,
    pub closed_at: Option<i64>,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct PlannedDebtRecord {
    pub legacy_id: String,
    pub debt_legacy_id: String,
    pub kind: &'static str,
    pub amount: i64,
    pub occurred_at: i64,
    pub note: Option<String>,
    pub account_legacy_id: Option<String>,
    pub transaction_legacy_id: Option<String>,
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

/// `bank:TPB` (app cũ) → `bank:tpb` (khoá biểu tượng của app mới). Các khoá khác của app cũ (biểu tượng
/// Ionicons) không có tương đương nên bỏ qua; người dùng chọn lại trong app.
fn bank_icon_key(old: Option<&str>) -> Option<String> {
    let code = old?.trim().strip_prefix("bank:")?.to_ascii_lowercase();
    let valid = !code.is_empty() && code.len() <= 20 && code.chars().all(|c| c.is_ascii_lowercase() || c.is_ascii_digit());
    valid.then(|| format!("bank:{code}"))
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
            icon: bank_icon_key(a.icon.as_deref()),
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

/// Mọi bảng ngoài ví / danh mục / giao dịch: nhãn, ngân sách, lịch, sổ nợ.
#[derive(Default)]
struct Extras {
    tags: Vec<PlannedTag>,
    transaction_tags: Vec<(String, String)>,
    budgets: Vec<PlannedBudget>,
    goals: Vec<PlannedGoal>,
    schedules: Vec<PlannedSchedule>,
    occurrences: Vec<PlannedOccurrence>,
    people: Vec<PlannedPerson>,
    debts: Vec<PlannedDebt>,
    debt_records: Vec<PlannedDebtRecord>,
    skipped: i64,
}

const RULES: &[&str] = &["none", "before", "after"];

fn pick(value: Option<&str>, allowed: &[&'static str], default: &'static str) -> &'static str {
    value
        .and_then(|v| allowed.iter().copied().find(|a| *a == v))
        .unwrap_or(default)
}

fn pick_strict(value: &str, allowed: &[&'static str]) -> Option<&'static str> {
    allowed.iter().copied().find(|a| *a == value)
}

/// Ngày `YYYY-MM-DD` hợp lệ.
fn valid_date(value: Option<&str>) -> Option<String> {
    let text = value?.trim();
    Date::parse_iso(text).map(|_| text.to_owned())
}

fn split_ids(raw: Option<&str>) -> Vec<String> {
    raw.map(|r| {
        r.split(',')
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .map(str::to_owned)
            .collect()
    })
    .unwrap_or_default()
}

fn plan_tags(tags: &[OldTag], links: &[OldTransactionTag], tx_ids: &HashSet<&str>, e: &mut Extras) {
    let mut seen = HashSet::new();
    for t in tags.iter().filter(|t| seen.insert(t.id.as_str())) {
        let name = truncate_chars(t.name.trim(), MAX_TAG_NAME);
        if name.is_empty() {
            e.skipped += 1;
            continue;
        }
        e.tags.push(PlannedTag {
            legacy_id: t.id.clone(),
            name,
            color: check_color(t.color.as_deref()).ok().flatten(),
        });
    }
    let tag_ids: HashSet<&str> = e.tags.iter().map(|t| t.legacy_id.as_str()).collect();
    let mut pairs = HashSet::new();
    let planned: Vec<(String, String)> = links
        .iter()
        .filter(|l| {
            tx_ids.contains(l.transaction_id.as_str()) && tag_ids.contains(l.tag_id.as_str())
        })
        .filter(|l| pairs.insert((l.transaction_id.as_str(), l.tag_id.as_str())))
        .map(|l| (l.transaction_id.clone(), l.tag_id.clone()))
        .collect();
    e.transaction_tags = planned;
}

fn plan_budgets(
    budgets: &[OldBudget],
    account_ids: &HashSet<&str>,
    category_lookup: &HashMap<(String, Flow), String>,
    e: &mut Extras,
) {
    let mut seen = HashSet::new();
    for b in budgets.iter().filter(|b| seen.insert(b.id.as_str())) {
        let name = truncate_chars(b.name.trim(), MAX_BUDGET_NAME);
        if name.is_empty() || b.amount < 0 {
            e.skipped += 1;
            continue;
        }
        let categories = split_ids(b.category_ids.as_deref())
            .into_iter()
            .filter_map(|id| category_lookup.get(&(id, Flow::Expense)).cloned())
            .collect();
        let accounts = split_ids(b.account_ids.as_deref())
            .into_iter()
            .filter(|id| account_ids.contains(id.as_str()))
            .collect();
        e.budgets.push(PlannedBudget {
            legacy_id: b.id.clone(),
            name,
            amount: b.amount,
            start_day: b.start_day.filter(|d| (1..=31).contains(d)),
            weekend_rule: pick(b.weekend_rule.as_deref(), RULES, "none"),
            category_legacy_ids: categories,
            account_legacy_ids: accounts,
        });
    }
}

fn plan_goals(goals: &[OldGoal], account_ids: &HashSet<&str>, e: &mut Extras) {
    let mut seen = HashSet::new();
    for g in goals.iter().filter(|g| seen.insert(g.id.as_str())) {
        let name = truncate_chars(g.name.trim(), MAX_GOAL_NAME);
        if name.is_empty() || g.target_amount <= 0 {
            e.skipped += 1;
            continue;
        }
        e.goals.push(PlannedGoal {
            legacy_id: g.id.clone(),
            name,
            target_amount: g.target_amount,
            account_legacy_id: g
                .account_id
                .clone()
                .filter(|a| account_ids.contains(a.as_str())),
            saved_amount: g.saved_amount.max(0),
            deadline: g
                .deadline
                .as_deref()
                .and_then(Date::parse_iso)
                .map(Date::to_iso),
            icon: check_icon(g.icon.as_deref()).ok().flatten(),
            color: check_color(g.color.as_deref()).ok().flatten(),
            note: trimmed_limited(g.note.as_deref(), MAX_NOTE),
        });
    }
}

fn plan_schedules(
    schedules: &[OldSchedule],
    occurrences: &[OldOccurrence],
    account_ids: &HashSet<&str>,
    category_lookup: &HashMap<(String, Flow), String>,
    tx_ids: &HashSet<&str>,
    e: &mut Extras,
) {
    let mut seen = HashSet::new();
    for s in schedules.iter().filter(|s| seen.insert(s.id.as_str())) {
        let (Some(kind), Some(frequency), Some(start)) = (
            flow_of(&s.kind),
            pick_strict(&s.frequency, &["once", "daily", "weekly", "monthly", "yearly"]),
            valid_date(Some(&s.start_date)),
        ) else {
            e.skipped += 1;
            continue;
        };
        if s.amount < 0 || !account_ids.contains(s.account_id.as_str()) {
            e.skipped += 1;
            continue;
        }
        let category = s
            .category_id
            .as_ref()
            .and_then(|c| category_lookup.get(&(c.clone(), kind)).cloned());
        e.schedules.push(PlannedSchedule {
            legacy_id: s.id.clone(),
            kind,
            amount: s.amount,
            is_estimate: s.is_estimate.unwrap_or(false),
            account_legacy_id: s.account_id.clone(),
            category_legacy_id: category,
            title: trimmed_limited(s.title.as_deref(), MAX_SCHEDULE_TITLE).unwrap_or_default(),
            note: trimmed_limited(s.note.as_deref(), MAX_NOTE),
            start_date: start,
            frequency,
            interval: s.interval.filter(|i| *i >= 1).unwrap_or(1),
            weekdays: s.weekdays.clone().filter(|w| {
                !w.trim().is_empty() && w.chars().all(|c| c.is_ascii_digit() || c == ',')
            }),
            month_day: s.month_day.filter(|d| *d == -1 || (1..=31).contains(d)),
            weekend_rule: pick(s.weekend_rule.as_deref(), RULES, "none"),
            end_type: pick(s.end_type.as_deref(), &["never", "until", "count"], "never"),
            end_date: valid_date(s.end_date.as_deref()),
            end_count: s.end_count.filter(|c| *c >= 1),
            auto_post: s.auto_post.unwrap_or(false),
            remind_days_before: s.remind_days_before.map_or(1, |d| d.clamp(0, 30)),
            remind_time: s.remind_time.clone().unwrap_or_else(|| "09:00".to_owned()),
            active: s.active.unwrap_or(true),
        });
    }
    let schedule_ids: HashSet<&str> = e.schedules.iter().map(|s| s.legacy_id.as_str()).collect();
    let mut seen = HashSet::new();
    let mut planned = Vec::new();
    for o in occurrences {
        let status = pick_strict(&o.status, &["paid", "skipped", "rescheduled"]);
        let due = valid_date(Some(&o.due_date));
        let (Some(status), Some(due)) = (status, due) else {
            e.skipped += 1;
            continue;
        };
        if !schedule_ids.contains(o.schedule_id.as_str())
            || !seen.insert((o.schedule_id.as_str(), due.clone()))
        {
            e.skipped += 1;
            continue;
        }
        planned.push(PlannedOccurrence {
            schedule_legacy_id: o.schedule_id.clone(),
            due_date: due,
            status,
            new_date: valid_date(o.new_date.as_deref()),
            amount: o.amount.filter(|a| *a >= 0),
            transaction_legacy_id: o
                .transaction_id
                .clone()
                .filter(|t| tx_ids.contains(t.as_str())),
        });
    }
    e.occurrences = planned;
}

fn plan_debts(
    people: &[OldPerson],
    debts: &[OldDebt],
    records: &[OldDebtRecord],
    account_ids: &HashSet<&str>,
    tx_ids: &HashSet<&str>,
    e: &mut Extras,
) {
    let mut seen = HashSet::new();
    for p in people.iter().filter(|p| seen.insert(p.id.as_str())) {
        let name = truncate_chars(p.name.trim(), MAX_PERSON_NAME);
        if name.is_empty() {
            e.skipped += 1;
            continue;
        }
        e.people.push(PlannedPerson {
            legacy_id: p.id.clone(),
            name,
            phone: trimmed_limited(p.phone.as_deref(), MAX_PHONE),
            note: trimmed_limited(p.note.as_deref(), MAX_NOTE),
        });
    }
    let person_ids: HashSet<&str> = e.people.iter().map(|p| p.legacy_id.as_str()).collect();
    let account_of = |id: &Option<String>| id.clone().filter(|a| account_ids.contains(a.as_str()));
    let tx_of = |id: &Option<String>| id.clone().filter(|t| tx_ids.contains(t.as_str()));

    let mut seen = HashSet::new();
    for d in debts.iter().filter(|d| seen.insert(d.id.as_str())) {
        let Some(direction) = pick_strict(&d.direction, &["lent", "borrowed"]) else {
            e.skipped += 1;
            continue;
        };
        if d.amount < 0 || d.date <= 0 || !person_ids.contains(d.person_id.as_str()) {
            e.skipped += 1;
            continue;
        }
        e.debts.push(PlannedDebt {
            legacy_id: d.id.clone(),
            person_legacy_id: d.person_id.clone(),
            direction,
            amount: d.amount,
            title: trimmed_limited(d.title.as_deref(), MAX_TITLE).unwrap_or_default(),
            occurred_at: d.date,
            due_date: valid_date(d.due_date.as_deref()),
            note: trimmed_limited(d.note.as_deref(), MAX_NOTE),
            account_legacy_id: account_of(&d.account_id),
            transaction_legacy_id: tx_of(&d.transaction_id),
            closed_at: d.closed_at,
        });
    }
    let debt_ids: HashSet<&str> = e.debts.iter().map(|d| d.legacy_id.as_str()).collect();
    let mut seen = HashSet::new();
    for r in records.iter().filter(|r| seen.insert(r.id.as_str())) {
        let Some(kind) = pick_strict(&r.kind, &["repay", "increase", "interest"]) else {
            e.skipped += 1;
            continue;
        };
        if r.amount < 0 || r.date <= 0 || !debt_ids.contains(r.debt_id.as_str()) {
            e.skipped += 1;
            continue;
        }
        e.debt_records.push(PlannedDebtRecord {
            legacy_id: r.id.clone(),
            debt_legacy_id: r.debt_id.clone(),
            kind,
            amount: r.amount,
            occurred_at: r.date,
            note: trimmed_limited(r.note.as_deref(), MAX_NOTE),
            account_legacy_id: account_of(&r.account_id),
            transaction_legacy_id: tx_of(&r.transaction_id),
        });
    }
}

/// Lập kế hoạch nhập từ file đã đọc.
pub fn plan(backup: JwpBackup) -> ImportPlan {
    let BackupData {
        accounts,
        categories,
        transactions,
        tags,
        transaction_tags,
        schedules,
        schedule_occurrences,
        people,
        debts,
        debt_records,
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

    // Mã giao dịch trong file: giao dịch gốc hoặc chuyển tiền sẽ có trong DB sau khi nhập.
    let tx_ids: HashSet<&str> = transactions.iter().map(|t| t.id.as_str()).collect();
    let mut extras = Extras::default();
    plan_tags(&tags, &transaction_tags, &tx_ids, &mut extras);
    plan_budgets(&budgets, &account_ids, &category_lookup, &mut extras);
    plan_goals(&goals, &account_ids, &mut extras);
    plan_schedules(
        &schedules,
        &schedule_occurrences,
        &account_ids,
        &category_lookup,
        &tx_ids,
        &mut extras,
    );
    plan_debts(&people, &debts, &debt_records, &account_ids, &tx_ids, &mut extras);
    report.skipped_invalid += extras.skipped;

    ImportPlan {
        accounts: planned_accounts,
        categories: planned_categories,
        transactions: planned_transactions,
        transfers: planned_transfers,
        tags: extras.tags,
        transaction_tags: extras.transaction_tags,
        budgets: extras.budgets,
        goals: extras.goals,
        schedules: extras.schedules,
        occurrences: extras.occurrences,
        people: extras.people,
        debts: extras.debts,
        debt_records: extras.debt_records,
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
    fn goals_are_planned_and_invalid_ones_skipped() {
        let plan = plan(backup(json!({
            "accounts": [{ "id": "a1", "name": "Ví", "type": "cash", "initialBalance": 0 }],
            "goals": [
                { "id": "g1", "name": " Mua xe ", "targetAmount": 50_000_000, "accountId": "a1",
                  "savedAmount": -5, "deadline": "2027-06-30", "color": "#7C3AED" },
                { "id": "g2", "name": "Lạc ví", "targetAmount": 10, "accountId": "zzz", "deadline": "bậy" },
                { "id": "g3", "name": "Sai", "targetAmount": 0 },
                { "id": "g1", "name": "Trùng", "targetAmount": 5 }
            ]
        })));
        assert_eq!(plan.goals.len(), 2);
        let g = &plan.goals[0];
        assert_eq!((g.name.as_str(), g.saved_amount), ("Mua xe", 0));
        assert_eq!(g.account_legacy_id.as_deref(), Some("a1"));
        assert_eq!(g.deadline.as_deref(), Some("2027-06-30"));
        assert_eq!(plan.goals[1].account_legacy_id, None);
        assert_eq!(plan.goals[1].deadline, None);
        assert_eq!(plan.base_report.skipped_invalid, 1);
    }

    #[test]
    fn tags_are_planned_and_dangling_links_dropped() {
        let plan = plan(backup(json!({
            "accounts": [account("a", "Ví")],
            "transactions": [tx("t1", "expense", 5, "a")],
            "tags": [
                { "id": "g1", "name": "  Du lịch " },
                { "id": "g1", "name": "lặp" },
                { "id": "g2", "name": "   " },
            ],
            "transactionTags": [
                { "transactionId": "t1", "tagId": "g1" },
                { "transactionId": "t1", "tagId": "g1" },
                { "transactionId": "t1", "tagId": "g2" },
                { "transactionId": "không", "tagId": "g1" },
            ]
        })));
        assert_eq!(plan.tags.len(), 1);
        assert_eq!(plan.tags[0].name, "Du lịch");
        assert_eq!(plan.transaction_tags, [("t1".to_owned(), "g1".to_owned())]);
        assert_eq!(plan.base_report.skipped_invalid, 1);
    }

    #[test]
    fn budget_categories_map_to_expense_side_and_bad_values_fall_back() {
        let plan = plan(backup(json!({
            "accounts": [account("a", "Ví")],
            "categories": [{ "id": "c", "name": "Ăn" }],
            "budgets": [
                { "id": "b", "name": "Ăn uống", "amount": 100, "categoryIds": "c, x", "accountIds": "a,zz",
                  "startDay": 40, "weekendRule": "lạ" },
            ]
        })));
        let b = &plan.budgets[0];
        assert_eq!(b.category_legacy_ids, ["c"]);
        assert_eq!(b.account_legacy_ids, ["a"]);
        assert_eq!((b.start_day, b.weekend_rule), (None, "none"));
    }

    #[test]
    fn schedules_keep_valid_rows_only() {
        let sched = |id: &str, account: &str, freq: &str, date: &str| {
            json!({ "id": id, "type": "expense", "amount": 10, "accountId": account,
                    "startDate": date, "frequency": freq, "remindDaysBefore": 99, "weekdays": "1,3" })
        };
        let plan = plan(backup(json!({
            "accounts": [account("a", "Ví")],
            "schedules": [
                sched("ok", "a", "weekly", "2026-08-19"),
                sched("no-account", "zz", "weekly", "2026-08-19"),
                sched("bad-freq", "a", "hourly", "2026-08-19"),
                sched("bad-date", "a", "weekly", "19/08/2026"),
            ],
            "scheduleOccurrences": [
                { "scheduleId": "ok", "dueDate": "2026-08-19", "status": "skipped" },
                { "scheduleId": "ok", "dueDate": "2026-08-19", "status": "skipped" },
                { "scheduleId": "bad-freq", "dueDate": "2026-08-19", "status": "paid" },
            ]
        })));
        assert_eq!(plan.schedules.len(), 1);
        assert_eq!(plan.schedules[0].remind_days_before, 30);
        assert_eq!(plan.schedules[0].weekdays.as_deref(), Some("1,3"));
        assert_eq!(plan.occurrences.len(), 1);
    }

    #[test]
    fn debts_need_a_known_person() {
        let plan = plan(backup(json!({
            "people": [{ "id": "p", "name": "Phương" }],
            "debts": [
                { "id": "d1", "personId": "p", "direction": "lent", "amount": 5, "date": 1_700_000_000_000_i64 },
                { "id": "d2", "personId": "zz", "direction": "lent", "amount": 5, "date": 1_700_000_000_000_i64 },
            ],
            "debtRecords": [
                { "id": "r1", "debtId": "d1", "type": "repay", "amount": 1, "date": 1_700_000_000_000_i64 },
                { "id": "r2", "debtId": "d2", "type": "repay", "amount": 1, "date": 1_700_000_000_000_i64 },
            ]
        })));
        assert_eq!((plan.debts.len(), plan.debt_records.len()), (1, 1));
        assert_eq!(plan.base_report.skipped_invalid, 2);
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

    #[test]
    fn bank_logo_keys_are_carried_over_in_lowercase() {
        let plan = plan(backup(json!({
            "accounts": [
                { "id": "a", "name": "TP Bank", "icon": "bank:TPB" },
                { "id": "b", "name": "Tiền mặt", "icon": "cash-outline" },
                { "id": "c", "name": "Lạ", "icon": "bank:" },
                { "id": "d", "name": "Không có" }
            ]
        })));
        let icons: Vec<_> = plan.accounts.iter().map(|a| a.icon.clone()).collect();
        assert_eq!(icons, vec![Some("bank:tpb".to_owned()), None, None, None]);
    }
}
