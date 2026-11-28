//! Phép tính thuần về kỳ lương: không đụng DB.

use std::collections::BTreeMap;

use super::model::{Obligation, PayCycle};
use crate::core::calendar::{Date, local_start_ms};

/// Khoản thu từ mức này trở lên mới coi là có thể là lương khi suy ra ngày nhận lương.
pub const MIN_SALARY: i64 = 1_000_000;
/// Số tháng gần nhất dùng để suy ra ngày lương và lương dự kiến.
const PAY_DAY_MONTHS: usize = 6;
const SALARY_MONTHS: usize = 3;
/// Ngưỡng cảnh báo mặc định: khoản bắt buộc quá nửa thu nhập.
pub const DEFAULT_LIMIT_PERCENT: u32 = 50;

/// Một khoản thu trong lịch sử.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct IncomeEntry {
    pub date: Date,
    pub amount: i64,
}

/// Khoản thu lớn nhất của mỗi tháng (đủ lớn để là lương), tháng cũ trước.
fn monthly_salaries(incomes: &[IncomeEntry]) -> Vec<IncomeEntry> {
    let mut best: BTreeMap<(i32, u32), IncomeEntry> = BTreeMap::new();
    for income in incomes.iter().filter(|i| i.amount >= MIN_SALARY) {
        let slot = best.entry((income.date.year, income.date.month)).or_insert(*income);
        if income.amount > slot.amount {
            *slot = *income;
        }
    }
    best.into_values().collect()
}

fn median<T: Copy + Ord>(mut values: Vec<T>) -> Option<T> {
    values.sort_unstable();
    values.get(values.len().checked_sub(1)? / 2).copied()
}

/// Ngày nhận lương suy ra từ lịch sử: trung vị ngày của khoản thu lớn nhất mỗi tháng.
pub fn infer_pay_day(incomes: &[IncomeEntry]) -> Option<u32> {
    let salaries = monthly_salaries(incomes);
    let recent = salaries.iter().rev().take(PAY_DAY_MONTHS).map(|i| i.date.day).collect();
    median(recent)
}

/// Lương dự kiến suy ra từ lịch sử: trung vị khoản lớn nhất của vài tháng gần nhất.
pub fn infer_salary(incomes: &[IncomeEntry]) -> Option<i64> {
    let salaries = monthly_salaries(incomes);
    median(salaries.iter().rev().take(SALARY_MONTHS).map(|i| i.amount).collect())
}

/// Ngày đầu kỳ lương chứa `date`. Tháng thiếu ngày thì lấy ngày cuối tháng.
pub fn cycle_start(date: Date, pay_day: u32) -> Date {
    let this_month = Date::clamped(date.year, date.month, pay_day);
    if date >= this_month {
        this_month
    } else {
        let previous = date.first_of_month().add_months(-1);
        Date::clamped(previous.year, previous.month, pay_day)
    }
}

/// Ngày đầu của kỳ cách kỳ bắt đầu ngày `start` đúng `offset` kỳ.
pub fn shift_start(start: Date, pay_day: u32, offset: i32) -> Date {
    let month = start.first_of_month().add_months(offset);
    Date::clamped(month.year, month.month, pay_day)
}

/// Kỳ bắt đầu ngày `start`.
pub fn cycle_from(start: Date, pay_day: u32) -> PayCycle {
    let next = shift_start(start, pay_day, 1);
    PayCycle {
        start_date: start.to_iso(),
        last_date: next.add_days(-1).to_iso(),
        from_ms: local_start_ms(start),
        to_ms: local_start_ms(next),
    }
}

/// Tổng hợp tiền của kỳ.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct Totals {
    pub committed: i64,
    pub committed_paid: i64,
    pub committed_percent: Option<u32>,
    pub over_limit: bool,
    pub free_left: i64,
    pub per_day: i64,
}

