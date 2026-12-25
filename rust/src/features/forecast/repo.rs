//! Tính dự báo từ số dư hiện tại và các kỳ chưa thanh toán.

use std::collections::BTreeMap;

use rusqlite::{Connection, params};

use super::model::{CashflowForecast, DayForecast, SafeToSpend};
use crate::{
    core::{
        calendar::{Date, local_start_ms},
        error::AppResult,
        flow::Flow,
    },
    features::{
        accounts::{logic as account_logic, repo as accounts},
        paycycle::repo as paycycle,
        schedules::{
            model::ScheduledItem,
            repo::{self as schedules, AUTO_POST_LOOKBACK_DAYS},
        },
    },
};

/// Số ngày dự báo tối đa.
pub const MAX_FORECAST_DAYS: u32 = 366;

/// Xa nhất khi tìm khoản thu định kỳ kế tiếp.
const INCOME_LOOKAHEAD_DAYS: i64 = 62;

fn item_date(item: &ScheduledItem) -> Option<Date> {
    Date::parse_iso(&item.date)
}

/// Tổng số dư các ví tính vào tổng.
fn start_balance(conn: &Connection) -> AppResult<i64> {
    account_logic::total_balance(&accounts::list(conn, false)?)
}

/// Dòng tiền `days` ngày kể từ `today`. Kỳ quá hạn chưa trả được tính vào hôm nay.
pub fn cashflow(conn: &Connection, today: Date, days: u32) -> AppResult<CashflowForecast> {
    let days = days.clamp(1, MAX_FORECAST_DAYS);
    let last = today.add_days(i64::from(days) - 1);
    let start = start_balance(conn)?;

    // Gom thu/chi theo ngày; quá hạn dồn về hôm nay
    let mut by_day: BTreeMap<Date, (i64, i64)> = BTreeMap::new();
    let from = today.add_days(-AUTO_POST_LOOKBACK_DAYS);
    for item in schedules::scheduled_items(conn, from, last, false)? {
        let Some(date) = item_date(&item) else {
            continue;
        };
        let slot = by_day.entry(date.max(today)).or_insert((0, 0));
        match item.flow {
            Flow::Income => slot.0 += item.amount,
            Flow::Expense => slot.1 += item.amount,
        }
    }

    let mut balance = start;
    let mut out = Vec::new();
    let mut lowest = start;
    let mut first_negative = None;
    for offset in 0..i64::from(days) {
        let date = today.add_days(offset);
        let (inflow, outflow) = by_day.get(&date).copied().unwrap_or((0, 0));
        balance = balance.saturating_add(inflow).saturating_sub(outflow);
        lowest = lowest.min(balance);
        if balance < 0 && first_negative.is_none() {
            first_negative = Some(date.to_iso());
        }
        out.push(DayForecast {
            date: date.to_iso(),
            inflow,
            outflow,
            balance,
        });
    }
    Ok(CashflowForecast {
        start_balance: start,
        days: out,
        lowest_balance: lowest,
        first_negative_date: first_negative,
    })
}

/// Chi trong một ngày (không tính điều chỉnh số dư, chỉ ví tính vào tổng).
fn spent_on(conn: &Connection, day: Date) -> AppResult<i64> {
    let from = local_start_ms(day);
    let to = local_start_ms(day.add_days(1));
    Ok(conn.query_row(
        "SELECT COALESCE(SUM(t.amount), 0)
         FROM transactions t JOIN accounts a ON a.id = t.account_id
         WHERE t.kind = 'expense' AND t.is_adjustment = 0 AND a.include_in_total = 1
           AND t.occurred_at >= ?1 AND t.occurred_at < ?2",
        params![from, to],
        |r| r.get(0),
    )?)
}

