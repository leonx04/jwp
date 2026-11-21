//! Âm lịch Việt Nam — thuật toán của Hồ Ngọc Đức (https://www.informatik.uni-leipzig.de/~duc/amlich/),
//! tính theo múi giờ UTC+7 (khác lịch Trung Quốc UTC+8 ở vài năm, vd Tết 1985, 2007).
//! Thuần, không phụ thuộc múi giờ của máy.

use super::calendar::Date;

/// Một ngày âm lịch.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct LunarDate {
    pub day: u32,
    pub month: u32,
    pub year: i32,
    /// Tháng nhuận.
    pub leap: bool,
}

/// Múi giờ Việt Nam so với UTC, giờ.
const VN_TIMEZONE: f64 = 7.0;

const DEG_TO_RAD: f64 = std::f64::consts::PI / 180.0;

/// Số ngày Julius của một ngày dương lịch.
fn jd_from_date(dd: i32, mm: i32, yy: i32) -> i32 {
    let a = (14 - mm) / 12;
    let y = yy + 4800 - a;
    let m = mm + 12 * a - 3;
    let jd = dd + (153 * m + 2) / 5 + 365 * y + y / 4 - y / 100 + y / 400 - 32045;
    if jd < 2_299_161 {
        // Trước lịch Gregory (15/10/1582) → lịch Julius
        return dd + (153 * m + 2) / 5 + 365 * y + y / 4 - 32083;
    }
    jd
}

/// Ngày (số Julius) của lần sóc thứ k tính từ 1/1/1900, theo giờ địa phương.
fn new_moon_day(k: i32, time_zone: f64) -> i32 {
    let k = f64::from(k);
    let t = k / 1236.85;
    let t2 = t * t;
    let t3 = t2 * t;
    let mut jd1 = 2_415_020.759_33 + 29.530_588_68 * k + 0.000_117_8 * t2 - 0.000_000_155 * t3;
    jd1 += 0.000_33 * ((166.56 + 132.87 * t - 0.009_173 * t2) * DEG_TO_RAD).sin();
    // Dị thường trung bình Mặt Trời / Mặt Trăng và đối số vĩ độ Mặt Trăng
    let m = 359.2242 + 29.105_356_08 * k - 0.000_033_3 * t2 - 0.000_003_47 * t3;
    let mpr = 306.0253 + 385.816_918_06 * k + 0.010_730_6 * t2 + 0.000_012_36 * t3;
    let f = 21.2964 + 390.670_506_46 * k - 0.001_652_8 * t2 - 0.000_002_39 * t3;
    let mut c1 =
        (0.1734 - 0.000_393 * t) * (m * DEG_TO_RAD).sin() + 0.0021 * (2.0 * DEG_TO_RAD * m).sin();
    c1 = c1 - 0.4068 * (mpr * DEG_TO_RAD).sin() + 0.0161 * (DEG_TO_RAD * 2.0 * mpr).sin();
    c1 -= 0.0004 * (DEG_TO_RAD * 3.0 * mpr).sin();
    c1 = c1 + 0.0104 * (DEG_TO_RAD * 2.0 * f).sin() - 0.0051 * (DEG_TO_RAD * (m + mpr)).sin();
    c1 = c1 - 0.0074 * (DEG_TO_RAD * (m - mpr)).sin() + 0.0004 * (DEG_TO_RAD * (2.0 * f + m)).sin();
    c1 = c1
        - 0.0004 * (DEG_TO_RAD * (2.0 * f - m)).sin()
        - 0.0006 * (DEG_TO_RAD * (2.0 * f + mpr)).sin();
    c1 = c1
        + 0.001 * (DEG_TO_RAD * (2.0 * f - mpr)).sin()
        + 0.0005 * (DEG_TO_RAD * (2.0 * mpr + m)).sin();
    let delta_t = if t < -11.0 {
        0.001 + 0.000_839 * t + 0.000_226_1 * t2 - 0.000_008_45 * t3 - 0.000_000_081 * t * t3
    } else {
        -0.000_278 + 0.000_265 * t + 0.000_262 * t2
    };
    (jd1 + c1 - delta_t + 0.5 + time_zone / 24.0).floor() as i32
}

