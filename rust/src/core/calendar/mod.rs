//! Lịch dương theo giờ Việt Nam (UTC+7, không có giờ mùa hè). Thuần tuý, không đụng DB.
//!
//! Thời gian lưu là UTC mili-giây; mọi phép tính "ngày", "tháng" của người dùng phải đi qua
//! đây để cùng một cách hiểu ranh giới ngày.

/// Lệch múi giờ Việt Nam so với UTC, mili-giây.
pub const VN_OFFSET_MS: i64 = 7 * 60 * 60 * 1000;

const MS_PER_DAY: i64 = 24 * 60 * 60 * 1000;

/// Một ngày dương lịch.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, PartialOrd, Ord)]
pub struct Date {
    pub year: i32,
    pub month: u32,
    pub day: u32,
}

impl Date {
    /// Tạo ngày; ngày vượt số ngày của tháng thì lấy ngày cuối tháng (31/2 → 28 hoặc 29).
    pub fn clamped(year: i32, month: u32, day: u32) -> Self {
        let month = month.clamp(1, 12);
        Self {
            year,
            month,
            day: day.clamp(1, days_in_month(year, month)),
        }
    }

    /// Số ngày kể từ 1970-01-01 (có thể âm).
    pub fn to_epoch_days(self) -> i64 {
        let y = i64::from(self.year) - i64::from(self.month <= 2);
        let era = y.div_euclid(400);
        let yoe = y - era * 400;
        let m = i64::from(self.month);
        let mp = if m > 2 { m - 3 } else { m + 9 };
        let doy = (153 * mp + 2) / 5 + i64::from(self.day) - 1;
        let doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
        era * 146_097 + doe - 719_468
    }

    pub fn from_epoch_days(days: i64) -> Self {
        let z = days + 719_468;
        let era = z.div_euclid(146_097);
        let doe = z - era * 146_097;
        let yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365;
        let doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
        let mp = (5 * doy + 2) / 153;
        let day = doy - (153 * mp + 2) / 5 + 1;
        let month = if mp < 10 { mp + 3 } else { mp - 9 };
        let year = yoe + era * 400 + i64::from(month <= 2);
        Self {
            year: i32::try_from(year).unwrap_or(i32::MAX),
            month: u32::try_from(month).unwrap_or(1),
            day: u32::try_from(day).unwrap_or(1),
        }
    }

    /// Thứ trong tuần: 0 = Thứ Hai … 6 = Chủ nhật.
    pub fn weekday(self) -> u32 {
        // 1970-01-01 là Thứ Năm (3).
        u32::try_from((self.to_epoch_days() + 3).rem_euclid(7)).unwrap_or(0)
    }

    pub fn add_days(self, days: i64) -> Self {
        Self::from_epoch_days(self.to_epoch_days() + days)
    }

    /// Cộng tháng, giữ nguyên ngày nếu được, không thì lấy cuối tháng.
    pub fn add_months(self, months: i32) -> Self {
        let index = self.year * 12 + i32::try_from(self.month).unwrap_or(1) - 1 + months;
        let year = index.div_euclid(12);
        let month = u32::try_from(index.rem_euclid(12)).unwrap_or(0) + 1;
        Self::clamped(year, month, self.day)
    }

    /// Dạng `YYYY-MM-DD`, dùng để lưu trong DB và trao đổi với giao diện.
    pub fn to_iso(self) -> String {
        format!("{:04}-{:02}-{:02}", self.year, self.month, self.day)
    }

    /// Đọc `YYYY-MM-DD`; sai định dạng hoặc ngày không có thật thì `None`.
    pub fn parse_iso(text: &str) -> Option<Self> {
        let mut parts = text.trim().split('-');
        let year: i32 = parts.next()?.parse().ok()?;
        let month: u32 = parts.next()?.parse().ok()?;
        let day: u32 = parts.next()?.parse().ok()?;
        if parts.next().is_some() || !(1..=12).contains(&month) {
            return None;
        }
        (1..=days_in_month(year, month))
            .contains(&day)
            .then_some(Self { year, month, day })
    }

