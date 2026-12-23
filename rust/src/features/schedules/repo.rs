//! Truy vấn SQL cho lịch định kỳ và các kỳ đã xử lý.

use std::collections::{BTreeSet, HashMap};

use rusqlite::{Connection, OptionalExtension, Row, params};

use super::{
    logic::{CleanSchedule, rule_of, weekdays_from_text, weekdays_to_text},
    model::{ItemState, OccurrenceStatus, Reminder, Schedule, ScheduledItem},
};
use crate::{
    core::{
        calendar::{Date, local_start_ms},
        error::{AppError, AppResult},
        flow::Flow,
    },
    features::{
        recurrence::logic as recurrence,
        transactions::{
            logic as transaction_logic,
            model::{Transaction, TransactionInput},
            repo as transactions,
        },
    },
};

/// Chỉ tự ghi các kỳ không quá cũ (tránh ghi hàng loạt khi mở app sau nhiều tháng).
pub const AUTO_POST_LOOKBACK_DAYS: i64 = 62;

/// Giờ ghi giao dịch tự động (trưa giờ Việt Nam) để không lệch ngày khi đổi múi giờ.
const AUTO_POST_HOUR_MS: i64 = 12 * 3_600_000;

const SELECT: &str = "
    SELECT id, kind, amount, is_estimate, account_id, category_id, title, note, start_date,
           frequency, interval_n, weekdays, month_day, weekend_rule, end_type, end_date,
           end_count, auto_post, remind_days_before, remind_time, active
    FROM schedules";

fn map_row(row: &Row<'_>) -> rusqlite::Result<Schedule> {
    Ok(Schedule {
        id: row.get(0)?,
        flow: row.get(1)?,
        amount: row.get(2)?,
        is_estimate: row.get(3)?,
        account_id: row.get(4)?,
        category_id: row.get(5)?,
        title: row.get(6)?,
        note: row.get(7)?,
        start_date: row.get(8)?,
        frequency: row.get(9)?,
        interval: row.get(10)?,
        weekdays: weekdays_from_text(row.get::<_, Option<String>>(11)?.as_deref()),
        month_day: row.get(12)?,
        weekend_rule: row.get(13)?,
        end_type: row.get(14)?,
        end_date: row.get(15)?,
        end_count: row.get(16)?,
        auto_post: row.get(17)?,
        remind_days_before: row.get(18)?,
        remind_time: row.get(19)?,
        active: row.get(20)?,
    })
}

pub fn get(conn: &Connection, id: i64) -> AppResult<Schedule> {
    let sql = format!("{SELECT} WHERE id = ?1");
    conn.query_row(&sql, params![id], map_row)
        .optional()?
        .ok_or_else(|| AppError::NotFound(format!("schedule {id}")))
}

/// Mọi lịch, đang chạy trước, theo ngày bắt đầu.
pub fn list(conn: &Connection, include_inactive: bool) -> AppResult<Vec<Schedule>> {
    let sql = format!("{SELECT} WHERE (?1 OR active = 1) ORDER BY active DESC, start_date, id");
    let mut stmt = conn.prepare(&sql)?;
    let rows = stmt.query_map(params![include_inactive], map_row)?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

/// Ví phải tồn tại và chưa lưu trữ; danh mục (nếu có) phải cùng chiều thu/chi.
fn check_references(
    conn: &Connection,
    flow: Flow,
    account_id: i64,
    category_id: Option<i64>,
) -> AppResult<()> {
    let archived: Option<bool> = conn
        .query_row(
            "SELECT archived FROM accounts WHERE id = ?1",
            params![account_id],
            |r| r.get(0),
        )
        .optional()?;
    match archived {
        None => return Err(AppError::NotFound(format!("account {account_id}"))),
        Some(true) => return Err(AppError::InvalidInput("account archived".into())),
        Some(false) => {}
    }
    if let Some(category_id) = category_id {
        let kind: Option<Flow> = conn
            .query_row(
                "SELECT kind FROM categories WHERE id = ?1",
                params![category_id],
                |r| r.get(0),
            )
            .optional()?;
        match kind {
            None => return Err(AppError::NotFound(format!("category {category_id}"))),
            Some(k) if k != flow => return Err(AppError::InvalidInput("category kind".into())),
            Some(_) => {}
        }
    }
    Ok(())
}

pub fn insert(
    conn: &Connection,
    input: &super::model::ScheduleInput,
    clean: &CleanSchedule,
    time: &str,
    now_ms: i64,
) -> AppResult<Schedule> {
    check_references(conn, input.flow, input.account_id, input.category_id)?;
    conn.execute(
        "INSERT INTO schedules
            (kind, amount, is_estimate, account_id, category_id, title, title_key, note,
             start_date, frequency, interval_n, weekdays, month_day, weekend_rule, end_type,
             end_date, end_count, auto_post, remind_days_before, remind_time, active,
             created_at, updated_at)
         VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13, ?14, ?15, ?16, ?17,
                 ?18, ?19, ?20, ?21, ?22, ?22)",
        params![
            input.flow,
            input.amount,
            input.is_estimate,
            input.account_id,
            input.category_id,
            clean.title,
            clean.title_key,
            clean.note,
            clean.start.to_iso(),
            input.frequency,
            input.interval,
            weekdays_to_text(&clean.weekdays),
            input.month_day,
            input.weekend_rule,
            input.end_type,
            clean.end_date.map(Date::to_iso),
            clean.end_count,
            input.auto_post,
            input.remind_days_before,
            time,
            input.active,
            now_ms
        ],
    )?;
    get(conn, conn.last_insert_rowid())
}