/// Cung hoàng đạo (0–11, mỗi cung 30°) của Mặt Trời lúc 0h giờ địa phương ngày `jdn`.
fn sun_longitude(jdn: i32, time_zone: f64) -> i32 {
    let t = (f64::from(jdn) - 2_451_545.5 - time_zone / 24.0) / 36_525.0;
    let t2 = t * t;
    let m = 357.5291 + 35_999.050_3 * t - 0.000_155_9 * t2 - 0.000_000_48 * t * t2;
    let l0 = 280.466_45 + 36_000.769_83 * t + 0.000_303_2 * t2;
    let mut dl = (1.9146 - 0.004_817 * t - 0.000_014 * t2) * (DEG_TO_RAD * m).sin();
    dl += (0.019_993 - 0.000_101 * t) * (DEG_TO_RAD * 2.0 * m).sin()
        + 0.000_29 * (DEG_TO_RAD * 3.0 * m).sin();
    let mut l = (l0 + dl) * DEG_TO_RAD;
    l -= std::f64::consts::PI * 2.0 * (l / (std::f64::consts::PI * 2.0)).floor();
    ((l / std::f64::consts::PI) * 6.0).floor() as i32
}

/// Ngày bắt đầu tháng 11 âm lịch (tháng chứa Đông chí) của năm dương lịch `yy`.
fn lunar_month_11(yy: i32, time_zone: f64) -> i32 {
    let off = jd_from_date(31, 12, yy) - 2_415_021;
    let k = (f64::from(off) / 29.530_588_853).floor() as i32;
    let nm = new_moon_day(k, time_zone);
    if sun_longitude(nm, time_zone) >= 9 {
        new_moon_day(k - 1, time_zone)
    } else {
        nm
    }
}

/// Vị trí tháng nhuận (tính từ sau tháng 11) trong năm âm có 13 tháng.
fn leap_month_offset(a11: i32, time_zone: f64) -> i32 {
    let k = ((f64::from(a11) - 2_415_021.076_998_695) / 29.530_588_853 + 0.5).floor() as i32;
    let mut i = 1;
    let mut arc = sun_longitude(new_moon_day(k + i, time_zone), time_zone);
    loop {
        let last = arc;
        i += 1;
        arc = sun_longitude(new_moon_day(k + i, time_zone), time_zone);
        if arc == last || i >= 14 {
            break;
        }
    }
    i - 1
}

/// Dương lịch → âm lịch theo múi giờ `time_zone`.
pub fn solar_to_lunar(dd: i32, mm: i32, yy: i32, time_zone: f64) -> LunarDate {
    let day_number = jd_from_date(dd, mm, yy);
    let k = ((f64::from(day_number) - 2_415_021.076_998_695) / 29.530_588_853).floor() as i32;
    let mut month_start = new_moon_day(k + 1, time_zone);
    if month_start > day_number {
        month_start = new_moon_day(k, time_zone);
    }
    let mut a11 = lunar_month_11(yy, time_zone);
    let mut b11 = a11;
    let mut year;
    if a11 >= month_start {
        year = yy;
        a11 = lunar_month_11(yy - 1, time_zone);
    } else {
        year = yy + 1;
        b11 = lunar_month_11(yy + 1, time_zone);
    }
    let day = day_number - month_start + 1;
    let diff = (month_start - a11) / 29;
    let mut leap = false;
    let mut month = diff + 11;
    if b11 - a11 > 365 {
        let leap_diff = leap_month_offset(a11, time_zone);
        if diff >= leap_diff {
            month = diff + 10;
            leap = diff == leap_diff;
        }
    }
    if month > 12 {
        month -= 12;
    }
    if month >= 11 && diff < 4 {
        year -= 1;
    }
    LunarDate {
        day: u32::try_from(day).unwrap_or(1),
        month: u32::try_from(month).unwrap_or(1),
        year,
        leap,
    }
}

/// Ngày dương lịch → ngày âm lịch Việt Nam (UTC+7).
pub fn to_lunar(date: Date) -> LunarDate {
    solar_to_lunar(
        i32::try_from(date.day).unwrap_or(1),
        i32::try_from(date.month).unwrap_or(1),
        date.year,
        VN_TIMEZONE,
    )
}

