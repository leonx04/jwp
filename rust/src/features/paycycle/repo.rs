//! Gom dữ liệu của một kỳ lương từ lịch chi, nợ, ví trả sau và phong bì.

use std::collections::HashMap;

use rusqlite::{Connection, OptionalExtension, params};

use super::{
    envelopes,
    logic::{DEFAULT_LIMIT_PERCENT, IncomeEntry, MIN_SALARY, cycle_from, cycle_start, infer_pay_day, infer_salary, shift_start, totals},
    model::{CycleOverview, EnvelopeSuggestion, Obligation, ObligationSource, PayCycle},
};
use crate::{
    core::{
        calendar::{Date, local_date},
        error::{AppError, AppResult},
        flow::Flow,
    },
    features::{
        credit::repo as credit,
        debts::{plan as debt_plan, repo as debts},
        debts::model::{DebtDirection, DebtStatusFilter, InstallmentState},
        recurrence::model::{EndType, Frequency},
        schedules::{
            model::{ItemState, Schedule},
            repo as schedules,
        },
        settings::repo as settings,
    },
};

/// Khoá cài đặt: ngày nhận lương do người dùng đặt (1–31).
pub const KEY_PAY_DAY: &str = "pay_day";
/// Khoá cài đặt: ngưỡng cảnh báo phần trăm khoản bắt buộc.
pub const KEY_LIMIT: &str = "obligation_limit_percent";

/// Xem tối đa từng này kỳ trước / sau kỳ hiện tại.
const MAX_OFFSET: i32 = 60;
/// Số kỳ đã qua dùng để gợi ý phong bì.
const SUGGEST_CYCLES: i32 = 4;

fn setting_number(conn: &Connection, key: &str, range: std::ops::RangeInclusive<u32>) -> AppResult<Option<u32>> {
    Ok(settings::get(conn, key)?.and_then(|v| v.parse().ok()).filter(|n| range.contains(n)))
}

fn income_history(conn: &Connection) -> AppResult<Vec<IncomeEntry>> {
    let mut stmt = conn.prepare(
        "SELECT occurred_at, amount FROM transactions
         WHERE kind = 'income' AND is_adjustment = 0 ORDER BY occurred_at",
    )?;
    let rows = stmt.query_map([], |r| Ok((r.get::<_, i64>(0)?, r.get::<_, i64>(1)?)))?;
    Ok(rows
        .collect::<Result<Vec<_>, _>>()?
        .into_iter()
        .map(|(at, amount)| IncomeEntry { date: local_date(at), amount })
        .collect())
}

/// Ngày trong tháng của lịch lương: lịch thu hằng tháng đang chạy, đủ lớn để là lương (chọn lịch lớn nhất).
/// "Cuối tháng" (-1) coi là ngày 31, vì kỳ lương tự rút về ngày cuối của tháng ngắn.
fn salary_schedule_day(conn: &Connection) -> AppResult<Option<u32>> {
    let best = schedules::list(conn, false)?
        .into_iter()
        .filter(|s| s.flow == Flow::Income && s.frequency == Frequency::Monthly && s.amount >= MIN_SALARY)
        .max_by_key(|s| s.amount);
    Ok(best.and_then(|s| match s.month_day {
        Some(-1) => Some(31),
        Some(day) => u32::try_from(day).ok().filter(|d| (1..=31).contains(d)),
        None => Date::parse_iso(&s.start_date).map(|d| d.day),
    }))
}

/// Ngày lương đang dùng và cờ "do app suy ra". Thứ tự: người dùng đặt, lịch lương, lịch sử thu, rồi ngày 1.
pub fn pay_day(conn: &Connection) -> AppResult<(u32, bool)> {
    if let Some(day) = setting_number(conn, KEY_PAY_DAY, 1..=31)? {
        return Ok((day, false));
    }
    if let Some(day) = salary_schedule_day(conn)? {
        return Ok((day, true));
    }
    Ok((infer_pay_day(&income_history(conn)?).unwrap_or(1), true))
}

/// Xa nhất khi tìm khoản lương kế tiếp trong lịch.
const PAYDAY_LOOKAHEAD_DAYS: i64 = 62;