pub fn update(
    conn: &Connection,
    id: i64,
    input: &super::model::ScheduleInput,
    clean: &CleanSchedule,
    time: &str,
    now_ms: i64,
) -> AppResult<Schedule> {
    get(conn, id)?; // báo not_found sớm
    check_references(conn, input.flow, input.account_id, input.category_id)?;
    conn.execute(
        "UPDATE schedules SET
            kind = ?2, amount = ?3, is_estimate = ?4, account_id = ?5, category_id = ?6,
            title = ?7, title_key = ?8, note = ?9, start_date = ?10, frequency = ?11,
            interval_n = ?12, weekdays = ?13, month_day = ?14, weekend_rule = ?15,
            end_type = ?16, end_date = ?17, end_count = ?18, auto_post = ?19,
            remind_days_before = ?20, remind_time = ?21, active = ?22, updated_at = ?23
         WHERE id = ?1",
        params![
            id,
            input.flow,
            input.amount,
            input.is_estimate,
            input.account_id,
            input.category_id,
            clean.title,
            clean.title_key,
            clean.note,
            clean.start.to_iso(),
            input.frequency,
            input.interval,
            weekdays_to_text(&clean.weekdays),
            input.month_day,
            input.weekend_rule,
            input.end_type,
            clean.end_date.map(Date::to_iso),
            clean.end_count,
            input.auto_post,
            input.remind_days_before,
            time,
            input.active,
            now_ms
        ],
    )?;
    get(conn, id)
}

pub fn set_active(conn: &Connection, id: i64, active: bool, now_ms: i64) -> AppResult<Schedule> {
    let changed = conn.execute(
        "UPDATE schedules SET active = ?2, updated_at = ?3 WHERE id = ?1",
        params![id, active, now_ms],
    )?;
    if changed == 0 {
        return Err(AppError::NotFound(format!("schedule {id}")));
    }
    get(conn, id)
}

/// Xoá lịch; các kỳ đã lưu tự mất, giao dịch đã ghi vẫn còn.
pub fn delete(conn: &Connection, id: i64) -> AppResult<()> {
    let changed = conn.execute("DELETE FROM schedules WHERE id = ?1", params![id])?;
    if changed == 0 {
        return Err(AppError::NotFound(format!("schedule {id}")));
    }
    Ok(())
}

// ---- Kỳ đã xử lý ----

/// Một dòng ghi đè của một kỳ.
#[derive(Debug, Clone)]
struct Override {
    status: OccurrenceStatus,
    new_date: Option<Date>,
    amount: Option<i64>,
    transaction_id: Option<i64>,
}

