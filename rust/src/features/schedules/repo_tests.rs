//! Test của `repo`.
#![allow(clippy::unwrap_used)] // test được phép unwrap

use super::*;
use crate::{
    core::{db::open_in_memory, weekend::WeekendRule},
    features::{
        recurrence::model::{EndType, Frequency},
        schedules::{logic::clean, model::ScheduleInput},
    },
};

fn d(y: i32, m: u32, day: u32) -> Date {
    Date {
        year: y,
        month: m,
        day,
    }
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

fn monthly(title: &str, amount: i64, start: &str) -> ScheduleInput {
    ScheduleInput {
        flow: Flow::Expense,
        amount,
        is_estimate: false,
        account_id: 1,
        category_id: None,
        title: title.into(),
        note: None,
        start_date: start.into(),
        frequency: Frequency::Monthly,
        interval: 1,
        weekdays: vec![],
        month_day: None,
        weekend_rule: WeekendRule::None,
        end_type: EndType::Never,
        end_date: None,
        end_count: None,
        auto_post: false,
        remind_days_before: 2,
        remind_time: "09:00".into(),
        active: true,
    }
}

fn make(conn: &Connection, input: &ScheduleInput) -> Schedule {
    let (c, time) = clean(input).unwrap();
    insert(conn, input, &c, &time, 1).unwrap()
}

fn balance(conn: &Connection) -> i64 {
    conn.query_row(
        "SELECT COALESCE(SUM(amount), 0) FROM transactions",
        [],
        |r| r.get(0),
    )
    .unwrap()
}

#[test]
fn crud_roundtrip_and_validation_of_references() {
    let conn = setup();
    let s = make(&conn, &monthly("Tiền nhà", 5_000_000, "2026-11-05"));
    assert_eq!(s.title, "Tiền nhà");
    assert_eq!(get(&conn, s.id).unwrap(), s);

    let mut edit = monthly("Tiền nhà mới", 6_000_000, "2026-11-05");
    edit.weekdays = vec![];
    let (c, time) = clean(&edit).unwrap();
    let updated = update(&conn, s.id, &edit, &c, &time, 2).unwrap();
    assert_eq!(updated.amount, 6_000_000);

    let off = set_active(&conn, s.id, false, 3).unwrap();
    assert!(!off.active);
    assert!(list(&conn, false).unwrap().is_empty());
    assert_eq!(list(&conn, true).unwrap().len(), 1);

    delete(&conn, s.id).unwrap();
    assert_eq!(delete(&conn, s.id).unwrap_err().code(), "not_found");

    let mut bad = monthly("X", 1, "2026-11-05");
    bad.account_id = 99;
    let (c, time) = clean(&bad).unwrap();
    assert_eq!(
        insert(&conn, &bad, &c, &time, 1).unwrap_err().code(),
        "not_found"
    );
    let mut wrong_kind = monthly("X", 1, "2026-11-05");
    wrong_kind.category_id = Some(
        conn.query_row(
            "SELECT id FROM categories WHERE kind = 'income' LIMIT 1",
            [],
            |r| r.get(0),
        )
        .unwrap(),
    );
    let (c, time) = clean(&wrong_kind).unwrap();
    assert_eq!(
        insert(&conn, &wrong_kind, &c, &time, 1).unwrap_err().code(),
        "invalid_input"
    );
}

#[test]
fn items_are_generated_from_rule_in_window() {
    let conn = setup();
    make(&conn, &monthly("Tiền nhà", 5_000_000, "2026-09-05"));
    let items = scheduled_items(&conn, d(2026, 11, 1), d(2027, 1, 31), false).unwrap();
    let dates: Vec<_> = items.iter().map(|i| i.date.as_str()).collect();
    assert_eq!(dates, ["2026-11-05", "2026-12-05", "2027-01-05"]);
    assert!(
        items
            .iter()
            .all(|i| i.state == ItemState::Pending && i.amount == 5_000_000)
    );
}

#[test]
fn pay_creates_transaction_and_marks_paid_once() {
    let conn = setup();
    let s = make(&conn, &monthly("Tiền nhà", 5_000_000, "2026-11-05"));
    let at = local_start_ms(d(2026, 11, 5)) + 1000;
    let tx = pay(&conn, s.id, d(2026, 11, 5), None, at, 10).unwrap();
    assert_eq!(
        (tx.amount, tx.kind, tx.title.as_str()),
        (5_000_000, Flow::Expense, "Tiền nhà")
    );
    assert_eq!(balance(&conn), 5_000_000);

    let pending = scheduled_items(&conn, d(2026, 11, 1), d(2026, 11, 30), false).unwrap();
    assert!(pending.is_empty());
    let all = scheduled_items(&conn, d(2026, 11, 1), d(2026, 11, 30), true).unwrap();
    assert_eq!(
        (all[0].state, all[0].transaction_id),
        (ItemState::Paid, Some(tx.id))
    );

    assert_eq!(
        pay(&conn, s.id, d(2026, 11, 5), None, at, 11)
            .unwrap_err()
            .code(),
        "invalid_input"
    );
    assert_eq!(balance(&conn), 5_000_000); // không ghi trùng
}

#[test]
fn estimate_needs_actual_amount_and_uses_it() {
    let conn = setup();
    let mut input = monthly("Điện", 800_000, "2026-11-10");
    input.is_estimate = true;
    let s = make(&conn, &input);
    let at = local_start_ms(d(2026, 11, 10)) + 1000;
    assert_eq!(
        pay(&conn, s.id, d(2026, 11, 10), None, at, 1)
            .unwrap_err()
            .code(),
        "invalid_input"
    );
    let tx = pay(&conn, s.id, d(2026, 11, 10), Some(912_000), at, 1).unwrap();
    assert_eq!(tx.amount, 912_000);
    let all = scheduled_items(&conn, d(2026, 11, 1), d(2026, 11, 30), true).unwrap();
    assert_eq!(all[0].amount, 912_000);
}

#[test]
fn pay_rejects_dates_that_are_not_occurrences() {
    let conn = setup();
    let s = make(&conn, &monthly("Nhà", 1, "2026-11-05"));
    let at = local_start_ms(d(2026, 11, 6));
    assert_eq!(
        pay(&conn, s.id, d(2026, 11, 6), None, at, 1)
            .unwrap_err()
            .code(),
        "invalid_input"
    );
    assert_eq!(
        pay(&conn, 99, d(2026, 11, 5), None, at, 1)
            .unwrap_err()
            .code(),
        "not_found"
    );
    assert_eq!(balance(&conn), 0);
}

#[test]
fn set_amount_changes_one_occurrence_and_survives_move() {
    let conn = setup();
    let s = make(&conn, &monthly("Tiền nhà", 5_000_000, "2026-11-05"));
    set_amount(&conn, s.id, d(2026, 11, 5), 6_000_000, 10).unwrap();
    let items = scheduled_items(&conn, d(2026, 11, 1), d(2026, 12, 31), false).unwrap();
    assert_eq!(
        items.iter().map(|i| i.amount).collect::<Vec<_>>(),
        [6_000_000, 5_000_000]
    );
    assert!(items.iter().all(|i| i.state == ItemState::Pending));

    reschedule(&conn, s.id, d(2026, 11, 5), d(2026, 11, 9), 11).unwrap();
    let moved = scheduled_items(&conn, d(2026, 11, 1), d(2026, 11, 30), false).unwrap();
    assert_eq!((moved[0].date.as_str(), moved[0].amount), ("2026-11-09", 6_000_000));

    // Số trùng số của lịch và chưa dời ngày: bỏ ghi đè
    set_amount(&conn, s.id, d(2026, 12, 5), 5_000_000, 12).unwrap();
    let count: i64 = conn
        .query_row("SELECT COUNT(*) FROM schedule_occurrences", [], |r| r.get(0))
        .unwrap();
    assert_eq!(count, 1);

    assert!(set_amount(&conn, s.id, d(2026, 12, 5), 0, 13).is_err());
    let at = local_start_ms(d(2026, 11, 9));
    pay(&conn, s.id, d(2026, 11, 5), None, at, 14).unwrap();
    assert!(set_amount(&conn, s.id, d(2026, 11, 5), 7_000_000, 15).is_err());
}

#[test]
fn amount_override_still_auto_posts() {
    let conn = setup();
    let mut input = monthly("Lương", 10_000_000, "2026-11-05");
    input.auto_post = true;
    let s = make(&conn, &input);
    set_amount(&conn, s.id, d(2026, 11, 5), 12_000_000, 10).unwrap();
    let posted = auto_post_due(&conn, d(2026, 11, 6), 20).unwrap();
    assert_eq!(posted, 1);
    let amount: i64 = conn
        .query_row("SELECT amount FROM transactions", [], |r| r.get(0))
        .unwrap();
    assert_eq!(amount, 12_000_000);
}

#[test]
fn skip_hides_occurrence_and_undo_restores_it() {
    let conn = setup();
    let s = make(&conn, &monthly("Nhà", 100, "2026-11-05"));
    skip(&conn, s.id, d(2026, 11, 5), 1).unwrap();
    assert!(
        scheduled_items(&conn, d(2026, 11, 1), d(2026, 11, 30), false)
            .unwrap()
            .is_empty()
    );
    let all = scheduled_items(&conn, d(2026, 11, 1), d(2026, 11, 30), true).unwrap();
    assert_eq!(all[0].state, ItemState::Skipped);
    assert_eq!(balance(&conn), 0);

    undo(&conn, s.id, d(2026, 11, 5)).unwrap();
    assert_eq!(
        scheduled_items(&conn, d(2026, 11, 1), d(2026, 11, 30), false)
            .unwrap()
            .len(),
        1
    );
    assert_eq!(
        undo(&conn, s.id, d(2026, 11, 5)).unwrap_err().code(),
        "not_found"
    );
}

#[test]
fn undo_of_paid_occurrence_deletes_its_transaction() {
    let conn = setup();
    let s = make(&conn, &monthly("Nhà", 100, "2026-11-05"));
    let at = local_start_ms(d(2026, 11, 5)) + 1000;
    pay(&conn, s.id, d(2026, 11, 5), None, at, 1).unwrap();
    assert_eq!(balance(&conn), 100);
    undo(&conn, s.id, d(2026, 11, 5)).unwrap();
    assert_eq!(balance(&conn), 0);
    assert_eq!(
        scheduled_items(&conn, d(2026, 11, 1), d(2026, 11, 30), false)
            .unwrap()
            .len(),
        1
    );
}

#[test]
fn reschedule_moves_item_across_window_edges() {
    let conn = setup();
    let s = make(&conn, &monthly("Nhà", 100, "2026-11-05"));
    reschedule(&conn, s.id, d(2026, 11, 5), d(2026, 12, 3), 1).unwrap();
    // không còn trong tháng 11
    assert!(
        scheduled_items(&conn, d(2026, 11, 1), d(2026, 11, 30), false)
            .unwrap()
            .iter()
            .all(|i| i.due_date != "2026-11-05")
    );
    // xuất hiện ở tháng 12 với ngày mới và ngày gốc cũ
    let dec = scheduled_items(&conn, d(2026, 12, 1), d(2026, 12, 31), false).unwrap();
    let moved = dec.iter().find(|i| i.due_date == "2026-11-05").unwrap();
    assert_eq!(moved.date, "2026-12-03");
    // thanh toán kỳ đã dời vẫn dùng ngày gốc làm khoá
    let at = local_start_ms(d(2026, 12, 3)) + 1000;
    pay(&conn, s.id, d(2026, 11, 5), None, at, 1).unwrap();
    assert_eq!(balance(&conn), 100);
}

#[test]
fn paid_occurrence_cannot_be_skipped_or_moved() {
    let conn = setup();
    let s = make(&conn, &monthly("Nhà", 100, "2026-11-05"));
    let at = local_start_ms(d(2026, 11, 5)) + 1000;
    pay(&conn, s.id, d(2026, 11, 5), None, at, 1).unwrap();
    assert!(skip(&conn, s.id, d(2026, 11, 5), 2).is_err());
    assert!(reschedule(&conn, s.id, d(2026, 11, 5), d(2026, 11, 9), 2).is_err());
}

#[test]
fn auto_post_records_due_items_once_and_skips_estimates() {
    let conn = setup();
    let mut salary = monthly("Lương", 15_000_000, "2026-09-25");
    salary.flow = Flow::Income;
    salary.auto_post = true;
    let s = make(&conn, &salary);
    let mut power = monthly("Điện", 800_000, "2026-09-10");
    power.is_estimate = true;
    make(&conn, &power);
    let mut manual = monthly("Nhà", 5_000_000, "2026-09-05");
    manual.auto_post = false;
    make(&conn, &manual);

    let today = d(2026, 11, 26);
    let n = auto_post_due(&conn, today, 100).unwrap();
    assert_eq!(n, 3); // 25/9, 25/10, 25/11
    let income: i64 = conn
        .query_row(
            "SELECT SUM(amount) FROM transactions WHERE kind = 'income'",
            [],
            |r| r.get(0),
        )
        .unwrap();
    assert_eq!(income, 45_000_000);
    // chạy lại không ghi trùng
    assert_eq!(auto_post_due(&conn, today, 101).unwrap(), 0);
    let _ = s;
}

#[test]
fn auto_post_ignores_very_old_occurrences() {
    let conn = setup();
    let mut input = monthly("Cũ", 10, "2025-01-05");
    input.auto_post = true;
    make(&conn, &input);
    let n = auto_post_due(&conn, d(2026, 11, 26), 1).unwrap();
    assert_eq!(n, 2); // chỉ 62 ngày gần nhất (từ 25/9): 5/10 và 5/11
}

#[test]
fn reminders_cover_window_and_overdue_but_not_auto_or_done() {
    let conn = setup();
    let s = make(&conn, &monthly("Nhà", 100, "2026-11-05")); // nhắc trước 2 ngày
    let mut auto = monthly("Lương", 5, "2026-11-05");
    auto.auto_post = true;
    make(&conn, &auto);

    // 3/11: còn 2 ngày → nhắc
    let r = due_reminders(&conn, d(2026, 11, 3)).unwrap();
    assert_eq!(r.len(), 1);
    assert_eq!((r[0].title.as_str(), r[0].days_left), ("Nhà", 2));
    // 2/11: còn 3 ngày → chưa nhắc
    assert!(due_reminders(&conn, d(2026, 11, 2)).unwrap().is_empty());
    // 8/11: quá hạn 3 ngày → vẫn nhắc
    assert_eq!(
        due_reminders(&conn, d(2026, 11, 8)).unwrap()[0].days_left,
        -3
    );
    // đã trả thì hết nhắc
    let at = local_start_ms(d(2026, 11, 5)) + 1000;
    pay(&conn, s.id, d(2026, 11, 5), None, at, 1).unwrap();
    assert!(due_reminders(&conn, d(2026, 11, 8)).unwrap().is_empty());
}

#[test]
fn weekend_rule_applies_to_items() {
    let conn = setup();
    let mut input = monthly("Nhà", 100, "2026-10-17"); // thứ Bảy
    input.weekend_rule = WeekendRule::After;
    make(&conn, &input);
    let items = scheduled_items(&conn, d(2026, 10, 1), d(2026, 10, 31), false).unwrap();
    assert_eq!(items[0].date, "2026-10-19");
}

#[test]
fn inactive_schedules_produce_no_items() {
    let conn = setup();
    let s = make(&conn, &monthly("Nhà", 100, "2026-11-05"));
    set_active(&conn, s.id, false, 2).unwrap();
    assert!(
        scheduled_items(&conn, d(2026, 11, 1), d(2026, 11, 30), true)
            .unwrap()
            .is_empty()
    );
}