/// Ngày nhận lương kế tiếp (sau hôm nay): khoản thu định kỳ đủ lớn để là lương và chưa nhận; không có thì đầu kỳ
/// lương sau. Dùng chung cho "còn được chi hôm nay" và kỳ lương để hai nơi luôn đếm đến cùng một ngày.
pub fn next_payday(conn: &Connection, today: Date) -> AppResult<Date> {
    let horizon = today.add_days(PAYDAY_LOOKAHEAD_DAYS);
    let scheduled = schedules::scheduled_items(conn, today.add_days(1), horizon, false)?
        .into_iter()
        .filter(|i| i.flow == Flow::Income && i.amount >= MIN_SALARY)
        .filter_map(|i| Date::parse_iso(&i.date))
        .min();
    if let Some(date) = scheduled {
        return Ok(date);
    }
    let (day, _) = pay_day(conn)?;
    Ok(shift_start(cycle_start(today, day), day, 1))
}

/// Lịch kết thúc vào ngày nào, nếu biết được.
fn schedule_end(schedule: &Schedule) -> Option<String> {
    if schedule.frequency == Frequency::Once {
        return Some(schedule.start_date.clone());
    }
    match schedule.end_type {
        EndType::Until => schedule.end_date.clone(),
        EndType::Never | EndType::Count => None,
    }
}

fn amount_of_transaction(conn: &Connection, id: i64) -> AppResult<Option<i64>> {
    Ok(conn
        .query_row("SELECT amount FROM transactions WHERE id = ?1", params![id], |r| r.get(0))
        .optional()?)
}

fn schedule_obligations(conn: &Connection, first: Date, last: Date) -> AppResult<Vec<Obligation>> {
    let by_id: HashMap<i64, Schedule> = schedules::list(conn, false)?.into_iter().map(|s| (s.id, s)).collect();
    let mut out = Vec::new();
    for item in schedules::scheduled_items(conn, first, last, true)? {
        if item.flow != Flow::Expense || item.state == ItemState::Skipped {
            continue;
        }
        let paid_amount = match (item.state, item.transaction_id) {
            (ItemState::Paid, Some(id)) => amount_of_transaction(conn, id)?.unwrap_or(item.amount),
            (ItemState::Paid, None) => item.amount,
            _ => 0,
        };
        // Đã trả thì số thật thay cho số dự tính (khoản ước tính trả ít hơn không còn phải để dành thêm)
        let amount = if item.state == ItemState::Paid { paid_amount } else { item.amount };
        out.push(Obligation {
            source: ObligationSource::Schedule,
            ref_id: item.schedule_id,
            title: item.title,
            due_date: Some(item.date),
            amount,
            paid_amount,
            is_estimate: item.is_estimate,
            ends_on: by_id.get(&item.schedule_id).and_then(schedule_end),
        });
    }
    Ok(out)
}

fn debt_obligations(conn: &Connection, first: Date, last: Date, today: Date) -> AppResult<Vec<Obligation>> {
    let inside = |text: &str| Date::parse_iso(text).is_some_and(|d| d >= first && d <= last);
    let mut out = Vec::new();
    for view in debts::list(conn, DebtStatusFilter::All, today)? {
        if view.debt.direction != DebtDirection::Borrowed {
            continue;
        }
        if let Some(plan) = debt_plan::get(conn, view.debt.id, today)? {
            let ends_on = plan.rows.last().map(|r| r.due_date.clone());
            for row in plan.rows.iter().filter(|r| inside(&r.due_date)) {
                let paid = if row.state == InstallmentState::Paid { row.amount } else { 0 };
                out.push(Obligation {
                    source: ObligationSource::Installment,
                    ref_id: view.debt.id,
                    title: format!("{} ({}/{})", view.debt.person_name, row.number, plan.installments),
                    due_date: Some(row.due_date.clone()),
                    amount: row.amount,
                    paid_amount: paid,
                    is_estimate: false,
                    ends_on: ends_on.clone(),
                });
            }
        } else if view.debt.closed_at.is_none()
            && view.outstanding > 0
            && view.debt.due_date.as_deref().is_some_and(inside)
        {
            out.push(Obligation {
                source: ObligationSource::DebtDue,
                ref_id: view.debt.id,
                title: view.debt.person_name.clone(),
                due_date: view.debt.due_date.clone(),
                amount: view.outstanding,
                paid_amount: 0,
                is_estimate: false,
                ends_on: view.debt.due_date.clone(),
            });
        }
    }
    Ok(out)
}