fn overrides_of(conn: &Connection, schedule_id: i64) -> AppResult<HashMap<Date, Override>> {
    let mut stmt = conn.prepare(
        "SELECT due_date, status, new_date, amount, transaction_id
         FROM schedule_occurrences WHERE schedule_id = ?1",
    )?;
    let rows = stmt.query_map(params![schedule_id], |r| {
        Ok((
            r.get::<_, String>(0)?,
            r.get::<_, OccurrenceStatus>(1)?,
            r.get::<_, Option<String>>(2)?,
            r.get::<_, Option<i64>>(3)?,
            r.get::<_, Option<i64>>(4)?,
        ))
    })?;
    let mut map = HashMap::new();
    for row in rows {
        let (due, status, new_date, amount, transaction_id) = row?;
        let Some(due) = Date::parse_iso(&due) else {
            continue; // dòng hỏng: bỏ qua thay vì làm sập cả danh sách
        };
        map.insert(
            due,
            Override {
                status,
                new_date: new_date.as_deref().and_then(Date::parse_iso),
                amount,
                transaction_id,
            },
        );
    }
    Ok(map)
}

#[allow(clippy::too_many_arguments)] // mỗi tham số là một cột của dòng ghi đè
fn upsert_override(
    conn: &Connection,
    schedule_id: i64,
    due: Date,
    status: OccurrenceStatus,
    new_date: Option<Date>,
    amount: Option<i64>,
    transaction_id: Option<i64>,
    now_ms: i64,
) -> AppResult<()> {
    conn.execute(
        "INSERT INTO schedule_occurrences
            (schedule_id, due_date, status, new_date, amount, transaction_id, updated_at)
         VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7)
         ON CONFLICT (schedule_id, due_date) DO UPDATE SET
            status = excluded.status, new_date = excluded.new_date, amount = excluded.amount,
            transaction_id = excluded.transaction_id, updated_at = excluded.updated_at",
        params![
            schedule_id,
            due.to_iso(),
            status,
            new_date.map(Date::to_iso),
            amount,
            transaction_id,
            now_ms
        ],
    )?;
    Ok(())
}

/// Các kỳ của một lịch có ngày hiệu lực trong `[from, to]`.
fn items_of(
    conn: &Connection,
    schedule: &Schedule,
    from: Date,
    to: Date,
    include_done: bool,
) -> AppResult<Vec<ScheduledItem>> {
    let rule = rule_of(schedule)?;
    let overrides = overrides_of(conn, schedule.id)?;
    let mut dues: BTreeSet<Date> = recurrence::generate(&rule, from, to).into_iter().collect();
    // Kỳ bị dời từ ngoài cửa sổ vào trong (hoặc từ trong ra ngoài) cũng phải xét
    dues.extend(overrides.keys().copied());

    let mut out = Vec::new();
    for due in dues {
        let ov = overrides.get(&due);
        let date = match ov {
            Some(o) if o.status == OccurrenceStatus::Rescheduled => o.new_date.unwrap_or(due),
            _ => due,
        };
        if date < from || date > to {
            continue;
        }
        // Dòng ghi đè của kỳ mà quy tắc không còn sinh ra (vd sửa lịch) chỉ có nghĩa khi đã xử lý
        let in_rule = recurrence::generate(&rule, due, due).contains(&due);
        let state = match ov.map(|o| o.status) {
            Some(OccurrenceStatus::Paid) => ItemState::Paid,
            Some(OccurrenceStatus::Skipped) => ItemState::Skipped,
            _ if in_rule => ItemState::Pending,
            _ => continue,
        };
        if state != ItemState::Pending && !include_done {
            continue;
        }
        out.push(ScheduledItem {
            schedule_id: schedule.id,
            flow: schedule.flow,
            title: schedule.title.clone(),
            amount: ov.and_then(|o| o.amount).unwrap_or(schedule.amount),
            is_estimate: schedule.is_estimate,
            account_id: schedule.account_id,
            category_id: schedule.category_id,
            due_date: due.to_iso(),
            date: date.to_iso(),
            state,
            transaction_id: ov.and_then(|o| o.transaction_id),
            auto_post: schedule.auto_post,
            remind_days_before: schedule.remind_days_before,
            remind_time: schedule.remind_time.clone(),
        });
    }
    Ok(out)
}

/// Các kỳ của mọi lịch đang chạy có ngày hiệu lực trong `[from, to]`, theo ngày rồi theo mã lịch.
pub fn scheduled_items(
    conn: &Connection,
    from: Date,
    to: Date,
    include_done: bool,
) -> AppResult<Vec<ScheduledItem>> {
    let mut all = Vec::new();
    for schedule in list(conn, false)? {
        all.extend(items_of(conn, &schedule, from, to, include_done)?);
    }
    all.sort_by(|a, b| (&a.date, a.schedule_id).cmp(&(&b.date, b.schedule_id)));
    Ok(all)
}

