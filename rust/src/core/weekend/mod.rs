//! Quy tắc khi một ngày đến hạn rơi vào cuối tuần (dùng cho kỳ ngân sách và lịch định kỳ).

use super::{calendar::Date, sql_enum::sql_enum};

sql_enum! {
    /// Ngày rơi vào cuối tuần thì xử lý thế nào:
    /// `None` giữ nguyên, `Before` lùi về thứ Sáu trước đó, `After` dời sang thứ Hai sau đó.
    #[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, uniffi::Enum)]
    pub enum WeekendRule {
        None => "none",
        Before => "before",
        After => "after",
    }
}

/// Áp quy tắc cuối tuần lên một ngày.
pub fn apply(date: Date, rule: WeekendRule) -> Date {
    match (rule, date.weekday()) {
        (WeekendRule::Before, 5) => date.add_days(-1),
        (WeekendRule::Before, 6) => date.add_days(-2),
        (WeekendRule::After, 5) => date.add_days(2),
        (WeekendRule::After, 6) => date.add_days(1),
        _ => date,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn d(y: i32, m: u32, day: u32) -> Date {
        Date {
            year: y,
            month: m,
            day,
        }
    }

    #[test]
    fn weekend_days_move_and_weekdays_stay() {
        let sat = d(2026, 10, 17);
        let sun = d(2026, 10, 18);
        assert_eq!(apply(sat, WeekendRule::Before), d(2026, 10, 16));
        assert_eq!(apply(sun, WeekendRule::Before), d(2026, 10, 16));
        assert_eq!(apply(sat, WeekendRule::After), d(2026, 10, 19));
        assert_eq!(apply(sun, WeekendRule::After), d(2026, 10, 19));
        assert_eq!(apply(sat, WeekendRule::None), sat);
        let wed = d(2026, 10, 14);
        assert_eq!(apply(wed, WeekendRule::Before), wed);
        assert_eq!(apply(wed, WeekendRule::After), wed);
    }
}