/// Sao kê chỉ biết được cho kỳ đã chốt, nên chỉ tính vào kỳ chứa hạn thanh toán đó.
fn statement_obligations(conn: &Connection, first: Date, last: Date, today: Date) -> AppResult<Vec<Obligation>> {
    let mut out = Vec::new();
    for status in credit::statuses(conn, today)? {
        let inside = status.due_date.as_deref().and_then(Date::parse_iso).is_some_and(|d| d >= first && d <= last);
        if inside && status.statement_amount > 0 {
            out.push(Obligation {
                source: ObligationSource::Statement,
                ref_id: status.account_id,
                title: status.account_name,
                due_date: status.due_date,
                amount: status.statement_amount,
                paid_amount: status.paid_since_close.clamp(0, status.statement_amount),
                is_estimate: false,
                ends_on: None,
            });
        }
    }
    Ok(out)
}

/// Tiền chi trong `[from, to)` của ví tính vào tổng, gom theo danh mục. Bỏ khoản đã tính ở lịch chi, và chi bằng
/// ví trả sau có đặt hạn thanh toán (tiền đó sẽ xuất hiện ở sao kê).
fn free_spending(conn: &Connection, cycle: &PayCycle) -> AppResult<Vec<(Option<i64>, i64)>> {
    let mut stmt = conn.prepare(
        "SELECT t.category_id, SUM(t.amount)
         FROM transactions t JOIN accounts a ON a.id = t.account_id
         WHERE t.kind = 'expense' AND t.is_adjustment = 0 AND a.include_in_total = 1
           AND NOT (a.kind = 'credit' AND a.statement_day IS NOT NULL AND a.due_day IS NOT NULL)
           AND t.occurred_at >= ?1 AND t.occurred_at < ?2
           AND NOT EXISTS(SELECT 1 FROM schedule_occurrences o WHERE o.transaction_id = t.id)
         GROUP BY t.category_id",
    )?;
    let rows = stmt.query_map(params![cycle.from_ms, cycle.to_ms], |r| Ok((r.get(0)?, r.get(1)?)))?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

fn income_in(conn: &Connection, cycle: &PayCycle) -> AppResult<i64> {
    Ok(conn.query_row(
        "SELECT COALESCE(SUM(t.amount), 0) FROM transactions t JOIN accounts a ON a.id = t.account_id
         WHERE t.kind = 'income' AND t.is_adjustment = 0 AND a.include_in_total = 1
           AND t.occurred_at >= ?1 AND t.occurred_at < ?2",
        params![cycle.from_ms, cycle.to_ms],
        |r| r.get(0),
    )?)
}

/// Lương dự kiến: tổng lịch thu rơi vào kỳ, không có lịch thì suy từ lịch sử.
fn expected_income(conn: &Connection, first: Date, last: Date) -> AppResult<i64> {
    let scheduled: i64 = schedules::scheduled_items(conn, first, last, true)?
        .into_iter()
        .filter(|i| i.flow == Flow::Income && i.state != ItemState::Skipped)
        .map(|i| i.amount)
        .sum();
    if scheduled > 0 {
        return Ok(scheduled);
    }
    Ok(infer_salary(&income_history(conn)?).unwrap_or(0))
}

/// Toàn cảnh kỳ cách kỳ hiện tại `offset` kỳ (0 = kỳ này, 1 = kỳ sau, -1 = kỳ trước).
pub fn overview(conn: &Connection, today: Date, offset: i32) -> AppResult<CycleOverview> {
    if !(-MAX_OFFSET..=MAX_OFFSET).contains(&offset) {
        return Err(AppError::InvalidInput("cycle offset".into()));
    }
    let (day, inferred) = pay_day(conn)?;
    let first = shift_start(cycle_start(today, day), day, offset);
    let cycle = cycle_from(first, day);
    let last = Date::parse_iso(&cycle.last_date).ok_or_else(|| AppError::Internal("cycle end".into()))?;

    let mut obligations = schedule_obligations(conn, first, last)?;
    obligations.extend(debt_obligations(conn, first, last, today)?);
    obligations.extend(statement_obligations(conn, first, last, today)?);
    obligations.sort_by(|a, b| a.due_date.cmp(&b.due_date).then(a.ref_id.cmp(&b.ref_id)));

    let spending = free_spending(conn, &cycle)?;
    let mut spent_free: i64 = spending.iter().map(|(_, sum)| sum).sum();
    for envelope in envelopes::list(conn)? {
        let used = envelope.category_id.map_or(0, |c| {
            spending.iter().filter(|(id, _)| *id == Some(c)).map(|(_, sum)| sum).sum()
        });
        spent_free -= used;
        obligations.push(Obligation {
            source: ObligationSource::Envelope,
            ref_id: envelope.id,
            title: envelope.name,
            due_date: None,
            amount: envelope.amount,
            paid_amount: used,
            is_estimate: false,
            ends_on: None,
        });
    }

    let expected = expected_income(conn, first, last)?;
    let received = income_in(conn, &cycle)?;
    let finished = last < today;
    let income_base = if finished { received } else { received.max(expected) };
    let days_left = if finished {
        0
    } else {
        u32::try_from(last.to_epoch_days() - today.max(first).to_epoch_days() + 1).unwrap_or(0)
    };
    let days_until_start = u32::try_from(first.to_epoch_days() - today.to_epoch_days()).unwrap_or(0);
    let limit_percent = setting_number(conn, KEY_LIMIT, 1..=100)?.unwrap_or(DEFAULT_LIMIT_PERCENT);
    let t = totals(&obligations, income_base, spent_free, days_left, limit_percent);

    Ok(CycleOverview {
        cycle,
        pay_day: day,
        pay_day_inferred: inferred,
        expected_income: expected,
        received_income: received,
        income_base,
        obligations,
        committed: t.committed,
        committed_paid: t.committed_paid,
        committed_percent: t.committed_percent,
        limit_percent,
        over_limit: t.over_limit,
        spent_free,
        free_left: t.free_left,
        days_left,
        days_until_start,
        per_day: t.per_day,
    })
}

pub fn envelope_suggestions(conn: &Connection, today: Date) -> AppResult<Vec<EnvelopeSuggestion>> {
    let (day, _) = pay_day(conn)?;
    let current = cycle_start(today, day);
    // Mốc đầu của các kỳ đã qua và cả kỳ đang chạy
    let boundaries: Vec<Date> = (-SUGGEST_CYCLES..=1).map(|o| shift_start(current, day, o)).collect();
    envelopes::suggest(conn, &boundaries)
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::{
        core::{calendar::local_start_ms, db::open_in_memory, weekend::WeekendRule},
        features::{
            categories::repo as categories,
            paycycle::model::EnvelopeInput,
            schedules::{logic::clean as clean_schedule, model::ScheduleInput},
            transactions::{logic::clean, model::TransactionInput, repo as transactions},
        },
    };

    fn d(m: u32, day: u32) -> Date {
        Date { year: 2026, month: m, day }
    }

    const TODAY: Date = Date { year: 2026, month: 11, day: 28 };

    fn setup() -> (Connection, i64) {
        let conn = open_in_memory().unwrap();
        conn.execute("INSERT INTO accounts (name, kind, created_at, updated_at) VALUES ('A', 'cash', 1, 1)", []).unwrap();
        let mom = categories::insert(&conn, "Gửi Mẹ", Flow::Expense, None, None, 1).unwrap().id;
        (conn, mom)
    }

    fn add(conn: &Connection, kind: Flow, amount: i64, category: Option<i64>, date: Date) -> i64 {
        let input = TransactionInput {
            account_id: 1,
            category_id: category,
            kind,
            amount,
            title: "x".into(),
            note: None,
            occurred_at: local_start_ms(date) + 3_600_000 * 9,
        };
        let c = clean(&input).unwrap();
        transactions::insert(conn, &input, &c, 1).unwrap().id
    }

    fn bill(conn: &Connection, amount: i64, start: &str, frequency: Frequency) -> i64 {
        let input = ScheduleInput {
            flow: Flow::Expense,
            amount,
            is_estimate: false,
            account_id: 1,
            category_id: None,
            title: "Hoá đơn".into(),
            note: None,
            start_date: start.into(),
            frequency,
            interval: 1,
            weekdays: vec![],
            month_day: None,
            weekend_rule: WeekendRule::None,
            end_type: EndType::Never,
            end_date: None,
            end_count: None,
            auto_post: false,
            remind_days_before: 1,
            remind_time: "09:00".into(),
            active: true,
        };
        let (c, time) = clean_schedule(&input).unwrap();
        schedules::insert(conn, &input, &c, &time, 1).unwrap().id
    }

    fn salaries(conn: &Connection) {
        for month in 8..=11 {
            add(conn, Flow::Income, 8_000_000, None, d(month, 17));
        }
    }

    #[test]
    fn pay_day_is_inferred_until_the_user_sets_it() {
        let (conn, _) = setup();
        assert_eq!(pay_day(&conn).unwrap(), (1, true));
        salaries(&conn);
        assert_eq!(pay_day(&conn).unwrap(), (17, true));
        settings::set(&conn, KEY_PAY_DAY, "5", 1).unwrap();
        assert_eq!(pay_day(&conn).unwrap(), (5, false));
        settings::set(&conn, KEY_PAY_DAY, "99", 1).unwrap(); // giá trị hỏng thì bỏ qua
        assert_eq!(pay_day(&conn).unwrap(), (17, true));
    }

    fn salary_schedule(conn: &Connection, start: &str, month_day: Option<i32>, amount: i64) {
        let input = ScheduleInput {
            flow: Flow::Income,
            amount,
            is_estimate: false,
            account_id: 1,
            category_id: None,
            title: "Lương".into(),
            note: None,
            start_date: start.into(),
            frequency: Frequency::Monthly,
            interval: 1,
            weekdays: vec![],
            month_day,
            weekend_rule: WeekendRule::None,
            end_type: EndType::Never,
            end_date: None,
            end_count: None,
            auto_post: false,
            remind_days_before: 1,
            remind_time: "09:00".into(),
            active: true,
        };
        let (c, time) = clean_schedule(&input).unwrap();
        schedules::insert(conn, &input, &c, &time, 1).unwrap();
    }

    #[test]
    fn pay_day_prefers_the_salary_schedule_over_history() {
        let (conn, _) = setup();
        salaries(&conn); // lịch sử nói ngày 17
        salary_schedule(&conn, "2026-11-18", None, 8_657_000);
        assert_eq!(pay_day(&conn).unwrap(), (18, true));
        settings::set(&conn, KEY_PAY_DAY, "5", 1).unwrap(); // người dùng đặt thì thắng
        assert_eq!(pay_day(&conn).unwrap(), (5, false));
    }

    #[test]
    fn small_or_end_of_month_schedules_are_handled() {
        let (conn, _) = setup();
        salary_schedule(&conn, "2026-11-03", None, 200_000); // quá nhỏ để là lương
        assert_eq!(pay_day(&conn).unwrap(), (1, true));
        salary_schedule(&conn, "2026-11-30", Some(-1), 9_000_000); // cuối tháng
        assert_eq!(pay_day(&conn).unwrap(), (31, true));
    }

    #[test]
    fn next_payday_uses_salary_schedule_then_falls_back_to_next_cycle() {
        let (conn, _) = setup();
        salaries(&conn); // ngày 17, chưa có lịch lương
        assert_eq!(next_payday(&conn, TODAY).unwrap(), d(12, 17));
        salary_schedule(&conn, "2026-12-19", None, 8_000_000);
        assert_eq!(next_payday(&conn, TODAY).unwrap(), d(12, 19));
    }

    #[test]
    fn upcoming_cycle_reports_days_until_it_starts() {
        let (conn, _) = setup();
        salaries(&conn);
        assert_eq!(overview(&conn, TODAY, 0).unwrap().days_until_start, 0);
        let next = overview(&conn, TODAY, 1).unwrap(); // bắt đầu 17/12, hôm nay 28/11
        assert_eq!(next.days_until_start, 19);
        assert_eq!(overview(&conn, TODAY, -1).unwrap().days_until_start, 0);
    }

    #[test]
    fn envelopes_absorb_their_category_and_nothing_is_counted_twice() {
        let (conn, mom) = setup();
        salaries(&conn);
        bill(&conn, 600_000, "2026-12-01", Frequency::Monthly);
        envelopes::create(&conn, &EnvelopeInput { name: "Gửi mẹ".into(), amount: 2_000_000, category_id: Some(mom) }, 1).unwrap();
        add(&conn, Flow::Expense, 1_500_000, Some(mom), d(11, 20)); // chi từ phong bì
        add(&conn, Flow::Expense, 300_000, None, d(11, 21)); // tiêu tự do
        add(&conn, Flow::Expense, 999_000, None, d(11, 10)); // kỳ trước

        let o = overview(&conn, TODAY, 0).unwrap();
        assert_eq!((o.cycle.start_date.as_str(), o.cycle.last_date.as_str()), ("2026-11-17", "2026-12-16"));
        assert_eq!((o.received_income, o.expected_income, o.income_base), (8_000_000, 8_000_000, 8_000_000));
        assert_eq!(o.committed, 2_600_000);
        assert_eq!(o.committed_paid, 1_500_000);
        assert_eq!(o.spent_free, 300_000);
        assert_eq!(o.free_left, 8_000_000 - 2_600_000 - 300_000);
        assert_eq!((o.days_left, o.per_day), (19, o.free_left / 19));
        assert_eq!(o.committed_percent, Some(32));
        assert!(!o.over_limit);
    }

    #[test]
    fn paying_a_bill_moves_it_to_paid_without_counting_as_free_spending() {
        let (conn, _) = setup();
        salaries(&conn);
        let id = bill(&conn, 600_000, "2026-11-20", Frequency::Once);
        schedules::pay(&conn, id, d(11, 20), Some(550_000), local_start_ms(d(11, 20)) + 1, 1).unwrap();
        let o = overview(&conn, TODAY, 0).unwrap();
        assert_eq!((o.committed, o.committed_paid, o.spent_free), (550_000, 550_000, 0));
        assert_eq!(o.obligations[0].ends_on.as_deref(), Some("2026-11-20"));
    }

    #[test]
    fn past_cycle_uses_what_was_really_received_and_future_uses_expected() {
        let (conn, _) = setup();
        salaries(&conn);
        let past = overview(&conn, TODAY, -1).unwrap();
        assert_eq!((past.income_base, past.days_left, past.per_day), (8_000_000, 0, 0));
        let next = overview(&conn, TODAY, 1).unwrap();
        assert_eq!((next.received_income, next.income_base), (0, 8_000_000));
        assert_eq!(next.cycle.start_date, "2026-12-17");
        assert!(overview(&conn, TODAY, 1000).is_err());
    }

    #[test]
    fn no_envelope_suggestion_for_what_a_scheduled_bill_already_covers() {
        let (conn, _) = setup();
        salaries(&conn);
        let later = categories::insert(&conn, "Spaylater", Flow::Expense, None, None, 1).unwrap().id;
        for month in 9..=11 {
            add(&conn, Flow::Expense, 1_700_000, Some(later), d(month, 18));
        }
        assert_eq!(envelope_suggestions(&conn, TODAY).unwrap().len(), 1);
        let id = bill(&conn, 2_000_000, "2026-12-02", Frequency::Once);
        conn.execute("UPDATE schedules SET title_key = 'spaylater thang 11' WHERE id = ?1", [id]).unwrap();
        assert!(envelope_suggestions(&conn, TODAY).unwrap().is_empty());
        // chỉ khớp nguyên cụm từ
        conn.execute("UPDATE schedules SET title_key = 'spaylaters' WHERE id = ?1", [id]).unwrap();
        assert_eq!(envelope_suggestions(&conn, TODAY).unwrap().len(), 1);
    }

    #[test]
    fn suggests_envelopes_for_big_categories_seen_in_several_cycles() {
        let (conn, mom) = setup();
        salaries(&conn);
        for month in 9..=11 {
            add(&conn, Flow::Expense, 2_500_000, Some(mom), d(month, 18));
        }
        let got = envelope_suggestions(&conn, TODAY).unwrap();
        assert_eq!(got.len(), 1);
        assert_eq!((got[0].category_id, got[0].amount, got[0].cycles), (mom, 2_500_000, 3));
        envelopes::create(&conn, &EnvelopeInput { name: "Gửi mẹ".into(), amount: 1, category_id: Some(mom) }, 1).unwrap();
        assert!(envelope_suggestions(&conn, TODAY).unwrap().is_empty());
        // một danh mục không vào được hai phong bì
        assert!(envelopes::create(&conn, &EnvelopeInput { name: "Nữa".into(), amount: 1, category_id: Some(mom) }, 1).is_err());
    }
}
