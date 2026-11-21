//! Nghiệp vụ thuần của lịch định kỳ: kiểm tra đầu vào, dựng quy tắc lặp.

use super::model::{Schedule, ScheduleInput};
use crate::{
    core::{
        calendar::Date,
        error::{AppError, AppResult},
        money::MAX_AMOUNT,
        text::normalize_for_search,
        validate::{clean_name, clean_optional_text},
    },
    features::recurrence::model::{EndType, Frequency, RecurrenceRule},
};

pub const MAX_TITLE_LEN: usize = 80;
pub const MAX_NOTE_LEN: usize = 500;
pub const MAX_INTERVAL: u32 = 365;
pub const MAX_END_COUNT: u32 = 1_000;
pub const MAX_REMIND_DAYS: u32 = 30;

fn invalid(what: &str) -> AppError {
    AppError::InvalidInput(what.to_owned())
}

/// Lịch đã làm sạch, sẵn sàng ghi DB.
#[derive(Debug, PartialEq, Eq)]
pub struct CleanSchedule {
    pub title: String,
    pub title_key: String,
    pub note: Option<String>,
    pub weekdays: Vec<u32>,
    pub start: Date,
    pub end_date: Option<Date>,
    pub end_count: Option<u32>,
}

/// `HH:MM` hợp lệ (00:00–23:59).
pub fn check_time(text: &str) -> AppResult<String> {
    let (h, m) = text
        .trim()
        .split_once(':')
        .ok_or_else(|| invalid("remind time"))?;
    let (h, m): (u32, u32) = (
        h.parse().map_err(|_| invalid("remind time"))?,
        m.parse().map_err(|_| invalid("remind time"))?,
    );
    if h > 23 || m > 59 || text.trim().len() != 5 {
        return Err(invalid("remind time"));
    }
    Ok(format!("{h:02}:{m:02}"))
}

pub fn clean(input: &ScheduleInput) -> AppResult<(CleanSchedule, String)> {
    if !(0..=MAX_AMOUNT).contains(&input.amount) {
        return Err(invalid("schedule amount"));
    }
    if !(1..=MAX_INTERVAL).contains(&input.interval) {
        return Err(invalid("interval"));
    }
    if input.remind_days_before > MAX_REMIND_DAYS {
        return Err(invalid("remind days"));
    }
    if input.auto_post && input.is_estimate {
        return Err(invalid("estimate cannot auto post"));
    }
    if input
        .month_day
        .is_some_and(|d| d != -1 && !(1..=31).contains(&d))
    {
        return Err(invalid("month day"));
    }
    if input.weekdays.iter().any(|d| !(1..=7).contains(d)) {
        return Err(invalid("weekday"));
    }
    let start = Date::parse_iso(&input.start_date).ok_or_else(|| invalid("start date"))?;
    let end_date = input
        .end_date
        .as_deref()
        .map(|t| Date::parse_iso(t).ok_or_else(|| invalid("end date")))
        .transpose()?;
    match input.end_type {
        EndType::Until if end_date.is_none() => return Err(invalid("end date required")),
        EndType::Count
            if !input
                .end_count
                .is_some_and(|c| (1..=MAX_END_COUNT).contains(&c)) =>
        {
            return Err(invalid("end count"));
        }
        _ => {}
    }
    let title = if input.title.trim().is_empty() {
        String::new()
    } else {
        clean_name(&input.title, MAX_TITLE_LEN)?
    };
    let mut weekdays = input.weekdays.clone();
    weekdays.sort_unstable();
    weekdays.dedup();
    let time = check_time(&input.remind_time)?;
    Ok((
        CleanSchedule {
            title_key: normalize_for_search(&title),
            title,
            note: clean_optional_text(input.note.as_deref(), MAX_NOTE_LEN)?,
            weekdays,
            start,
            end_date: (input.end_type == EndType::Until)
                .then_some(end_date)
                .flatten(),
            end_count: (input.end_type == EndType::Count)
                .then_some(input.end_count)
                .flatten(),
        },
        time,
    ))
}

/// Chuỗi `1,3,5` ⇄ danh sách thứ.
pub fn weekdays_to_text(days: &[u32]) -> Option<String> {
    (!days.is_empty()).then(|| {
        days.iter()
            .map(u32::to_string)
            .collect::<Vec<_>>()
            .join(",")
    })
}

