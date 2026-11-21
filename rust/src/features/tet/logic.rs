//! Tính ngày Tết và kế hoạch dành tiền. Thuần.

use super::model::{TetPlan, TetSpend};
use crate::core::{
    calendar::{Date, local_date},
    error::{AppError, AppResult},
    lunar::to_lunar,
    money::MAX_AMOUNT,
};

/// Số ngày tìm Tết kể từ 21/1 (Tết luôn rơi trong khoảng 21/1 – 21/2 dương lịch).
const SEARCH_DAYS: i64 = 32;

/// Tết đã qua tối đa ngần này ngày vẫn còn được coi là "Tết sắp tới".
const GRACE_DAYS_AFTER_TET: i64 = 7;

/// Hạn đủ tiền: trước Tết ngần này ngày để kịp mua sắm.
const DEADLINE_DAYS_BEFORE: i64 = 7;

/// Kỳ chi quanh Tết: 3 tuần trước đến 1 tuần sau.
pub const BEFORE_DAYS: i64 = 21;
pub const AFTER_DAYS: i64 = 7;

/// Cần ít nhất ngần này ngày lịch sử trước kỳ Tết để so với mức chi thường ngày.
const MIN_BASELINE_DAYS: i64 = 30;

/// Mức chi thường ngày lấy trung bình của ngần này ngày trước kỳ Tết.
const BASELINE_DAYS: i64 = 60;

/// Số ngày một tháng khi chia đều số cần để dành.
const DAYS_PER_MONTH: i64 = 30;

/// Mùng 1 Tết (dương lịch) của năm dương lịch `year`; `None` nếu không tìm thấy (không xảy ra với năm hợp lý).
pub fn tet_date_of_year(year: i32) -> Option<Date> {
    let mut day = Date::clamped(year, 1, 21);
    for _ in 0..=SEARCH_DAYS {
        let l = to_lunar(day);
        if l.month == 1 && l.day == 1 && !l.leap {
            return Some(day);
        }
        day = day.add_days(1);
    }
    None
}

/// Tết gần nhất chưa qua quá 7 ngày; qua rồi thì tính Tết năm sau.
pub fn next_tet(today: Date) -> Option<Date> {
    let this_year = tet_date_of_year(today.year)?;
    if today.to_epoch_days() - this_year.to_epoch_days() <= GRACE_DAYS_AFTER_TET {
        Some(this_year)
    } else {
        tet_date_of_year(today.year + 1)
    }
}

/// Một khoản chi có ngày (giờ Việt Nam) để ước tính.
#[derive(Debug, Clone, Copy)]
pub struct DatedAmount {
    pub occurred_at: i64,
    pub amount: i64,
}

/// Tết trước chi THÊM bao nhiêu so với ngày thường: tổng chi trong `[Tết−21, Tết+7]` trừ mức chi trung bình
/// mỗi ngày của 60 ngày trước đó nhân số ngày của kỳ Tết. Không đủ lịch sử thì `None`.
pub fn estimate_extra_spend(expenses: &[DatedAmount], previous_tet: Date) -> Option<TetSpend> {
    let start = previous_tet.add_days(-BEFORE_DAYS);
    let end = previous_tet.add_days(AFTER_DAYS);
    let base_end = start.add_days(-1);
    let base_start = base_end.add_days(-(BASELINE_DAYS - 1));

    let days: Vec<(Date, i64)> = expenses
        .iter()
        .map(|e| (local_date(e.occurred_at), e.amount))
        .collect();
    let earliest = days.iter().map(|(d, _)| *d).min()?;
    if earliest > base_end.add_days(-MIN_BASELINE_DAYS) {
        return None;
    }
    let sum = |from: Date, to: Date| -> i64 {
        days.iter()
            .filter(|(d, _)| *d >= from && *d <= to)
            .map(|(_, a)| *a)
            .sum()
    };
    let total = sum(start, end);
    let baseline = sum(base_start, base_end);
    let per_day = baseline as f64 / BASELINE_DAYS as f64;
    let window_days = BEFORE_DAYS + AFTER_DAYS + 1;
    let extra = (total as f64 - per_day * window_days as f64)
        .round()
        .max(0.0) as i64;
    Some(TetSpend { extra, total })
}

/// Tham số kế hoạch.
pub struct PlanInput {
    pub today: Date,
    pub tet: Date,
    pub expected_spend: i64,
    pub expected_bonus: i64,
    pub count_bonus: bool,
    pub saved: i64,
}