pub fn totals(obligations: &[Obligation], income_base: i64, spent_free: i64, days_left: u32, limit_percent: u32) -> Totals {
    // Chi vượt phong bì (hay trả hơn dự tính) vẫn là tiền đã mất, nên lấy số lớn hơn
    let committed = obligations.iter().fold(0i64, |sum, o| sum.saturating_add(o.amount.max(o.paid_amount)));
    let committed_paid = obligations.iter().fold(0i64, |sum, o| sum.saturating_add(o.paid_amount));
    let committed_percent = (income_base > 0)
        .then(|| u32::try_from(i128::from(committed) * 100 / i128::from(income_base)).unwrap_or(u32::MAX));
    let free_left = income_base.saturating_sub(committed).saturating_sub(spent_free);
    let per_day = if days_left > 0 && free_left > 0 { free_left / i64::from(days_left) } else { 0 };
    Totals {
        committed,
        committed_paid,
        committed_percent,
        over_limit: committed_percent.is_some_and(|p| p > limit_percent),
        free_left,
        per_day,
    }
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::features::paycycle::model::ObligationSource;

    fn d(y: i32, m: u32, day: u32) -> Date {
        Date { year: y, month: m, day }
    }

    fn income(m: u32, day: u32, amount: i64) -> IncomeEntry {
        IncomeEntry { date: d(2026, m, day), amount }
    }

    #[test]
    fn pay_day_and_salary_come_from_biggest_income_each_month() {
        let list = [
            income(7, 17, 7_600_000),
            income(7, 29, 3_000_000),
            income(8, 18, 8_275_000),
            income(9, 17, 4_675_000),
            income(9, 1, 4_000_000),
            income(10, 17, 8_640_000),
            income(11, 20, 8_657_000),
            income(11, 5, 50_000),
        ];
        assert_eq!(infer_pay_day(&list), Some(17));
        assert_eq!(infer_salary(&list), Some(8_640_000));
        assert_eq!(infer_pay_day(&[income(1, 3, 10_000)]), None);
        assert_eq!(infer_salary(&[]), None);
    }

    #[test]
    fn cycle_runs_from_pay_day_to_the_day_before_the_next() {
        assert_eq!(cycle_start(d(2026, 11, 28), 17), d(2026, 11, 17));
        assert_eq!(cycle_start(d(2026, 11, 17), 17), d(2026, 11, 17));
        assert_eq!(cycle_start(d(2026, 11, 16), 17), d(2026, 10, 17));
        assert_eq!(cycle_start(d(2027, 1, 3), 17), d(2026, 12, 17));
        let c = cycle_from(d(2026, 12, 17), 17);
        assert_eq!((c.start_date.as_str(), c.last_date.as_str()), ("2026-12-17", "2027-01-16"));
        assert!(c.from_ms < c.to_ms);
    }

    #[test]
    fn short_months_clamp_the_pay_day() {
        assert_eq!(cycle_start(d(2027, 2, 28), 31), d(2027, 2, 28));
        assert_eq!(cycle_start(d(2027, 2, 27), 31), d(2027, 1, 31));
        assert_eq!(shift_start(d(2027, 1, 31), 31, 1), d(2027, 2, 28));
        assert_eq!(shift_start(d(2027, 2, 28), 31, 1), d(2027, 3, 31));
        assert_eq!(cycle_from(d(2027, 1, 31), 31).last_date, "2027-02-27");
    }

    fn owe(amount: i64, paid: i64) -> Obligation {
        Obligation {
            source: ObligationSource::Envelope,
            ref_id: 1,
            title: "x".into(),
            due_date: None,
            amount,
            paid_amount: paid,
            is_estimate: false,
            ends_on: None,
        }
    }

    #[test]
    fn totals_count_overspent_items_at_what_was_really_paid() {
        let t = totals(&[owe(2_000, 2_500), owe(1_000, 0)], 10_000, 500, 10, 30);
        assert_eq!((t.committed, t.committed_paid, t.free_left, t.per_day), (3_500, 2_500, 6_000, 600));
        assert_eq!(t.committed_percent, Some(35));
        assert!(t.over_limit);
    }

    #[test]
    fn totals_without_income_or_days_do_not_divide_by_zero() {
        let t = totals(&[owe(100, 0)], 0, 0, 0, 50);
        assert_eq!((t.committed_percent, t.over_limit, t.per_day, t.free_left), (None, false, 0, -100));
    }
}