pub fn weekdays_from_text(text: Option<&str>) -> Vec<u32> {
    text.unwrap_or("")
        .split(',')
        .filter_map(|p| p.trim().parse().ok())
        .filter(|d| (1..=7).contains(d))
        .collect()
}

/// Quy tắc lặp của một lịch đã lưu.
pub fn rule_of(schedule: &Schedule) -> AppResult<RecurrenceRule> {
    Ok(RecurrenceRule {
        start: Date::parse_iso(&schedule.start_date).ok_or_else(|| invalid("start date"))?,
        frequency: schedule.frequency,
        interval: schedule.interval,
        weekdays: schedule.weekdays.clone(),
        month_day: if schedule.frequency == Frequency::Monthly {
            schedule.month_day
        } else {
            None
        },
        weekend_rule: schedule.weekend_rule,
        end_type: schedule.end_type,
        end_date: schedule
            .end_date
            .as_deref()
            .map(|t| Date::parse_iso(t).ok_or_else(|| invalid("end date")))
            .transpose()?,
        end_count: schedule.end_count,
    })
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::core::{flow::Flow, weekend::WeekendRule};

    fn input() -> ScheduleInput {
        ScheduleInput {
            flow: Flow::Expense,
            amount: 5_000_000,
            is_estimate: false,
            account_id: 1,
            category_id: None,
            title: "  Tiền nhà ".into(),
            note: None,
            start_date: "2026-11-05".into(),
            frequency: Frequency::Monthly,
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
        }
    }

    #[test]
    fn valid_input_is_cleaned() {
        let (c, time) = clean(&input()).unwrap();
        assert_eq!(c.title, "Tiền nhà");
        assert_eq!(c.title_key, "tien nha");
        assert_eq!(
            c.start,
            Date {
                year: 2026,
                month: 11,
                day: 5
            }
        );
        assert_eq!(time, "09:00");
    }

    #[test]
    fn rejects_bad_numbers_and_dates() {
        let mut i = input();
        i.amount = -1;
        assert!(clean(&i).is_err());
        let mut i = input();
        i.interval = 0;
        assert!(clean(&i).is_err());
        let mut i = input();
        i.start_date = "2026-02-30".into();
        assert!(clean(&i).is_err());
        let mut i = input();
        i.month_day = Some(32);
        assert!(clean(&i).is_err());
        let mut i = input();
        i.month_day = Some(-1);
        assert!(clean(&i).is_ok());
        let mut i = input();
        i.weekdays = vec![0];
        assert!(clean(&i).is_err());
        let mut i = input();
        i.remind_days_before = 31;
        assert!(clean(&i).is_err());
    }

    #[test]
    fn end_conditions_must_be_complete() {
        let mut i = input();
        i.end_type = EndType::Until;
        assert!(clean(&i).is_err());
        i.end_date = Some("2027-01-01".into());
        assert!(clean(&i).is_ok());
        let mut i = input();
        i.end_type = EndType::Count;
        assert!(clean(&i).is_err());
        i.end_count = Some(0);
        assert!(clean(&i).is_err());
        i.end_count = Some(12);
        assert_eq!(clean(&i).unwrap().0.end_count, Some(12));
        // điều kiện không dùng bị bỏ
        let mut i = input();
        i.end_date = Some("2027-01-01".into());
        assert_eq!(clean(&i).unwrap().0.end_date, None);
    }

    #[test]
    fn estimate_cannot_auto_post() {
        let mut i = input();
        i.is_estimate = true;
        i.auto_post = true;
        assert!(clean(&i).is_err());
        i.auto_post = false;
        assert!(clean(&i).is_ok());
    }

    #[test]
    fn time_must_be_hh_mm() {
        assert_eq!(check_time("7:05").unwrap_err().code(), "invalid_input"); // phải đủ hai chữ số giờ
        assert_eq!(check_time("07:05").unwrap(), "07:05");
        for bad in ["24:00", "09:60", "9", "ab:cd", "", "09:5"] {
            assert!(check_time(bad).is_err(), "{bad}");
        }
    }

    #[test]
    fn weekday_text_roundtrip() {
        assert_eq!(weekdays_to_text(&[1, 3, 5]).as_deref(), Some("1,3,5"));
        assert_eq!(weekdays_to_text(&[]), None);
        assert_eq!(weekdays_from_text(Some("1, 3,9,x,5")), vec![1, 3, 5]);
        assert!(weekdays_from_text(None).is_empty());
    }
}
