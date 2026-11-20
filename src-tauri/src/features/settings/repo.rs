//! Truy vấn SQL cho `app_settings`.

use rusqlite::{Connection, OptionalExtension, params};

use crate::core::error::{AppError, AppResult};

/// Độ dài tối đa của khoá và giá trị, tránh ghi dữ liệu rác.
const MAX_KEY_LEN: usize = 64;
const MAX_VALUE_LEN: usize = 4096;

pub fn get(conn: &Connection, key: &str) -> AppResult<Option<String>> {
    Ok(conn
        .query_row(
            "SELECT value FROM app_settings WHERE key = ?1",
            params![key],
            |row| row.get(0),
        )
        .optional()?)
}

pub fn set(conn: &Connection, key: &str, value: &str, now_ms: i64) -> AppResult<()> {
    if key.is_empty() || key.len() > MAX_KEY_LEN || value.len() > MAX_VALUE_LEN {
        return Err(AppError::InvalidInput("setting key/value size".into()));
    }
    conn.execute(
        "INSERT INTO app_settings (key, value, updated_at) VALUES (?1, ?2, ?3)
         ON CONFLICT(key) DO UPDATE SET value = excluded.value, updated_at = excluded.updated_at",
        params![key, value, now_ms],
    )?;
    Ok(())
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::core::db::open_in_memory;

    #[test]
    fn missing_key_is_none() {
        let conn = open_in_memory().unwrap();
        assert_eq!(get(&conn, "language").unwrap(), None);
    }

    #[test]
    fn set_then_get_and_overwrite() {
        let conn = open_in_memory().unwrap();
        set(&conn, "language", "vi", 1).unwrap();
        assert_eq!(get(&conn, "language").unwrap().as_deref(), Some("vi"));
        set(&conn, "language", "en", 1).unwrap();
        assert_eq!(get(&conn, "language").unwrap().as_deref(), Some("en"));
    }

    #[test]
    fn rejects_empty_or_oversized() {
        let conn = open_in_memory().unwrap();
        assert!(set(&conn, "", "x", 1).is_err());
        assert!(set(&conn, &"k".repeat(MAX_KEY_LEN + 1), "x", 1).is_err());
        assert!(set(&conn, "k", &"v".repeat(MAX_VALUE_LEN + 1), 1).is_err());
    }

    #[test]
    fn sql_injection_is_just_data() {
        let conn = open_in_memory().unwrap();
        set(&conn, "k'; DROP TABLE app_settings;--", "x", 1).unwrap();
        assert_eq!(
            get(&conn, "k'; DROP TABLE app_settings;--")
                .unwrap()
                .as_deref(),
            Some("x")
        );
    }
}
