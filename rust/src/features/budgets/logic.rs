//! Nghiệp vụ thuần của ngân sách: làm sạch dữ liệu, tính kỳ, tính tiến độ.

use super::model::{BudgetInput, BudgetState, WeekendRule};
use crate::core::{
    calendar::{Date, local_start_ms},
    error::{AppError, AppResult},
    money::MAX_AMOUNT,
    validate::clean_name,
};

pub const MAX_NAME_LEN: usize = 60;

/// Từ mức này trở lên thì cảnh báo "sắp hết".
pub const WARN_RATIO: f64 = 0.8;

/// Chỉ nhân lên theo tốc độ chi khi đã qua ít nhất ngần này ngày (đầu kỳ số liệu quá ít).
const MIN_DAYS_TO_PROJECT: i64 = 3;

const MAX_RATIO: f64 = 1000.0;

/// Ngân sách đã làm sạch.
#[derive(Debug, PartialEq, Eq)]
pub struct CleanBudget {
    pub name: String,
    pub amount: i64,
    pub start_day: Option<u32>,
    pub weekend_rule: WeekendRule,
    /// Đã sắp xếp, bỏ trùng.
    pub category_ids: Vec<i64>,
    pub account_ids: Vec<i64>,
}

fn normalize_ids(ids: &[i64]) -> Vec<i64> {
    let mut v = ids.to_vec();
    v.sort_unstable();
    v.dedup();
    v
}

pub fn clean(input: &BudgetInput) -> AppResult<CleanBudget> {
    if !(0..=MAX_AMOUNT).contains(&input.amount) {
        return Err(AppError::InvalidInput("budget amount".into()));
    }
    if input.start_day.is_some_and(|d| !(1..=31).contains(&d)) {
        return Err(AppError::InvalidInput("start day".into()));
    }
    Ok(CleanBudget {
        name: clean_name(&input.name, MAX_NAME_LEN)?,
        amount: input.amount,
        start_day: input.start_day,
        weekend_rule: input.weekend_rule,
        category_ids: normalize_ids(&input.category_ids),
        account_ids: normalize_ids(&input.account_ids),
    })
}

/// Ngày bắt đầu kỳ của tháng chứa `month_of`, đã áp quy tắc cuối tuần.
fn cycle_start(month_of: Date, start_day: u32, rule: WeekendRule) -> Date {
    let raw = Date::clamped(month_of.year, month_of.month, start_day);
    match (rule, raw.weekday()) {
        (WeekendRule::Before, 5) => raw.add_days(-1),
        (WeekendRule::Before, 6) => raw.add_days(-2),
        (WeekendRule::After, 5) => raw.add_days(2),
        (WeekendRule::After, 6) => raw.add_days(1),
        _ => raw,
    }
}

/// Kỳ chứa `date`: `[đầu kỳ, đầu kỳ kế tiếp)`. Quy tắc cuối tuần có thể kéo ngày bắt đầu
/// sang tháng bên cạnh, nên xét cả các tháng lân cận.
pub fn cycle_containing(date: Date, start_day: u32, rule: WeekendRule) -> (Date, Date) {
    let first = date.first_of_month();
    let starts: Vec<Date> = (-2..=3)
        .map(|offset| cycle_start(first.add_months(offset), start_day, rule))
        .collect();
    // Mốc cuối cùng không vượt quá `date`; luôn tồn tại vì mốc đầu cách xa >= 1 tháng.
    let index = starts
        .iter()
        .rposition(|s| *s <= date)
        .unwrap_or(0)
        .min(starts.len() - 2);
    (starts[index], starts[index + 1])
}

/// Kết quả tính tiến độ (chưa kèm ngân sách).
#[derive(Debug, PartialEq)]
pub struct Computed {
    pub remaining: i64,
    pub ratio: f64,
    pub state: BudgetState,
    pub days_left: u32,
    pub per_day: i64,
    pub projected: i64,
    pub will_exceed: bool,
}