    /// Mùng 1 của tháng chứa ngày này.
    pub fn first_of_month(self) -> Self {
        Self { day: 1, ..self }
    }
}

pub fn is_leap_year(year: i32) -> bool {
    (year % 4 == 0 && year % 100 != 0) || year % 400 == 0
}

pub fn days_in_month(year: i32, month: u32) -> u32 {
    match month {
        1 | 3 | 5 | 7 | 8 | 10 | 12 => 31,
        4 | 6 | 9 | 11 => 30,
        _ if is_leap_year(year) => 29,
        _ => 28,
    }
}

/// Ngày (giờ Việt Nam) của một thời điểm UTC.
pub fn local_date(utc_ms: i64) -> Date {
    Date::from_epoch_days((utc_ms + VN_OFFSET_MS).div_euclid(MS_PER_DAY))
}

/// Thời điểm UTC của 00:00 giờ Việt Nam ngày `date`.
pub fn local_start_ms(date: Date) -> i64 {
    date.to_epoch_days() * MS_PER_DAY - VN_OFFSET_MS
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

    #[test]
    fn epoch_days_roundtrip_across_centuries() {
        assert_eq!(d(1970, 1, 1).to_epoch_days(), 0);
        for days in [-800_000, -1, 0, 1, 19_000, 20_000, 60_000] {
            assert_eq!(Date::from_epoch_days(days).to_epoch_days(), days);
        }
        assert_eq!(Date::from_epoch_days(19_723), d(2024, 1, 1));
    }

    #[test]
    fn weekday_matches_known_dates() {
        assert_eq!(d(1970, 1, 1).weekday(), 3); // Thứ Năm
        assert_eq!(d(2024, 2, 29).weekday(), 3); // Thứ Năm
        assert_eq!(d(2026, 11, 21).weekday(), 5); // Thứ Bảy
        assert_eq!(d(2026, 11, 22).weekday(), 6); // Chủ nhật
    }

    #[test]
    fn month_lengths_and_leap_years() {
        assert_eq!(days_in_month(2024, 2), 29);
        assert_eq!(days_in_month(2100, 2), 28);
        assert_eq!(days_in_month(2000, 2), 29);
        assert_eq!(days_in_month(2025, 4), 30);
    }

    #[test]
    fn add_months_clamps_to_month_end_and_crosses_years() {
        assert_eq!(d(2025, 1, 31).add_months(1), d(2025, 2, 28));
        assert_eq!(d(2024, 1, 31).add_months(1), d(2024, 2, 29));
        assert_eq!(d(2025, 11, 15).add_months(3), d(2026, 2, 15));
        assert_eq!(d(2025, 1, 15).add_months(-2), d(2024, 11, 15));
    }

    #[test]
    fn vietnam_midnight_is_17h_utc_previous_day() {
        let start = local_start_ms(d(2026, 11, 21));
        assert_eq!(local_date(start), d(2026, 11, 21));
        assert_eq!(local_date(start - 1), d(2026, 11, 20));
        // 23:30 UTC ngày 20 đã là 06:30 ngày 21 ở Việt Nam
        assert_eq!(
            local_date(start + 6 * 3_600_000 + 1_800_000),
            d(2026, 11, 21)
        );
    }

    #[test]
    fn clamped_never_panics_on_bad_input() {
        assert_eq!(Date::clamped(2025, 2, 31), d(2025, 2, 28));
        assert_eq!(Date::clamped(2025, 13, 0), d(2025, 12, 1));
    }

    #[test]
    fn iso_roundtrip_and_rejects_bad_text() {
        let date = d(2026, 2, 8);
        assert_eq!(date.to_iso(), "2026-02-08");
        assert_eq!(Date::parse_iso("2026-02-08"), Some(date));
        assert_eq!(Date::parse_iso(" 2024-02-29 "), Some(d(2024, 2, 29)));
        for bad in [
            "2026-02-30",
            "2025-02-29",
            "2026-13-01",
            "2026-00-10",
            "2026-1",
            "abc",
            "",
            "2026-01-01-01",
        ] {
            assert_eq!(Date::parse_iso(bad), None, "{bad}");
        }
    }
}
