//! Nghiệp vụ thuần của mục tiêu tiết kiệm.

use super::model::{GoalInput, GoalProgress};
use crate::core::{
    calendar::Date,
    error::{AppError, AppResult},
    money::MAX_AMOUNT,
    validate::{check_color, check_icon, clean_name, clean_optional_text},
};

pub const MAX_NAME_LEN: usize = 60;
pub const MAX_NOTE_LEN: usize = 500;

/// Số ngày coi là một tháng khi chia đều số cần góp.
const DAYS_PER_MONTH: i64 = 30;

fn invalid(what: &str) -> AppError {
    AppError::InvalidInput(what.to_owned())
}

/// Mục tiêu đã làm sạch.
#[derive(Debug, PartialEq, Eq)]
pub struct CleanGoal {
    pub name: String,
    pub deadline: Option<Date>,
    pub icon: Option<String>,
    pub color: Option<String>,
    pub note: Option<String>,
}

pub fn clean(input: &GoalInput) -> AppResult<CleanGoal> {
    if !(1..=MAX_AMOUNT).contains(&input.target_amount) {
        return Err(invalid("target amount"));
    }
    if !(0..=MAX_AMOUNT).contains(&input.saved_amount) {
        return Err(invalid("saved amount"));
    }
    let deadline = input
        .deadline
        .as_deref()
        .filter(|t| !t.trim().is_empty())
        .map(|t| Date::parse_iso(t).ok_or_else(|| invalid("deadline")))
        .transpose()?;
    Ok(CleanGoal {
        name: clean_name(&input.name, MAX_NAME_LEN)?,
        deadline,
        icon: check_icon(input.icon.as_deref())?,
        color: check_color(input.color.as_deref())?,
        note: clean_optional_text(input.note.as_deref(), MAX_NOTE_LEN)?,
    })
}

/// Tính tiến độ: `saved` là số đã có (âm được coi là 0).
pub fn progress(target: i64, saved: i64, deadline: Option<Date>, today: Date) -> GoalProgress {
    let saved = saved.max(0);
    let remaining = (target - saved).max(0);
    let done = saved >= target;
    let days_left = deadline.map(|d| d.to_epoch_days() - today.to_epoch_days());
    let overdue = !done && days_left.is_some_and(|d| d < 0);
    let months_left = match (done, days_left) {
        (false, Some(days)) => Some(((days.max(0) + DAYS_PER_MONTH - 1) / DAYS_PER_MONTH).max(1)),
        _ => None,
    };
    let per_month = months_left
        .filter(|_| !overdue)
        .map(|months| (remaining + months - 1) / months);
    let percent = if target > 0 {
        u32::try_from((i128::from(saved.min(target)) * 100 / i128::from(target)).clamp(0, 100))
            .unwrap_or(0)
    } else {
        0
    };
    GoalProgress {
        target,
        saved,
        remaining,
        percent,
        done,
        days_left,
        months_left,
        per_month,
        overdue,
    }
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;

    const TODAY: Date = Date {
        year: 2026,
        month: 11,
        day: 21,
    };

    fn d(y: i32, m: u32, day: u32) -> Date {
        Date {
            year: y,
            month: m,
            day,
        }
    }

    fn input() -> GoalInput {
        GoalInput {
            name: "  Mua laptop ".into(),
            target_amount: 30_000_000,
            account_id: None,
            saved_amount: 0,
            deadline: Some("2027-03-01".into()),
            icon: Some("laptop".into()),
            color: Some("#AABBCC".into()),
            note: None,
        }
    }

    #[test]
    fn clean_validates_and_normalizes() {
        let c = clean(&input()).unwrap();
        assert_eq!(c.name, "Mua laptop");
        assert_eq!(c.color.as_deref(), Some("#aabbcc"));
        assert_eq!(c.deadline, Some(d(2027, 3, 1)));
        let mut bad = input();
        bad.target_amount = 0;
        assert!(clean(&bad).is_err());
        let mut bad = input();
        bad.saved_amount = -1;
        assert!(clean(&bad).is_err());
        let mut bad = input();
        bad.deadline = Some("2027-02-30".into());
        assert!(clean(&bad).is_err());
        let mut none = input();
        none.deadline = Some("  ".into());
        assert_eq!(clean(&none).unwrap().deadline, None);
    }

    #[test]
    fn progress_in_flight_splits_remaining_over_months() {
        // còn 100 ngày → 4 tháng; thiếu 20tr → 5tr/tháng
        let p = progress(30_000_000, 10_000_000, Some(TODAY.add_days(100)), TODAY);
        assert_eq!(
            (p.remaining, p.percent, p.done, p.overdue),
            (20_000_000, 33, false, false)
        );
        assert_eq!(
            (p.days_left, p.months_left, p.per_month),
            (Some(100), Some(4), Some(5_000_000))
        );
    }

    #[test]
    fn per_month_rounds_up_so_the_goal_is_never_short() {
        let p = progress(10, 0, Some(TODAY.add_days(90)), TODAY); // 3 tháng
        assert_eq!(p.per_month, Some(4)); // 10/3 làm tròn lên
    }

    #[test]
    fn done_goal_has_no_monthly_need() {
        let p = progress(100, 150, Some(TODAY.add_days(10)), TODAY);
        assert_eq!(
            (p.done, p.remaining, p.percent, p.months_left, p.per_month),
            (true, 0, 100, None, None)
        );
    }

    #[test]
    fn overdue_goal_is_flagged_and_has_no_plan() {
        let p = progress(100, 10, Some(TODAY.add_days(-3)), TODAY);
        assert!(p.overdue);
        assert_eq!(p.days_left, Some(-3));
        assert_eq!(p.per_month, None);
    }

    #[test]
    fn deadline_today_still_needs_one_month_slot() {
        let p = progress(100, 40, Some(TODAY), TODAY);
        assert_eq!(
            (p.months_left, p.per_month, p.overdue),
            (Some(1), Some(60), false)
        );
    }

    #[test]
    fn no_deadline_means_no_plan_and_negative_saved_is_zero() {
        let p = progress(100, -50, None, TODAY);
        assert_eq!((p.saved, p.remaining, p.percent), (0, 100, 0));
        assert_eq!(
            (p.days_left, p.months_left, p.per_month),
            (None, None, None)
        );
    }
}
