//! Tính ngày chốt sao kê và hạn thanh toán. Thuần.

use crate::core::calendar::Date;

/// Từ mức này trở lên của hạn mức thì cảnh báo dùng nhiều.
pub const HIGH_UTILIZATION_PERCENT: u32 = 80;

/// Ngày chốt sao kê gần nhất không muộn hơn `today`. Ngày chốt lớn hơn số ngày của tháng thì lấy cuối tháng.
pub fn last_close(today: Date, statement_day: u32) -> Date {
    let this_month = Date::clamped(today.year, today.month, statement_day);
    if this_month <= today {
        this_month
    } else {
        let prev = today.first_of_month().add_months(-1);
        Date::clamped(prev.year, prev.month, statement_day)
    }
}

/// Ngày chốt liền trước `close`.
pub fn previous_close(close: Date, statement_day: u32) -> Date {
    last_close(close.add_days(-1), statement_day)
}

/// Hạn thanh toán của kỳ chốt ở `close`: ngày `due_day` đầu tiên sau ngày chốt.
pub fn due_after(close: Date, due_day: u32) -> Date {
    let same_month = Date::clamped(close.year, close.month, due_day);
    if same_month > close {
        same_month
    } else {
        let next = close.first_of_month().add_months(1);
        Date::clamped(next.year, next.month, due_day)
    }
}

/// Phần trăm hạn mức đã dùng (làm tròn xuống); `None` nếu chưa có hạn mức dương.
pub fn utilization_percent(owed: i64, limit: Option<i64>) -> Option<u32> {
    let limit = limit.filter(|l| *l > 0)?;
    let percent = i128::from(owed.max(0)) * 100 / i128::from(limit);
    Some(u32::try_from(percent).unwrap_or(u32::MAX))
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
    fn last_close_is_this_month_if_already_passed_else_previous() {
        assert_eq!(last_close(d(2026, 11, 25), 20), d(2026, 11, 20));
        assert_eq!(last_close(d(2026, 11, 20), 20), d(2026, 11, 20)); // đúng ngày chốt
        assert_eq!(last_close(d(2026, 11, 10), 20), d(2026, 10, 20));
        assert_eq!(last_close(d(2026, 1, 5), 20), d(2025, 12, 20)); // qua năm
    }

    #[test]
    fn close_day_31_clamps_in_short_months() {
        assert_eq!(last_close(d(2026, 3, 5), 31), d(2026, 2, 28));
        assert_eq!(last_close(d(2026, 4, 30), 31), d(2026, 4, 30));
        assert_eq!(last_close(d(2024, 3, 5), 31), d(2024, 2, 29));
    }

    #[test]
    fn previous_close_steps_back_one_cycle() {
        assert_eq!(previous_close(d(2026, 11, 20), 20), d(2026, 10, 20));
        assert_eq!(previous_close(d(2026, 3, 31), 31), d(2026, 2, 28));
    }

    #[test]
    fn due_date_is_first_due_day_after_close() {
        assert_eq!(due_after(d(2026, 11, 20), 5), d(2026, 12, 5)); // hạn rơi sang tháng sau
        assert_eq!(due_after(d(2026, 11, 5), 25), d(2026, 11, 25)); // cùng tháng
        assert_eq!(due_after(d(2026, 11, 20), 20), d(2026, 12, 20)); // trùng ngày chốt: tháng sau
        assert_eq!(due_after(d(2026, 12, 20), 5), d(2027, 1, 5));
    }

    #[test]
    fn utilization_rounds_down_and_needs_a_limit() {
        assert_eq!(utilization_percent(800_000, Some(1_000_000)), Some(80));
        assert_eq!(utilization_percent(799_999, Some(1_000_000)), Some(79));
        assert_eq!(utilization_percent(1_500_000, Some(1_000_000)), Some(150));
        assert_eq!(utilization_percent(-5, Some(100)), Some(0)); // ví dương
        assert_eq!(utilization_percent(10, None), None);
        assert_eq!(utilization_percent(10, Some(0)), None);
    }
}
