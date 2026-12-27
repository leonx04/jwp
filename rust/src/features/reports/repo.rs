//! Truy vấn và dựng báo cáo từ dữ liệu giao dịch.

use std::collections::BTreeSet;

use rusqlite::{Connection, params};

use super::{
    logic::{
        DailySpend, HEALTH_MONTHS, biggest_day, health_snapshot, busiest_weekday, longest_no_spend_streak, percent_change,
        savings_rate,
    },
    model::{HealthSnapshot, MonthReport, Sankey, TitleTotal, Wrapped},
};
use crate::features::accounts::{logic as account_logic, repo as accounts};
use crate::features::paycycle::logic::shift_start;
use crate::{
    core::{
        calendar::{Date, VN_OFFSET_MS, local_date, local_start_ms},
        error::{AppError, AppResult},
        flow::Flow,
    },
    features::stats::repo as stats,
};

/// Số danh mục / khoản chi lớn hiện trong báo cáo tháng.
const REPORT_TOP: u32 = 5;

/// Khoảng thời gian tối đa của một bản tổng kết (10 năm).
const MAX_SPAN_MS: i64 = 3_660 * 86_400_000;

const MS_PER_DAY: i64 = 86_400_000;

/// Tổng thu, tổng chi và số giao dịch trong `[from, to)`.
fn totals(conn: &Connection, from: i64, to: i64) -> AppResult<(i64, i64, i64)> {
    Ok(conn.query_row(
        "SELECT COALESCE(SUM(CASE WHEN t.kind = 'income' THEN t.amount END), 0),
                COALESCE(SUM(CASE WHEN t.kind = 'expense' THEN t.amount END), 0),
                COUNT(*)
         FROM transactions t
         JOIN accounts a ON a.id = t.account_id
         WHERE t.occurred_at >= ?1 AND t.occurred_at < ?2
           AND t.is_adjustment = 0 AND a.include_in_total = 1",
        params![from, to],
        |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?)),
    )?)
}

/// Tóm tắt sức khoẻ tài chính từ các tháng đã trọn vẹn gần đây và số dư hiện có.
pub fn health(conn: &Connection, now_ms: i64) -> AppResult<HealthSnapshot> {
    let months = stats::monthly_series(conn, now_ms, u32::try_from(HEALTH_MONTHS + 1).unwrap_or(4))?;
    let balance = account_logic::total_balance(&accounts::list(conn, false)?)?;
    Ok(health_snapshot(&months, balance))
}

/// Số ngày tối đa của biểu đồ chi gần đây.
const MAX_RECENT_DAYS: u32 = 31;

/// Chi mỗi ngày của `days` ngày gần nhất (kết thúc ở hôm nay, giờ Việt Nam), cũ nhất trước; ngày không chi là 0.
pub fn recent_daily_expense(conn: &Connection, now_ms: i64, days: u32) -> AppResult<Vec<i64>> {
    let days = days.clamp(1, MAX_RECENT_DAYS) as i64;
    let today = (now_ms + VN_OFFSET_MS).div_euclid(MS_PER_DAY);
    let first = today - days + 1;
    let from = first * MS_PER_DAY - VN_OFFSET_MS;
    let to = (today + 1) * MS_PER_DAY - VN_OFFSET_MS;
    let mut out = vec![0_i64; days as usize];
    for spend in daily_expense(conn, from, to)? {
        if let Some(slot) = usize::try_from(spend.day - first).ok().and_then(|i| out.get_mut(i)) {
            *slot = spend.expense;
        }
    }
    Ok(out)
}