/// Tính tiến độ trong kỳ `[start, end)` tại ngày `today`.
pub fn compute(amount: i64, spent: i64, today: Date, start: Date, end: Date) -> Computed {
    let total_days = (end.to_epoch_days() - start.to_epoch_days()).max(1);
    let elapsed = (today.to_epoch_days() - start.to_epoch_days() + 1).clamp(1, total_days);
    let days_left = (end.to_epoch_days() - today.to_epoch_days()).max(1);

    let remaining = amount - spent;
    let ratio = if amount > 0 {
        (spent as f64 / amount as f64).min(MAX_RATIO)
    } else if spent > 0 {
        MAX_RATIO
    } else {
        0.0
    };
    let state = if spent > amount {
        BudgetState::Over
    } else if ratio >= WARN_RATIO {
        BudgetState::Warning
    } else {
        BudgetState::Ok
    };
    let projected = if elapsed >= MIN_DAYS_TO_PROJECT {
        let value = i128::from(spent) * i128::from(total_days) / i128::from(elapsed);
        i64::try_from(value).unwrap_or(i64::MAX)
    } else {
        spent
    };
    Computed {
        remaining,
        ratio,
        state,
        days_left: u32::try_from(days_left).unwrap_or(1),
        per_day: if remaining > 0 {
            remaining / days_left
        } else {
            0
        },
        projected,
        will_exceed: state != BudgetState::Over && projected > amount,
    }
}

