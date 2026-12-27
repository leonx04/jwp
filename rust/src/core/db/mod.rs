//! Mở SQLite và chạy migration. Phiên bản schema lưu bằng `PRAGMA user_version`.

use std::path::Path;

use rusqlite::Connection;

use super::error::{AppError, AppResult};

/// Danh sách migration theo thứ tự. KHÔNG sửa migration đã phát hành, chỉ thêm mới.
const MIGRATIONS: &[&str] = &[
    include_str!("../../../migrations/0001_init.sql"),
    include_str!("../../../migrations/0002_accounts_transactions.sql"),
    include_str!("../../../migrations/0003_transfers.sql"),
    include_str!("../../../migrations/0004_legacy_ids.sql"),
    include_str!("../../../migrations/0005_titles_search_credit.sql"),
    include_str!("../../../migrations/0006_tags.sql"),
    include_str!("../../../migrations/0007_budgets.sql"),
    include_str!("../../../migrations/0008_icons.sql"),
    include_str!("../../../migrations/0009_schedules.sql"),
    include_str!("../../../migrations/0010_debts.sql"),
    include_str!("../../../migrations/0011_goals.sql"),
    include_str!("../../../migrations/0012_fuel.sql"),
    include_str!("../../../migrations/0013_debt_plans.sql"),
    include_str!("../../../migrations/0014_pay_envelopes.sql"),
    include_str!("../../../migrations/0015_transaction_items.sql"),
    include_str!("../../../migrations/0016_credit_statement_overrides.sql"),
    include_str!("../../../migrations/0017_attachments.sql"),
];

/// Mở (hoặc tạo) file DB rồi chạy các migration còn thiếu.
pub fn open(path: &Path) -> AppResult<Connection> {
    let mut conn = Connection::open(path)?;
    prepare(&mut conn)?;
    Ok(conn)
}

/// DB trong bộ nhớ, dùng cho test.
#[cfg(test)]
pub fn open_in_memory() -> AppResult<Connection> {
    let mut conn = Connection::open_in_memory()?;
    prepare(&mut conn)?;
    Ok(conn)
}

fn prepare(conn: &mut Connection) -> AppResult<()> {
    conn.pragma_update(None, "foreign_keys", "ON")?;
    conn.pragma_update(None, "journal_mode", "WAL")?;
    migrate(conn)
}

/// Chạy mỗi migration trong một transaction; lỗi giữa chừng thì không đổi gì.
fn migrate(conn: &mut Connection) -> AppResult<()> {
    let current: i64 = conn.pragma_query_value(None, "user_version", |r| r.get(0))?;
    let current = usize::try_from(current).unwrap_or(usize::MAX);
    if current > MIGRATIONS.len() {
        return Err(AppError::Internal(format!(
            "DB version {current} is newer than app ({})",
            MIGRATIONS.len()
        )));
    }
    for (index, sql) in MIGRATIONS.iter().enumerate().skip(current) {
        let tx = conn.transaction()?;
        tx.execute_batch(sql)?;
        tx.pragma_update(
            None,
            "user_version",
            i64::try_from(index + 1).unwrap_or(i64::MAX),
        )?;
        tx.commit()?;
    }
    Ok(())
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;

    #[test]
    fn migrations_apply_and_set_version() {
        let conn = open_in_memory().unwrap();
        let version: i64 = conn
            .pragma_query_value(None, "user_version", |r| r.get(0))
            .unwrap();
        assert_eq!(version, MIGRATIONS.len() as i64);
    }

    #[test]
    fn migrate_is_idempotent() {
        let mut conn = open_in_memory().unwrap();
        migrate(&mut conn).unwrap();
        migrate(&mut conn).unwrap();
        let count: i64 = conn
            .query_row(
                "SELECT COUNT(*) FROM sqlite_master WHERE name = 'app_settings'",
                [],
                |r| r.get(0),
            )
            .unwrap();
        assert_eq!(count, 1);
    }

    #[test]
    fn refuses_newer_database() {
        let mut conn = Connection::open_in_memory().unwrap();
        conn.pragma_update(None, "user_version", MIGRATIONS.len() as i64 + 1)
            .unwrap();
        assert!(migrate(&mut conn).is_err());
    }
}