/// Tổng chi theo ngày (giờ Việt Nam) trong `[from, to)`, ngày cũ trước.
fn daily_expense(conn: &Connection, from: i64, to: i64) -> AppResult<Vec<DailySpend>> {
    let mut stmt = conn.prepare(
        "SELECT (t.occurred_at + ?3) / 86400000 AS day, SUM(t.amount)
         FROM transactions t
         JOIN accounts a ON a.id = t.account_id
         WHERE t.kind = 'expense' AND t.occurred_at >= ?1 AND t.occurred_at < ?2
           AND t.is_adjustment = 0 AND a.include_in_total = 1
         GROUP BY day
         ORDER BY day",
    )?;
    let rows = stmt.query_map(params![from, to, VN_OFFSET_MS], |r| {
        Ok(DailySpend {
            day: r.get(0)?,
            expense: r.get(1)?,
        })
    })?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

/// Tiêu đề chi hay gặp nhất (nhiều lần nhất, hoà thì nhiều tiền hơn).
fn top_title(conn: &Connection, from: i64, to: i64) -> AppResult<Option<TitleTotal>> {
    let mut stmt = conn.prepare(
        "SELECT MIN(t.title), COUNT(*) AS n, SUM(t.amount) AS total
         FROM transactions t
         JOIN accounts a ON a.id = t.account_id
         WHERE t.kind = 'expense' AND t.title <> '' AND t.occurred_at >= ?1 AND t.occurred_at < ?2
           AND t.is_adjustment = 0 AND a.include_in_total = 1
         GROUP BY t.title_key
         ORDER BY n DESC, total DESC, t.title_key
         LIMIT 1",
    )?;
    let mut rows = stmt.query_map(params![from, to], |r| {
        Ok(TitleTotal {
            title: r.get(0)?,
            count: r.get(1)?,
            amount: r.get(2)?,
        })
    })?;
    Ok(rows.next().transpose()?)
}

fn invalid(what: &str) -> AppError {
    AppError::InvalidInput(what.to_owned())
}

/// Báo cáo một tháng (giờ Việt Nam). `start_day = 1` là tháng lịch; khác 1 là kỳ lương bắt đầu ngày đó của
/// `year`-`month`. `now_ms` để biết kỳ có đang diễn ra không.
pub fn month_report(conn: &Connection, year: i32, month: u32, start_day: u32, now_ms: i64) -> AppResult<MonthReport> {
    if !(1..=12).contains(&month) || !(1970..=2200).contains(&year) || !(1..=31).contains(&start_day) {
        return Err(invalid("month"));
    }
    let first = Date::clamped(year, month, start_day);
    let next = shift_start(first, start_day, 1);
    let from = local_start_ms(first);
    let to = local_start_ms(next);
    let (income, expense, count) = totals(conn, from, to)?;
    let previous_from = local_start_ms(shift_start(first, start_day, -1));
    let (_, previous_expense, _) = totals(conn, previous_from, from)?;

    let daily = daily_expense(conn, from, to)?;
    let today = local_date(now_ms);
    let elapsed = if (from..to).contains(&now_ms) {
        today.to_epoch_days() - first.to_epoch_days() + 1
    } else {
        next.to_epoch_days() - first.to_epoch_days()
    };
    let daily_average = (expense + elapsed / 2) / elapsed.max(1);

    Ok(MonthReport {
        year,
        month,
        income,
        expense,
        balance: income - expense,
        savings_rate: savings_rate(income, expense),
        previous_expense,
        expense_change_percent: percent_change(previous_expense, expense),
        daily_average,
        spend_days: i64::try_from(daily.len()).unwrap_or(i64::MAX),
        biggest_day: biggest_day(&daily),
        top_categories: stats::category_breakdown(conn, from, to, Flow::Expense)?
            .into_iter()
            .take(usize::try_from(REPORT_TOP).unwrap_or(5))
            .collect(),
        big_expenses: stats::top_transactions(conn, from, to, Flow::Expense, REPORT_TOP)?,
        transaction_count: count,
    })
}

/// Dòng chảy đồng lương trong `[from, to)`.
pub fn sankey(conn: &Connection, from: i64, to: i64) -> AppResult<Sankey> {
    check_range(from, to)?;
    let income = stats::category_breakdown(conn, from, to, Flow::Income)?;
    let expense = stats::category_breakdown(conn, from, to, Flow::Expense)?;
    Ok(super::logic::build_sankey(&income, &expense))
}

fn check_range(from: i64, to: i64) -> AppResult<()> {
    if from >= to || to - from > MAX_SPAN_MS {
        return Err(invalid("range"));
    }
    Ok(())
}

/// Tổng kết `[from, to)`. Chuỗi ngày không chi chỉ tính đến hôm nay (ngày chưa tới không phải "không chi").
pub fn wrapped(conn: &Connection, from: i64, to: i64, now_ms: i64) -> AppResult<Wrapped> {
    check_range(from, to)?;
    let (income, expense, count) = totals(conn, from, to)?;
    let daily = daily_expense(conn, from, to)?;

    let first_day = (from + VN_OFFSET_MS).div_euclid(MS_PER_DAY);
    let last_period_day = (to - 1 + VN_OFFSET_MS).div_euclid(MS_PER_DAY);
    let today = (now_ms + VN_OFFSET_MS).div_euclid(MS_PER_DAY);
    let last_day = last_period_day.min(today);
    let spend_days: BTreeSet<i64> = daily.iter().filter(|d| d.expense > 0).map(|d| d.day).collect();
    let elapsed = (last_day - first_day + 1).max(1);

    Ok(Wrapped {
        from,
        to,
        income,
        expense,
        net: income - expense,
        savings_rate: savings_rate(income, expense),
        transaction_count: count,
        spend_days: i64::try_from(spend_days.len()).unwrap_or(i64::MAX),
        daily_average: (expense + elapsed / 2) / elapsed,
        top_category: stats::category_breakdown(conn, from, to, Flow::Expense)?
            .into_iter()
            .next(),
        biggest_expense: stats::top_transactions(conn, from, to, Flow::Expense, 1)?
            .into_iter()
            .next(),
        biggest_day: biggest_day(&daily),
        busiest_weekday: busiest_weekday(&daily),
        longest_no_spend_streak: longest_no_spend_streak(&spend_days, first_day, last_day),
        top_title: top_title(conn, from, to)?,
    })
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::core::db::open_in_memory;

    fn ms(y: i32, m: u32, d: u32) -> i64 {
        local_start_ms(Date { year: y, month: m, day: d }) + 3_600_000 * 9
    }

    fn setup() -> Connection {
        let conn = open_in_memory().unwrap();
        conn.execute("INSERT INTO accounts (name, kind, created_at, updated_at) VALUES ('A', 'cash', 1, 1)", [])
            .unwrap();
        conn.execute(
            "INSERT INTO accounts (name, kind, include_in_total, created_at, updated_at) VALUES ('Ẩn', 'cash', 0, 1, 1)",
            [],
        )
        .unwrap();
        conn
    }

    fn add(conn: &Connection, account: i64, cat: Option<i64>, kind: &str, amount: i64, at: i64, title: &str) {
        conn.execute(
            "INSERT INTO transactions (account_id, category_id, kind, amount, occurred_at, title, title_key, created_at, updated_at)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, lower(?6), 1, 1)",
            params![account, cat, kind, amount, at, title],
        )
        .unwrap();
    }

    #[test]
    fn month_report_totals_comparison_and_ranking() {
        let conn = setup();
        add(&conn, 1, Some(1), "income", 10_000, ms(2026, 10, 1), "");
        add(&conn, 1, Some(2), "expense", 1_000, ms(2026, 10, 5), "");
        add(&conn, 1, Some(1), "income", 12_000, ms(2026, 11, 1), "Lương");
        add(&conn, 1, Some(2), "expense", 1_500, ms(2026, 11, 3), "Phở");
        add(&conn, 1, Some(3), "expense", 500, ms(2026, 11, 3), "Cà phê");
        add(&conn, 1, Some(2), "expense", 3_000, ms(2026, 11, 10), "Tiền nhà");
        add(&conn, 2, Some(2), "expense", 9_999, ms(2026, 11, 10), "Ví ẩn"); // không tính vào tổng
        let r = month_report(&conn, 2026, 11, 1, ms(2026, 11, 20)).unwrap();
        assert_eq!((r.income, r.expense, r.balance), (12_000, 5_000, 7_000));
        assert_eq!(r.savings_rate, Some(58));
        assert_eq!((r.previous_expense, r.expense_change_percent), (1_000, Some(400)));
        assert_eq!(r.transaction_count, 4);
        assert_eq!(r.spend_days, 2);
        // Tháng đang diễn ra: chia theo 20 ngày đã qua
        assert_eq!(r.daily_average, 250);
        let big = r.biggest_day.unwrap();
        assert_eq!((big.date.as_str(), big.amount), ("2026-11-10", 3_000));
        assert_eq!(r.top_categories[0].category_id, Some(2));
        assert_eq!(r.big_expenses[0].amount, 3_000);
        assert_eq!(r.big_expenses.len(), 3);
    }

    #[test]
    fn past_month_divides_by_its_full_length() {
        let conn = setup();
        add(&conn, 1, None, "expense", 3_000, ms(2026, 10, 5), "");
        let r = month_report(&conn, 2026, 10, 1, ms(2026, 11, 20)).unwrap();
        assert_eq!(r.daily_average, 97); // 3000 / 31 ≈ 96,8
        assert_eq!(r.expense_change_percent, None); // tháng 9 không có chi
        assert_eq!(r.savings_rate, None); // không có thu
    }

    #[test]
    fn month_report_rejects_bad_month_and_year() {
        let conn = setup();
        assert!(month_report(&conn, 2026, 0, 1, 0).is_err());
        assert!(month_report(&conn, 2026, 13, 1, 0).is_err());
        assert!(month_report(&conn, 1800, 5, 1, 0).is_err());
    }

    #[test]
    fn recent_daily_expense_fills_missing_days_with_zero() {
        let conn = setup();
        let account = conn
            .query_row("SELECT id FROM accounts LIMIT 1", [], |r| r.get::<_, i64>(0))
            .unwrap();
        let now = ms(2026, 11, 20) + 3_600_000;
        add(&conn, account, None, "expense", 500, ms(2026, 11, 20) + 7_200_000, "a");
        add(&conn, account, None, "expense", 300, ms(2026, 11, 18) + 7_200_000, "b");
        add(&conn, account, None, "expense", 900, ms(2026, 11, 1), "xa hơn");
        assert_eq!(recent_daily_expense(&conn, now, 4).unwrap(), vec![0, 300, 0, 500]);
        assert_eq!(recent_daily_expense(&conn, now, 0).unwrap().len(), 1);
    }

    #[test]
    fn adjustments_are_ignored() {
        let conn = setup();
        conn.execute(
            "INSERT INTO transactions (account_id, kind, amount, occurred_at, is_adjustment, created_at, updated_at)
             VALUES (1, 'expense', 777, ?1, 1, 1, 1)",
            params![ms(2026, 11, 3)],
        )
        .unwrap();
        let r = month_report(&conn, 2026, 11, 1, ms(2026, 11, 20)).unwrap();
        assert_eq!((r.expense, r.transaction_count), (0, 0));
    }

    #[test]
    fn wrapped_picks_highlights() {
        let conn = setup();
        // 2026-11-02 (Thứ Hai) và 2026-11-09 (Thứ Hai) chi; còn lại không chi
        add(&conn, 1, Some(2), "expense", 200, ms(2026, 11, 2), "Phở");
        add(&conn, 1, Some(2), "expense", 300, ms(2026, 11, 9), "phở");
        add(&conn, 1, Some(3), "expense", 100, ms(2026, 11, 9), "Cà phê");
        add(&conn, 1, Some(1), "income", 5_000, ms(2026, 11, 5), "Lương");
        let from = local_start_ms(Date { year: 2026, month: 11, day: 1 });
        let to = local_start_ms(Date { year: 2026, month: 12, day: 1 });
        let w = wrapped(&conn, from, to, ms(2026, 11, 30)).unwrap();
        assert_eq!((w.income, w.expense, w.net), (5_000, 600, 4_400));
        assert_eq!(w.transaction_count, 4);
        assert_eq!(w.spend_days, 2);
        assert_eq!(w.top_category.unwrap().category_id, Some(2));
        assert_eq!(w.biggest_expense.unwrap().amount, 300);
        assert_eq!(w.busiest_weekday.unwrap().weekday, 0); // Thứ Hai
        // 2/11 chi, 3–8/11 không chi (6 ngày), 9/11 chi, 10–30/11 không chi (21 ngày)
        assert_eq!(w.longest_no_spend_streak, 21);
        let t = w.top_title.unwrap();
        assert_eq!((t.count, t.amount), (2, 500)); // "Phở" và "phở" gộp
        assert_eq!(w.daily_average, 20); // 600 / 30
    }

    #[test]
    fn wrapped_streak_stops_at_today() {
        let conn = setup();
        add(&conn, 1, None, "expense", 100, ms(2026, 11, 2), "");
        let from = local_start_ms(Date { year: 2026, month: 11, day: 1 });
        let to = local_start_ms(Date { year: 2026, month: 12, day: 1 });
        // Hôm nay là 5/11: ngày 3, 4, 5 không chi → 3, không tính các ngày chưa tới
        let w = wrapped(&conn, from, to, ms(2026, 11, 5)).unwrap();
        assert_eq!(w.longest_no_spend_streak, 3);
    }

    #[test]
    fn wrapped_and_sankey_validate_range() {
        let conn = setup();
        assert!(wrapped(&conn, 10, 10, 0).is_err());
        assert!(wrapped(&conn, 20, 10, 0).is_err());
        assert!(wrapped(&conn, 0, MAX_SPAN_MS + 1, 0).is_err());
        assert!(sankey(&conn, 5, 5).is_err());
    }

    #[test]
    fn sankey_reads_both_directions() {
        let conn = setup();
        add(&conn, 1, Some(1), "income", 1_000, ms(2026, 11, 1), "");
        add(&conn, 1, Some(2), "expense", 400, ms(2026, 11, 2), "");
        let from = local_start_ms(Date { year: 2026, month: 11, day: 1 });
        let to = local_start_ms(Date { year: 2026, month: 12, day: 1 });
        let s = sankey(&conn, from, to).unwrap();
        assert_eq!(s.total, 1_000);
        assert_eq!(s.nodes.last().unwrap().amount, 600); // phần còn lại
    }

    #[test]
    fn pay_cycle_report_covers_pay_day_to_the_day_before_the_next() {
        let conn = setup();
        add(&conn, 1, None, "income", 8_000_000, ms(2026, 10, 17), "Lương");
        add(&conn, 1, None, "expense", 100_000, ms(2026, 10, 16), "kỳ trước");
        add(&conn, 1, None, "expense", 200_000, ms(2026, 10, 17), "ngày đầu");
        add(&conn, 1, None, "expense", 300_000, ms(2026, 11, 16), "ngày cuối");
        add(&conn, 1, None, "expense", 400_000, ms(2026, 11, 17), "kỳ sau");
        let r = month_report(&conn, 2026, 10, 17, ms(2026, 11, 28)).unwrap();
        assert_eq!((r.income, r.expense, r.previous_expense), (8_000_000, 500_000, 100_000));
        // Kỳ đã qua chia theo đủ 31 ngày
        assert_eq!(r.daily_average, (500_000 + 15) / 31);
        assert!(month_report(&conn, 2026, 10, 0, 1).is_err());
    }
}