/// Đầu / cuối kỳ dưới dạng thời điểm UTC (nửa đêm giờ Việt Nam).
pub fn period_ms(start: Date, end: Date) -> (i64, i64) {
    (local_start_ms(start), local_start_ms(end))
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;

    fn d(y: i32, m: u32, day: u32) -> Date {
        Date {
            year: y,
            month: m,
            day,
        }
    }

    fn input(name: &str, amount: i64) -> BudgetInput {
        BudgetInput {
            name: name.into(),
            amount,
            start_day: None,
            weekend_rule: WeekendRule::None,
            category_ids: vec![],
            account_ids: vec![],
        }
    }

    #[test]
    fn clean_validates_and_dedups() {
        let mut data = input("  Ăn uống ", 3_000_000);
        data.category_ids = vec![3, 1, 3];
        let c = clean(&data).unwrap();
        assert_eq!(c.name, "Ăn uống");
        assert_eq!(c.category_ids, vec![1, 3]);

        assert!(clean(&input("x", -1)).is_err());
        assert!(clean(&input("x", MAX_AMOUNT + 1)).is_err());
        assert!(clean(&input("  ", 1)).is_err());
        let mut bad = input("x", 1);
        bad.start_day = Some(32);
        assert!(clean(&bad).is_err());
        bad.start_day = Some(0);
        assert!(clean(&bad).is_err());
    }

    #[test]
    fn calendar_month_cycle() {
        let (s, e) = cycle_containing(d(2026, 11, 21), 1, WeekendRule::None);
        assert_eq!((s, e), (d(2026, 11, 1), d(2026, 12, 1)));
    }

    #[test]
    fn cycle_with_start_day_spans_two_months() {
        let (s, e) = cycle_containing(d(2026, 11, 10), 15, WeekendRule::None);
        assert_eq!((s, e), (d(2026, 10, 15), d(2026, 11, 15)));
        let (s, e) = cycle_containing(d(2026, 11, 15), 15, WeekendRule::None);
        assert_eq!((s, e), (d(2026, 11, 15), d(2026, 12, 15)));
    }

    #[test]
    fn start_day_31_clamps_in_short_months() {
        let (s, e) = cycle_containing(d(2026, 2, 28), 31, WeekendRule::None);
        assert_eq!((s, e), (d(2026, 2, 28), d(2026, 3, 31)));
    }

    #[test]
    fn weekend_rule_moves_start() {
        // 17/10/2026 là thứ Bảy
        assert_eq!(d(2026, 10, 17).weekday(), 5);
        let (s, _) = cycle_containing(d(2026, 10, 20), 17, WeekendRule::After);
        assert_eq!(s, d(2026, 10, 19)); // thứ Hai
        let (s, _) = cycle_containing(d(2026, 10, 20), 17, WeekendRule::Before);
        assert_eq!(s, d(2026, 10, 16)); // thứ Sáu
        let (s, _) = cycle_containing(d(2026, 10, 20), 17, WeekendRule::None);
        assert_eq!(s, d(2026, 10, 17));
    }

    #[test]
    fn day_before_shifted_start_belongs_to_previous_cycle() {
        // Kỳ bắt đầu bị dời sang 19/10: ngày 18/10 vẫn thuộc kỳ trước
        let (s, e) = cycle_containing(d(2026, 10, 18), 17, WeekendRule::After);
        assert_eq!(e, d(2026, 10, 19));
        assert!(s < d(2026, 10, 18));
    }

    #[test]
    fn cycles_tile_without_gaps() {
        for rule in [WeekendRule::None, WeekendRule::Before, WeekendRule::After] {
            for start_day in [1, 15, 17, 28, 31] {
                let mut day = d(2025, 12, 1);
                for _ in 0..800 {
                    let (s, e) = cycle_containing(day, start_day, rule);
                    assert!(s <= day && day < e, "{day:?} not in {s:?}..{e:?}");
                    let (s2, _) = cycle_containing(e, start_day, rule);
                    assert_eq!(s2, e, "next cycle must start where this one ends");
                    day = day.add_days(1);
                }
            }
        }
    }

    #[test]
    fn progress_states() {
        let (s, e) = (d(2026, 11, 1), d(2026, 12, 1));
        let today = d(2026, 11, 10);
        assert_eq!(compute(1_000, 500, today, s, e).state, BudgetState::Ok);
        assert_eq!(compute(1_000, 800, today, s, e).state, BudgetState::Warning);
        assert_eq!(
            compute(1_000, 1_000, today, s, e).state,
            BudgetState::Warning
        );
        assert_eq!(compute(1_000, 1_001, today, s, e).state, BudgetState::Over);
    }

    #[test]
    fn per_day_and_days_left() {
        let (s, e) = (d(2026, 11, 1), d(2026, 12, 1));
        let c = compute(3_000, 0, d(2026, 11, 21), s, e);
        assert_eq!(c.days_left, 10); // 21..=30
        assert_eq!(c.per_day, 300);
        let over = compute(1_000, 1_500, d(2026, 11, 21), s, e);
        assert_eq!((over.remaining, over.per_day), (-500, 0));
        // ngày cuối kỳ vẫn còn 1 ngày
        assert_eq!(compute(1_000, 0, d(2026, 11, 30), s, e).days_left, 1);
    }

    #[test]
    fn projection_waits_for_three_days_and_flags_overspend() {
        let (s, e) = (d(2026, 11, 1), d(2026, 12, 1)); // 30 ngày
        let early = compute(1_000, 900, d(2026, 11, 2), s, e);
        assert_eq!(early.projected, 900);
        let c = compute(3_000, 500, d(2026, 11, 10), s, e); // 10 ngày chi 500 → 1500/30 ngày...
        assert_eq!(c.projected, 1_500);
        assert!(!c.will_exceed);
        let fast = compute(3_000, 2_000, d(2026, 11, 10), s, e);
        assert_eq!(fast.projected, 6_000);
        assert!(fast.will_exceed);
        // đã vượt thì không còn "sẽ vượt"
        assert!(!compute(1_000, 2_000, d(2026, 11, 10), s, e).will_exceed);
    }

    #[test]
    fn zero_amount_budget_is_handled() {
        let (s, e) = (d(2026, 11, 1), d(2026, 12, 1));
        let none = compute(0, 0, d(2026, 11, 10), s, e);
        assert_eq!((none.ratio, none.state), (0.0, BudgetState::Ok));
        let some = compute(0, 10, d(2026, 11, 10), s, e);
        assert_eq!((some.ratio, some.state), (MAX_RATIO, BudgetState::Over));
    }
}
