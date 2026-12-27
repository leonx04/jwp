//! Test của `logic`: JSON dựng tay, không đụng DB.
#![allow(clippy::unwrap_used)] // test được phép unwrap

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