pub fn plan(input: &PlanInput) -> AppResult<TetPlan> {
    for v in [input.expected_spend, input.expected_bonus, input.saved] {
        if !(0..=MAX_AMOUNT).contains(&v) {
            return Err(AppError::InvalidInput("amount".into()));
        }
    }
    let deadline = input.tet.add_days(-DEADLINE_DAYS_BEFORE);
    let days_to_tet = input.tet.to_epoch_days() - input.today.to_epoch_days();
    let days_to_deadline = (deadline.to_epoch_days() - input.today.to_epoch_days()).max(0);
    let months_left = ((days_to_deadline + DAYS_PER_MONTH - 1) / DAYS_PER_MONTH).max(1);
    let target = (input.expected_spend
        - if input.count_bonus {
            input.expected_bonus
        } else {
            0
        })
    .max(0);
    let remaining = (target - input.saved).max(0);
    Ok(TetPlan {
        tet_date: input.tet.to_iso(),
        deadline: deadline.to_iso(),
        days_to_tet,
        months_left,
        target,
        remaining,
        per_month: (remaining + months_left - 1) / months_left,
        covered: input.count_bonus && input.expected_bonus >= input.expected_spend,
    })
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::core::calendar::local_start_ms;

    fn d(y: i32, m: u32, day: u32) -> Date {
        Date {
            year: y,
            month: m,
            day,
        }
    }

    fn spend(date: Date, amount: i64) -> DatedAmount {
        DatedAmount {
            occurred_at: local_start_ms(date) + 3_600_000 * 12,
            amount,
        }
    }

    #[test]
    fn finds_tet_dates() {
        assert_eq!(tet_date_of_year(2025), Some(d(2025, 1, 29)));
        assert_eq!(tet_date_of_year(2026), Some(d(2026, 2, 17)));
        assert_eq!(tet_date_of_year(2027), Some(d(2027, 2, 6)));
        assert_eq!(tet_date_of_year(2007), Some(d(2007, 2, 17))); // giờ Việt Nam, không phải 18/2
    }

    #[test]
    fn next_tet_rolls_over_a_week_after_tet() {
        assert_eq!(next_tet(d(2026, 1, 10)), Some(d(2026, 2, 17)));
        assert_eq!(next_tet(d(2026, 2, 17)), Some(d(2026, 2, 17))); // đúng mùng 1
        assert_eq!(next_tet(d(2026, 2, 24)), Some(d(2026, 2, 17))); // vẫn trong 7 ngày sau Tết
        assert_eq!(next_tet(d(2026, 2, 25)), Some(d(2027, 2, 6))); // qua rồi: Tết năm sau
        assert_eq!(next_tet(d(2026, 11, 21)), Some(d(2027, 2, 6)));
    }

    #[test]
    fn extra_spend_is_total_minus_normal_daily_rate() {
        let tet = d(2026, 2, 17);
        let mut expenses = Vec::new();
        // 60 ngày thường trước kỳ Tết: 100k mỗi ngày
        let base_end = tet.add_days(-BEFORE_DAYS - 1);
        for i in 0..60 {
            expenses.push(spend(base_end.add_days(-i), 100_000));
        }
        // trong kỳ Tết 29 ngày: chi 3tr + 100k mỗi ngày còn lại
        expenses.push(spend(tet.add_days(-3), 3_000_000));
        for i in -BEFORE_DAYS..=AFTER_DAYS {
            expenses.push(spend(tet.add_days(i), 100_000));
        }
        let got = estimate_extra_spend(&expenses, tet).unwrap();
        assert_eq!(got.total, 3_000_000 + 29 * 100_000);
        assert_eq!(got.extra, 3_000_000); // mức thường ngày 100k × 29 ngày đã trừ
    }

    #[test]
    fn extra_spend_needs_enough_history() {
        let tet = d(2026, 2, 17);
        // chỉ có dữ liệu ngay trong kỳ Tết
        let expenses = vec![spend(tet, 5_000_000)];
        assert_eq!(estimate_extra_spend(&expenses, tet), None);
        assert_eq!(estimate_extra_spend(&[], tet), None);
    }

    #[test]
    fn extra_spend_never_negative() {
        let tet = d(2026, 2, 17);
        let mut expenses = Vec::new();
        let base_end = tet.add_days(-BEFORE_DAYS - 1);
        for i in 0..60 {
            expenses.push(spend(base_end.add_days(-i), 1_000_000)); // ngày thường chi nhiều
        }
        expenses.push(spend(tet, 100));
        assert_eq!(estimate_extra_spend(&expenses, tet).unwrap().extra, 0);
    }

    #[test]
    fn plan_divides_remaining_over_months_until_deadline() {
        let p = plan(&PlanInput {
            today: d(2026, 11, 21),
            tet: d(2027, 2, 6),
            expected_spend: 20_000_000,
            expected_bonus: 0,
            count_bonus: false,
            saved: 5_000_000,
        })
        .unwrap();
        assert_eq!(p.deadline, "2027-01-30");
        assert_eq!(p.days_to_tet, 77);
        assert_eq!(p.months_left, 3); // 70 ngày → 3 tháng
        assert_eq!(
            (p.target, p.remaining, p.per_month),
            (20_000_000, 15_000_000, 5_000_000)
        );
        assert!(!p.covered);
    }

    #[test]
    fn bonus_reduces_target_only_when_counted() {
        let base = PlanInput {
            today: d(2026, 11, 21),
            tet: d(2027, 2, 6),
            expected_spend: 20_000_000,
            expected_bonus: 12_000_000,
            count_bonus: true,
            saved: 0,
        };
        let with = plan(&base).unwrap();
        assert_eq!((with.target, with.covered), (8_000_000, false));
        let without = plan(&PlanInput {
            count_bonus: false,
            ..base
        })
        .unwrap();
        assert_eq!(without.target, 20_000_000);
        let covered = plan(&PlanInput {
            expected_bonus: 25_000_000,
            count_bonus: true,
            today: d(2026, 11, 21),
            tet: d(2027, 2, 6),
            expected_spend: 20_000_000,
            saved: 0,
        })
        .unwrap();
        assert_eq!(
            (covered.target, covered.per_month, covered.covered),
            (0, 0, true)
        );
    }

    #[test]
    fn deadline_passed_still_gives_one_month_and_rejects_bad_amounts() {
        let late = plan(&PlanInput {
            today: d(2027, 2, 3),
            tet: d(2027, 2, 6),
            expected_spend: 1_000,
            expected_bonus: 0,
            count_bonus: false,
            saved: 0,
        })
        .unwrap();
        assert_eq!((late.months_left, late.per_month), (1, 1_000));
        assert!(
            plan(&PlanInput {
                today: d(2026, 1, 1),
                tet: d(2027, 2, 6),
                expected_spend: -1,
                expected_bonus: 0,
                count_bonus: false,
                saved: 0
            })
            .is_err()
        );
    }
}