/// Kỳ phải là kỳ có thật của quy tắc (hoặc đã có dòng ghi đè).
fn require_occurrence(
    conn: &Connection,
    schedule: &Schedule,
    due: Date,
) -> AppResult<Option<Override>> {
    let ov = overrides_of(conn, schedule.id)?.remove(&due);
    if ov.is_none() && !recurrence::generate(&rule_of(schedule)?, due, due).contains(&due) {
        return Err(AppError::InvalidInput("not an occurrence".into()));
    }
    Ok(ov)
}

/// Thanh toán một kỳ: ghi giao dịch thu/chi rồi đánh dấu kỳ đã trả. `amount` thay số của lịch
/// (bắt buộc với lịch ước tính). Trả giao dịch vừa ghi.
pub fn pay(
    conn: &Connection,
    schedule_id: i64,
    due: Date,
    amount: Option<i64>,
    occurred_at: i64,
    now_ms: i64,
) -> AppResult<Transaction> {
    let schedule = get(conn, schedule_id)?;
    let ov = require_occurrence(conn, &schedule, due)?;
    if ov
        .as_ref()
        .is_some_and(|o| o.status == OccurrenceStatus::Paid)
    {
        return Err(AppError::InvalidInput("already paid".into()));
    }
    if schedule.is_estimate && amount.is_none() {
        return Err(AppError::InvalidInput(
            "estimate needs actual amount".into(),
        ));
    }
    let value = amount
        .or(ov.as_ref().and_then(|o| o.amount))
        .unwrap_or(schedule.amount);
    let input = TransactionInput {
        account_id: schedule.account_id,
        category_id: schedule.category_id,
        kind: schedule.flow,
        amount: value,
        title: schedule.title.clone(),
        note: schedule.note.clone(),
        occurred_at,
    };
    let clean = transaction_logic::clean(&input)?;
    let tx = conn.unchecked_transaction()?;
    let created = transactions::insert(&tx, &input, &clean, now_ms)?;
    upsert_override(
        &tx,
        schedule_id,
        due,
        OccurrenceStatus::Paid,
        None,
        Some(value),
        Some(created.id),
        now_ms,
    )?;
    tx.commit()?;
    Ok(created)
}

/// Bỏ qua một kỳ (không ghi giao dịch).
pub fn skip(conn: &Connection, schedule_id: i64, due: Date, now_ms: i64) -> AppResult<()> {
    let schedule = get(conn, schedule_id)?;
    let ov = require_occurrence(conn, &schedule, due)?;
    if ov.is_some_and(|o| o.status == OccurrenceStatus::Paid) {
        return Err(AppError::InvalidInput("already paid".into()));
    }
    upsert_override(
        conn,
        schedule_id,
        due,
        OccurrenceStatus::Skipped,
        None,
        None,
        None,
        now_ms,
    )
}

/// Dời một kỳ sang ngày khác.
pub fn reschedule(
    conn: &Connection,
    schedule_id: i64,
    due: Date,
    new_date: Date,
    now_ms: i64,
) -> AppResult<()> {
    let schedule = get(conn, schedule_id)?;
    let ov = require_occurrence(conn, &schedule, due)?;
    if ov
        .as_ref()
        .is_some_and(|o| o.status == OccurrenceStatus::Paid)
    {
        return Err(AppError::InvalidInput("already paid".into()));
    }
    // Dời ngày không làm mất số tiền đã sửa cho kỳ này
    let amount = ov.and_then(|o| o.amount);
    upsert_override(
        conn,
        schedule_id,
        due,
        OccurrenceStatus::Rescheduled,
        Some(new_date),
        amount,
        None,
        now_ms,
    )
}