/// Số còn được chi hôm nay: (số dư − chi định kỳ sắp tới) chia đều cho số ngày tới kỳ thu nhập kế tiếp.
pub fn safe_to_spend(conn: &Connection, today: Date) -> AppResult<SafeToSpend> {
    let balance = start_balance(conn)?;
    let horizon = today.add_days(INCOME_LOOKAHEAD_DAYS);
    let from = today.add_days(-AUTO_POST_LOOKBACK_DAYS);
    let items = schedules::scheduled_items(conn, from, horizon, false)?;

    // Mốc: ngày lương kế tiếp (cùng cách tính với kỳ lương); không có thì đầu kỳ lương sau
    let until = paycycle::next_payday(conn, today)?;
    let days = (until.to_epoch_days() - today.to_epoch_days()).max(1);

    let reserved: i64 = items
        .iter()
        .filter(|i| i.flow == Flow::Expense)
        .filter(|i| item_date(i).is_some_and(|d| d < until))
        .map(|i| i.amount)
        .sum();
    let available = balance.saturating_sub(reserved);
    let per_day = if available > 0 { available / days } else { 0 };
    let spent_today = spent_on(conn, today)?;
    Ok(SafeToSpend {
        balance,
        reserved,
        available,
        until_date: until.to_iso(),
        days: u32::try_from(days).unwrap_or(1),
        per_day,
        spent_today,
        remaining_today: per_day - spent_today,
    })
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

    fn setup(initial: i64) -> Connection {
        let conn = open_in_memory().unwrap();
        conn.execute(
            "INSERT INTO accounts (name, kind, initial_balance, created_at, updated_at)
             VALUES ('A', 'cash', ?1, 1, 1)",
            params![initial],
        )
        .unwrap();
        conn
    }

    fn schedule(conn: &Connection, flow: Flow, amount: i64, start: &str, frequency: Frequency) {
        let input = ScheduleInput {
            flow,
            amount,
            is_estimate: false,
            account_id: 1,
            category_id: None,
            title: "x".into(),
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
        let (c, time) = clean(&input).unwrap();
        schedules::insert(conn, &input, &c, &time, 1).unwrap();
    }

    #[test]
    fn cashflow_walks_days_and_flags_first_negative() {
        let conn = setup(1_000);
        schedule(&conn, Flow::Expense, 700, "2026-11-12", Frequency::Once);
        schedule(&conn, Flow::Expense, 700, "2026-11-14", Frequency::Once);
        schedule(&conn, Flow::Income, 5_000, "2026-11-20", Frequency::Once);
        let f = cashflow(&conn, d(2026, 11, 10), 14).unwrap();
        assert_eq!(f.start_balance, 1_000);
        assert_eq!(f.days.len(), 14);
        let on = |date: &str| f.days.iter().find(|x| x.date == date).unwrap().balance;
        assert_eq!(on("2026-11-11"), 1_000);
        assert_eq!(on("2026-11-12"), 300);
        assert_eq!(on("2026-11-14"), -400);
        assert_eq!(on("2026-11-20"), 4_600);
        assert_eq!(f.lowest_balance, -400);
        assert_eq!(f.first_negative_date.as_deref(), Some("2026-11-14"));
    }

    #[test]
    fn overdue_items_land_on_today_and_done_items_are_ignored() {
        let conn = setup(1_000);
        schedule(&conn, Flow::Expense, 300, "2026-11-05", Frequency::Once); // quá hạn
        let f = cashflow(&conn, d(2026, 11, 10), 3).unwrap();
        assert_eq!(f.days[0].outflow, 300);
        assert_eq!(f.days[0].balance, 700);

        let s = schedules::list(&conn, false).unwrap()[0].id;
        schedules::skip(&conn, s, d(2026, 11, 5), 1).unwrap();
        let after = cashflow(&conn, d(2026, 11, 10), 3).unwrap();
        assert_eq!(after.days[0].balance, 1_000);
    }

    #[test]
    fn cashflow_without_schedules_is_flat_and_days_are_clamped() {
        let conn = setup(500);
        let f = cashflow(&conn, d(2026, 11, 10), 5).unwrap();
        assert!(f.days.iter().all(|x| x.balance == 500));
        assert_eq!(f.first_negative_date, None);
        assert_eq!(cashflow(&conn, d(2026, 11, 10), 0).unwrap().days.len(), 1);
        assert_eq!(
            cashflow(&conn, d(2026, 11, 10), 100_000)
                .unwrap()
                .days
                .len(),
            MAX_FORECAST_DAYS as usize
        );
    }

    #[test]
    fn safe_to_spend_divides_free_money_until_next_income() {
        let conn = setup(3_000_000);
        // lương ngày 25, tiền nhà 1tr ngày 15 (trước lương), tiền điện ngày 28 (sau lương: không giữ lại)
        schedule(
            &conn,
            Flow::Income,
            15_000_000,
            "2026-11-25",
            Frequency::Once,
        );
        schedule(
            &conn,
            Flow::Expense,
            1_000_000,
            "2026-11-15",
            Frequency::Once,
        );
        schedule(&conn, Flow::Expense, 500_000, "2026-11-28", Frequency::Once);
        let s = safe_to_spend(&conn, d(2026, 11, 10)).unwrap();
        assert_eq!(s.until_date, "2026-11-25");
        assert_eq!(s.days, 15);
        assert_eq!(s.reserved, 1_000_000);
        assert_eq!(s.available, 2_000_000);
        assert_eq!(s.per_day, 133_333);
        assert_eq!(s.spent_today, 0);
        assert_eq!(s.remaining_today, 133_333);
    }

    #[test]
    fn safe_to_spend_without_income_uses_next_month_start_and_counts_today_spending() {
        let conn = setup(3_000_000);
        conn.execute(
            "INSERT INTO transactions (account_id, kind, amount, occurred_at, created_at, updated_at)
             VALUES (1, 'expense', 50000, ?1, 1, 1)",
            params![local_start_ms(d(2026, 11, 10)) + 3_600_000 * 9],
        )
        .unwrap();
        let s = safe_to_spend(&conn, d(2026, 11, 10)).unwrap();
        assert_eq!(s.until_date, "2026-12-01");
        assert_eq!(s.days, 21);
        assert_eq!(s.balance, 2_950_000);
        assert_eq!(s.spent_today, 50_000);
        assert_eq!(s.remaining_today, s.per_day - 50_000);
    }

    #[test]
    fn safe_to_spend_is_zero_when_obligations_exceed_balance() {
        let conn = setup(100_000);
        schedule(
            &conn,
            Flow::Expense,
            5_000_000,
            "2026-11-12",
            Frequency::Once,
        );
        let s = safe_to_spend(&conn, d(2026, 11, 10)).unwrap();
        assert!(s.available < 0);
        assert_eq!(s.per_day, 0);
        assert_eq!(s.remaining_today, 0);
    }

    #[test]
    fn overdue_expense_is_reserved() {
        let conn = setup(1_000_000);
        schedule(&conn, Flow::Expense, 400_000, "2026-11-05", Frequency::Once);
        let s = safe_to_spend(&conn, d(2026, 11, 10)).unwrap();
        assert_eq!(s.reserved, 400_000);
    }

    #[test]
    fn last_day_of_period_still_has_one_day() {
        let conn = setup(1_000);
        schedule(&conn, Flow::Income, 8_000_000, "2026-11-11", Frequency::Once);
        let s = safe_to_spend(&conn, d(2026, 11, 10)).unwrap();
        assert_eq!(s.days, 1);
    }

    #[test]
    fn small_income_is_not_a_payday() {
        let conn = setup(1_000);
        schedule(&conn, Flow::Income, 50_000, "2026-11-11", Frequency::Once);
        let s = safe_to_spend(&conn, d(2026, 11, 10)).unwrap();
        assert_eq!(s.until_date, "2026-12-01");
    }

    #[test]
    fn payday_follows_the_salary_schedule_day() {
        let conn = setup(1_000);
        schedule(&conn, Flow::Income, 8_657_000, "2026-11-18", Frequency::Monthly);
        let s = safe_to_spend(&conn, d(2026, 12, 23)).unwrap();
        assert_eq!(s.until_date, "2027-01-18");
        assert_eq!(s.days, 26);
        // kỳ lương cũng chia theo ngày 18 nên cùng đếm đến 18/01
        let o = crate::features::paycycle::repo::overview(&conn, d(2026, 12, 23), 0).unwrap();
        assert_eq!((o.pay_day, o.cycle.last_date.as_str()), (18, "2027-01-17"));
        assert_eq!(o.days_left, s.days);
    }
}
