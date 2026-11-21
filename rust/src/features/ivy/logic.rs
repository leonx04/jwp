//! Đọc file Ivy và các phép đổi dữ liệu thuần.

use super::model::{IvyBackup, IvyInstant};
use crate::core::error::{AppError, AppResult};

/// Đọc file JSON Ivy đã giải mã thành chuỗi UTF-8.
pub fn parse(text: &str) -> AppResult<IvyBackup> {
    // Bỏ dấu BOM nếu còn sót
    let text = text.trim_start_matches('\u{feff}');
    serde_json::from_str(text).map_err(|_| AppError::InvalidInput("ivy backup".into()))
}

/// Màu số nguyên có dấu kiểu Android ARGB (`-49056`) → `#rrggbb`; 0 nghĩa là không đặt màu.
pub fn color_to_hex(color: i64) -> Option<String> {
    if color == 0 {
        return None;
    }
    let rgb = (color & 0xFF_FFFF) as u32;
    Some(format!("#{rgb:06x}"))
}

/// Số tiền Ivy là số thực dương → số đồng nguyên; 0 hoặc không hợp lệ thì `None`.
pub fn money(value: f64) -> Option<i64> {
    let rounded = value.abs().round();
    if !rounded.is_finite() || rounded < 1.0 || rounded > 1e12 {
        return None;
    }
    Some(rounded as i64)
}

/// Thời điểm → UTC ms; `None` nếu thiếu hoặc không đọc được.
pub fn instant_ms(value: Option<&IvyInstant>) -> Option<i64> {
    match value? {
        IvyInstant::Millis(ms) => Some(*ms),
        IvyInstant::Float(f) if f.is_finite() => Some(*f as i64),
        IvyInstant::Float(_) => None,
        IvyInstant::Text(text) => parse_iso_utc(text),
    }
}

/// Đọc `YYYY-MM-DDTHH:MM:SS[.fff][Z]` (bản Ivy cũ ghi chuỗi ISO) thành UTC ms.
fn parse_iso_utc(text: &str) -> Option<i64> {
    let text = text.trim().trim_end_matches('Z');
    let (date, time) = text.split_once('T').unwrap_or((text, "00:00:00"));
    let date = crate::core::calendar::Date::parse_iso(date)?;
    let time = time.split('.').next()?;
    let mut parts = time.split(':');
    let h: i64 = parts.next()?.parse().ok()?;
    let m: i64 = parts.next().unwrap_or("0").parse().ok()?;
    let s: i64 = parts.next().unwrap_or("0").parse().ok()?;
    if !(0..24).contains(&h) || !(0..60).contains(&m) || !(0..60).contains(&s) {
        return None;
    }
    Some(date.to_epoch_days() * 86_400_000 + ((h * 60 + m) * 60 + s) * 1000)
}

/// Chuỗi rỗng hoặc toàn khoảng trắng → `None`.
pub fn clean_text(value: Option<&str>) -> Option<String> {
    value
        .map(str::trim)
        .filter(|v| !v.is_empty())
        .map(str::to_owned)
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;

    #[test]
    fn colors_convert_from_signed_argb() {
        assert_eq!(color_to_hex(-49056).as_deref(), Some("#ff4060")); // 0xFFFF4060
        assert_eq!(color_to_hex(0xFF00FF00_i64).as_deref(), Some("#00ff00"));
        assert_eq!(color_to_hex(0), None);
    }

    #[test]
    fn money_is_rounded_absolute_and_bounded() {
        assert_eq!(money(3_000_000.0), Some(3_000_000));
        assert_eq!(money(-12.6), Some(13));
        assert_eq!(money(0.2), None);
        assert_eq!(money(f64::NAN), None);
        assert_eq!(money(5e13), None);
    }

    #[test]
    fn instants_accept_millis_floats_and_iso_text() {
        assert_eq!(instant_ms(Some(&IvyInstant::Millis(5))), Some(5));
        assert_eq!(instant_ms(Some(&IvyInstant::Float(6.0))), Some(6));
        assert_eq!(
            instant_ms(Some(&IvyInstant::Text("2026-11-21T10:30:15.123Z".into()))),
            Some(1_795_257_015_000)
        );
        assert_eq!(
            instant_ms(Some(&IvyInstant::Text("2026-11-21".into()))),
            Some(1_795_219_200_000)
        );
        assert_eq!(instant_ms(Some(&IvyInstant::Text("junk".into()))), None);
        assert_eq!(
            instant_ms(Some(&IvyInstant::Text("2026-11-21T25:00:00Z".into()))),
            None
        );
        assert_eq!(instant_ms(None), None);
    }

    #[test]
    fn parse_tolerates_missing_optional_fields_and_bom() {
        let json = "\u{feff}{\"accounts\":[{\"id\":\"a\",\"name\":\"Ví\"}],\"transactions\":[{\"id\":\"t\",\"accountId\":\"a\",\"type\":\"EXPENSE\",\"amount\":5000.0,\"dateTime\":1700000000000}]}";
        let b = parse(json).unwrap();
        assert!(b.accounts[0].include_in_balance); // mặc định của Ivy
        assert!(!b.transactions[0].is_deleted);
        assert!(parse("{}").is_err());
        assert!(parse("not json").is_err());
    }

    #[test]
    fn clean_text_drops_blank() {
        assert_eq!(clean_text(Some("  x ")).as_deref(), Some("x"));
        assert_eq!(clean_text(Some("   ")), None);
        assert_eq!(clean_text(None), None);
    }
}