/// Sửa số tiền của riêng một kỳ chưa xử lý (không đổi số của cả lịch). Giữ nguyên ngày đã dời.
/// Số trùng với số của lịch thì bỏ ghi đè (kỳ trở lại bình thường nếu cũng chưa dời ngày).
pub fn set_amount(
    conn: &Connection,
    schedule_id: i64,
    due: Date,
    amount: i64,
    now_ms: i64,
) -> AppResult<()> {
    if amount <= 0 {
        return Err(AppError::InvalidInput("amount must be positive".into()));
    }
    let schedule = get(conn, schedule_id)?;
    let ov = require_occurrence(conn, &schedule, due)?;
    if let Some(o) = &ov
        && o.status != OccurrenceStatus::Rescheduled
    {
        return Err(AppError::InvalidInput("occurrence already handled".into()));
    }
    let new_date = ov.and_then(|o| o.new_date);
    if amount == schedule.amount && new_date.is_none() {
        conn.execute(
            "DELETE FROM schedule_occurrences WHERE schedule_id = ?1 AND due_date = ?2",
            params![schedule_id, due.to_iso()],
        )?;
        return Ok(());
    }
    upsert_override(
        conn,
        schedule_id,
        due,
        OccurrenceStatus::Rescheduled,
        new_date,
        Some(amount),
        None,
        now_ms,
    )
}

/// Hoàn tác một kỳ đã xử lý: xoá dòng ghi đè; nếu đã trả thì xoá luôn giao dịch đã ghi.
pub fn undo(conn: &Connection, schedule_id: i64, due: Date) -> AppResult<()> {
    let ov = overrides_of(conn, schedule_id)?
        .remove(&due)
        .ok_or_else(|| AppError::NotFound(format!("occurrence {}", due.to_iso())))?;
    let tx = conn.unchecked_transaction()?;
    if let (OccurrenceStatus::Paid, Some(id)) = (ov.status, ov.transaction_id) {
        // Giao dịch có thể đã bị người dùng xoá trước đó
        let _ = transactions::delete(&tx, id);
    }
    tx.execute(
        "DELETE FROM schedule_occurrences WHERE schedule_id = ?1 AND due_date = ?2",
        params![schedule_id, due.to_iso()],
    )?;
    tx.commit()?;
    Ok(())
}

/// Tự ghi các kỳ đã đến hạn của lịch bật "tự ghi" (không ước tính, chưa xử lý, không quá cũ).
/// Trả số giao dịch đã ghi. Lịch lỗi (ví đã lưu trữ...) bị bỏ qua, không chặn lịch khác.
pub fn auto_post_due(conn: &Connection, today: Date, now_ms: i64) -> AppResult<u32> {
    let from = today.add_days(-AUTO_POST_LOOKBACK_DAYS);
    let mut posted = 0;
    for schedule in list(conn, false)? {
        if !schedule.auto_post || schedule.is_estimate {
            continue;
        }
        let rule = rule_of(&schedule)?;
        let overrides = overrides_of(conn, schedule.id)?;
        for due in recurrence::generate(&rule, from, today) {
            // Chỉ sửa số tiền (chưa dời ngày) vẫn là kỳ chưa xử lý
            let pending = overrides.get(&due).is_none_or(|o| {
                o.status == OccurrenceStatus::Rescheduled && o.new_date.is_none()
            });
            if !pending {
                continue;
            }
            let at = local_start_ms(due) + AUTO_POST_HOUR_MS;
            if pay(conn, schedule.id, due, None, at, now_ms).is_ok() {
                posted += 1;
            }
        }
    }
    Ok(posted)
}

/// Các nhắc nhở cần báo hôm nay: kỳ chưa trả mà hôm nay đã nằm trong khoảng "nhắc trước N ngày"
/// (kể cả đã quá hạn). Kỳ tự ghi không cần nhắc. Sắp theo ngày đến hạn.
pub fn due_reminders(conn: &Connection, today: Date) -> AppResult<Vec<Reminder>> {
    // Xét từ 30 ngày trước để bắt được kỳ quá hạn gần đây, và 30 ngày tới (nhắc trước tối đa 30 ngày)
    let items = scheduled_items(conn, today.add_days(-30), today.add_days(30), false)?;
    let mut out = Vec::new();
    for item in items {
        let Some(date) = Date::parse_iso(&item.date) else {
            continue;
        };
        let days_left = date.to_epoch_days() - today.to_epoch_days();
        if item.state != ItemState::Pending
            || (item.auto_post && !item.is_estimate)
            || days_left > i64::from(item.remind_days_before)
        {
            continue;
        }
        out.push(Reminder {
            schedule_id: item.schedule_id,
            title: item.title,
            flow: item.flow,
            amount: item.amount,
            is_estimate: item.is_estimate,
            due_date: item.due_date,
            date: item.date,
            days_left,
            remind_time: item.remind_time,
        });
    }
    Ok(out)
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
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
}
