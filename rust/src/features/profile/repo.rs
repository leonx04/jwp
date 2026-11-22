//! Đọc / ghi hồ sơ cài đặt vào `app_settings`. Nhập chạy trong một transaction.

use std::collections::BTreeMap;

use rusqlite::Connection;

use super::logic::{allowed_keys, parse, to_json};
use crate::{core::error::AppResult, features::settings::repo as settings};

/// Kết quả nhập hồ sơ.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Record)]
pub struct ProfileImportReport {
    pub applied: i64,
    pub skipped: i64,
}

pub fn export(conn: &Connection) -> AppResult<String> {
    let mut values = BTreeMap::new();
    for key in allowed_keys() {
        if let Some(value) = settings::get(conn, key)? {
            values.insert(key.to_owned(), value);
        }
    }
    to_json(values)
}

pub fn import(conn: &Connection, json: &str, now_ms: i64) -> AppResult<ProfileImportReport> {
    let parsed = parse(json)?;
    let tx = conn.unchecked_transaction()?;
    for (key, value) in &parsed.valid {
        settings::set(&tx, key, value, now_ms)?;
    }
    tx.commit()?;
    Ok(ProfileImportReport {
        applied: i64::try_from(parsed.valid.len()).unwrap_or(i64::MAX),
        skipped: i64::try_from(parsed.skipped).unwrap_or(i64::MAX),
    })
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::core::db::open_in_memory;

    #[test]
    fn export_then_import_on_another_db() {
        let a = open_in_memory().unwrap();
        settings::set(&a, "theme", "dark", 1).unwrap();
        settings::set(&a, "accent", "#ff0000", 1).unwrap();
        settings::set(&a, "auto_backup_folder", "content://secret", 1).unwrap();
        let json = export(&a).unwrap();
        assert!(!json.contains("secret"));

        let b = open_in_memory().unwrap();
        let report = import(&b, &json, 2).unwrap();
        assert_eq!(report, ProfileImportReport { applied: 2, skipped: 0 });
        assert_eq!(settings::get(&b, "theme").unwrap().as_deref(), Some("dark"));
        assert_eq!(settings::get(&b, "auto_backup_folder").unwrap(), None);
    }

    #[test]
    fn import_ignores_bad_values_and_keeps_existing() {
        let conn = open_in_memory().unwrap();
        settings::set(&conn, "theme", "light", 1).unwrap();
        let report = import(
            &conn,
            r#"{"kind":"jwp-settings","version":1,"settings":{"theme":"neon","hide_balance":"1"}}"#,
            2,
        )
        .unwrap();
        assert_eq!(report, ProfileImportReport { applied: 1, skipped: 1 });
        assert_eq!(settings::get(&conn, "theme").unwrap().as_deref(), Some("light"));
        assert_eq!(settings::get(&conn, "hide_balance").unwrap().as_deref(), Some("1"));
    }

    #[test]
    fn invalid_file_changes_nothing() {
        let conn = open_in_memory().unwrap();
        assert!(import(&conn, "{", 1).is_err());
        assert_eq!(settings::get(&conn, "theme").unwrap(), None);
    }
}