const CAN: [&str; 10] = [
    "Giáp", "Ất", "Bính", "Đinh", "Mậu", "Kỷ", "Canh", "Tân", "Nhâm", "Quý",
];
const CHI: [&str; 12] = [
    "Tý", "Sửu", "Dần", "Mão", "Thìn", "Tỵ", "Ngọ", "Mùi", "Thân", "Dậu", "Tuất", "Hợi",
];

/// Tên năm âm lịch theo can chi: 2026 → "Bính Ngọ".
pub fn year_name(year: i32) -> String {
    let can = usize::try_from((year + 6).rem_euclid(10)).unwrap_or(0);
    let chi = usize::try_from((year + 8).rem_euclid(12)).unwrap_or(0);
    format!("{} {}", CAN[can], CHI[chi])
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

    fn lunar(y: i32, m: u32, day: u32) -> (u32, u32, i32, bool) {
        let l = to_lunar(d(y, m, day));
        (l.day, l.month, l.year, l.leap)
    }

    #[test]
    fn known_dates_match_the_vietnamese_calendar() {
        assert_eq!(lunar(2025, 1, 29), (1, 1, 2025, false)); // Tết Ất Tỵ
        assert_eq!(lunar(2026, 2, 17), (1, 1, 2026, false)); // Tết Bính Ngọ
        assert_eq!(lunar(2026, 2, 16), (29, 12, 2025, false)); // giao thừa
        assert_eq!(lunar(2024, 2, 10), (1, 1, 2024, false)); // Tết Giáp Thìn
        assert_eq!(lunar(2027, 2, 6), (1, 1, 2027, false)); // Tết Đinh Mùi
        assert_eq!(lunar(2026, 9, 25), (15, 8, 2026, false)); // Trung thu 2026
        assert_eq!(lunar(2025, 10, 6), (15, 8, 2025, false));
        assert_eq!(lunar(2025, 9, 6), (15, 7, 2025, false)); // Vu Lan 2025
        assert_eq!(lunar(2026, 4, 26), (10, 3, 2026, false)); // Giỗ Tổ 2026
        assert_eq!(lunar(2026, 10, 10), (1, 9, 2026, false));
    }

    #[test]
    fn leap_months_are_detected() {
        assert_eq!(lunar(2025, 7, 25), (1, 6, 2025, true));
        assert_eq!(lunar(2025, 8, 23), (1, 7, 2025, false));
        assert_eq!(lunar(2023, 3, 22), (1, 2, 2023, true));
        assert_eq!(lunar(2020, 5, 23), (1, 4, 2020, true));
    }

    #[test]
    fn uses_vietnam_time_not_china_time() {
        // Tết Ất Sửu: Việt Nam 21/01/1985, Trung Quốc 20/02/1985
        assert_eq!(lunar(1985, 1, 21), (1, 1, 1985, false));
        let china = solar_to_lunar(20, 2, 1985, 8.0);
        assert_eq!((china.day, china.month, china.year), (1, 1, 1985));
        // Tết Đinh Hợi: Việt Nam 17/02/2007, Trung Quốc 18/02/2007
        assert_eq!(lunar(2007, 2, 17), (1, 1, 2007, false));
        let china = solar_to_lunar(17, 2, 2007, 8.0);
        assert_eq!((china.day, china.month, china.year), (30, 12, 2006));
    }

    #[test]
    fn year_names_follow_can_chi() {
        assert_eq!(year_name(2026), "Bính Ngọ");
        assert_eq!(year_name(2025), "Ất Tỵ");
        assert_eq!(year_name(1985), "Ất Sửu");
        assert_eq!(year_name(1900), "Canh Tý");
    }

    #[test]
    fn consecutive_days_advance_by_one_and_stay_in_range() {
        let mut day = d(2026, 1, 1);
        let mut prev = to_lunar(day);
        for _ in 0..800 {
            day = day.add_days(1);
            let cur = to_lunar(day);
            assert!(
                (1..=30).contains(&cur.day) && (1..=12).contains(&cur.month),
                "{day:?} {cur:?}"
            );
            // hoặc sang ngày kế, hoặc về mùng 1 của tháng mới
            assert!(
                cur.day == prev.day + 1 || cur.day == 1,
                "{day:?}: {prev:?} -> {cur:?}"
            );
            prev = cur;
        }
    }
}
