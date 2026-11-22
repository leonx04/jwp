//! Quy tắc: khoá nào được phép xuất / nhập và giá trị nào hợp lệ. Thuần, không đụng DB.

use std::collections::BTreeMap;

use serde::{Deserialize, Serialize};

use crate::core::{
    error::{AppError, AppResult},
    validate::check_color,
};

/// Dấu hiệu nhận biết file hồ sơ cài đặt.
pub const PROFILE_KIND: &str = "jwp-settings";
pub const PROFILE_VERSION: i64 = 1;

const FLAG_VALUES: &[&str] = &["0", "1"];
const THEMES: &[&str] = &["system", "light", "dark"];
const CURRENCIES: &[&str] = &[
    "vnd_sign", "vnd_short", "vnd_code", "usd", "eur", "jpy", "krw",
];

/// Cách kiểm tra giá trị của một khoá.
#[derive(Clone, Copy)]
enum Rule {
    OneOf(&'static [&'static str]),
    /// Màu `#rrggbb`, hoặc rỗng = màu mặc định.
    ColorOrEmpty,
    /// Giờ `HH:MM`.
    Time,
    /// Số nguyên trong khoảng.
    Range(i64, i64),
}

/// Mọi khoá được phép có trong hồ sơ. Khoá nằm ngoài danh sách này bị bỏ qua khi nhập.
const ALLOWED: &[(&str, Rule)] = &[
    ("theme", Rule::OneOf(THEMES)),
    ("hide_balance", Rule::OneOf(FLAG_VALUES)),
    ("currency", Rule::OneOf(CURRENCIES)),
    ("accent", Rule::ColorOrEmpty),
    ("notify_enabled", Rule::OneOf(FLAG_VALUES)),
    ("notify_time", Rule::Time),
    ("notify_days_before", Rule::Range(0, 7)),
    ("notify_payments", Rule::OneOf(FLAG_VALUES)),
    ("notify_income", Rule::OneOf(FLAG_VALUES)),
    ("notify_overdue", Rule::OneOf(FLAG_VALUES)),
    ("notify_debts", Rule::OneOf(FLAG_VALUES)),
    ("notify_budgets", Rule::OneOf(FLAG_VALUES)),
];

/// Danh sách khoá được phép (để đọc từ DB khi xuất).
pub fn allowed_keys() -> impl Iterator<Item = &'static str> {
    ALLOWED.iter().map(|(k, _)| *k)
}

fn is_time(value: &str) -> bool {
    let Some((h, m)) = value.split_once(':') else {
        return false;
    };
    value.len() == 5
        && h.len() == 2
        && m.len() == 2
        && h.parse::<u32>().is_ok_and(|h| h < 24)
        && m.parse::<u32>().is_ok_and(|m| m < 60)
}

/// Giá trị có hợp lệ với khoá không. Khoá lạ → `false`.
pub fn is_valid(key: &str, value: &str) -> bool {
    let Some((_, rule)) = ALLOWED.iter().find(|(k, _)| *k == key) else {
        return false;
    };
    match rule {
        Rule::OneOf(options) => options.contains(&value),
        Rule::ColorOrEmpty => value.is_empty() || check_color(Some(value)).is_ok(),
        Rule::Time => is_time(value),
        Rule::Range(lo, hi) => value.parse::<i64>().is_ok_and(|n| (*lo..=*hi).contains(&n)),
    }
}

#[derive(Debug, Serialize, Deserialize)]
pub struct Profile {
    pub kind: String,
    pub version: i64,
    #[serde(default)]
    pub settings: BTreeMap<String, String>,
}

/// Dựng file hồ sơ từ các cặp khoá-giá trị đang có (chỉ giữ khoá được phép và hợp lệ).
pub fn to_json(values: BTreeMap<String, String>) -> AppResult<String> {
    let settings = values.into_iter().filter(|(k, v)| is_valid(k, v)).collect();
    serde_json::to_string_pretty(&Profile {
        kind: PROFILE_KIND.to_owned(),
        version: PROFILE_VERSION,
        settings,
    })
    .map_err(|e| AppError::Internal(format!("profile json: {e}")))
}

/// Kết quả đọc file: các cặp hợp lệ và số mục bị bỏ qua (khoá lạ hoặc giá trị sai).
pub struct ParsedProfile {
    pub valid: Vec<(String, String)>,
    pub skipped: usize,
}

pub fn parse(json: &str) -> AppResult<ParsedProfile> {
    let profile: Profile = serde_json::from_str(json)
        .map_err(|e| AppError::InvalidInput(format!("profile json: {e}")))?;
    if profile.kind != PROFILE_KIND {
        return Err(AppError::InvalidInput("not a settings profile".into()));
    }
    if profile.version > PROFILE_VERSION {
        return Err(AppError::InvalidInput(format!(
            "profile v{} is newer than supported v{PROFILE_VERSION}",
            profile.version
        )));
    }
    let (valid, bad): (Vec<_>, Vec<_>) = profile
        .settings
        .into_iter()
        .partition(|(k, v)| is_valid(k, v));
    Ok(ParsedProfile {
        valid,
        skipped: bad.len(),
    })
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;

    #[test]
    fn validates_each_rule() {
        assert!(is_valid("theme", "dark"));
        assert!(!is_valid("theme", "neon"));
        assert!(is_valid("accent", ""));
        assert!(is_valid("accent", "#4f46e5"));
        assert!(!is_valid("accent", "xanh"));
        assert!(is_valid("notify_time", "09:30"));
        assert!(!is_valid("notify_time", "9:30"));
        assert!(!is_valid("notify_time", "24:00"));
        assert!(!is_valid("notify_time", "09:60"));
        assert!(is_valid("notify_days_before", "7"));
        assert!(!is_valid("notify_days_before", "8"));
        assert!(!is_valid("notify_days_before", "-1"));
        assert!(!is_valid("notify_days_before", "ba"));
        assert!(is_valid("currency", "usd"));
        assert!(!is_valid("currency", "btc"));
    }

    #[test]
    fn sensitive_and_unknown_keys_are_never_allowed() {
        for key in ["app_lock_pin", "auto_backup_folder", "last_backup_at", "x"] {
            assert!(!is_valid(key, "1"), "{key}");
            assert!(allowed_keys().all(|k| k != key));
        }
    }

    #[test]
    fn export_keeps_only_valid_allowed_pairs() {
        let json = to_json(BTreeMap::from([
            ("theme".into(), "dark".into()),
            ("app_lock_pin".into(), "123456".into()),
            ("currency".into(), "btc".into()),
        ]))
        .unwrap();
        assert!(json.contains("dark"));
        assert!(!json.contains("123456"));
        assert!(!json.contains("btc"));
    }

    #[test]
    fn parse_round_trip_and_counts_skipped() {
        let parsed = parse(
            r##"{"kind":"jwp-settings","version":1,"settings":
                {"theme":"light","currency":"btc","zzz":"1","accent":"#112233"}}"##,
        )
        .unwrap();
        assert_eq!(parsed.valid.len(), 2);
        assert_eq!(parsed.skipped, 2);
    }

    #[test]
    fn rejects_wrong_kind_bad_json_and_newer_version() {
        assert!(parse("không phải json").is_err());
        assert!(parse(r#"{"kind":"jwp-backup","version":1}"#).is_err());
        assert!(parse(r#"{"kind":"jwp-settings","version":99}"#).is_err());
        assert!(parse(r#"{"kind":"jwp-settings","version":1}"#)
            .unwrap()
            .valid
            .is_empty());
    }
}
