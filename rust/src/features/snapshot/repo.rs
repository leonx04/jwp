//! Xuất và khôi phục toàn bộ dữ liệu.

use rusqlite::{
    Connection,
    types::{Value as SqlValue, ValueRef},
};
use serde_json::{Map, Number, Value};

use super::{
    logic::{Row, SNAPSHOT_APP, TABLES, parse, unknown_tables},
    model::{RestoreReport, SnapshotPreview, TableCount},
};
use crate::core::error::{AppError, AppResult};

/// Phiên bản schema hiện tại của DB.
fn schema_version(conn: &Connection) -> AppResult<i64> {
    Ok(conn.pragma_query_value(None, "user_version", |r| r.get(0))?)
}

/// Tên các cột của một bảng (tên bảng chỉ lấy từ danh sách cố định `TABLES`).
fn columns(conn: &Connection, table: &str) -> AppResult<Vec<String>> {
    let mut stmt = conn.prepare(&format!("PRAGMA table_info({table})"))?;
    let names = stmt
        .query_map([], |r| r.get::<_, String>(1))?
        .collect::<Result<Vec<_>, _>>()?;
    Ok(names)
}

fn to_json(value: ValueRef<'_>) -> Value {
    match value {
        ValueRef::Null | ValueRef::Blob(_) => Value::Null,
        ValueRef::Integer(i) => Value::Number(i.into()),
        ValueRef::Real(f) => Number::from_f64(f).map_or(Value::Null, Value::Number),
        ValueRef::Text(bytes) => Value::String(String::from_utf8_lossy(bytes).into_owned()),
    }
}

fn dump_table(conn: &Connection, table: &str) -> AppResult<Vec<Row>> {
    let cols = columns(conn, table)?;
    let mut stmt = conn.prepare(&format!("SELECT * FROM {table} ORDER BY rowid"))?;
    let rows = stmt
        .query_map([], |r| {
            let mut row = Map::new();
            for (i, name) in cols.iter().enumerate() {
                row.insert(name.clone(), to_json(r.get_ref(i)?));
            }
            Ok(row)
        })?
        .collect::<Result<Vec<_>, _>>()?;
    Ok(rows)
}

/// Toàn bộ dữ liệu thành một chuỗi JSON.
pub fn export(conn: &Connection, now_ms: i64) -> AppResult<String> {
    let mut tables = Map::new();
    for table in TABLES {
        let rows = dump_table(conn, table)?;
        tables.insert(
            table.to_owned(),
            Value::Array(rows.into_iter().map(Value::Object).collect()),
        );
    }
    let mut root = Map::new();
    root.insert("app".into(), Value::String(SNAPSHOT_APP.into()));
    root.insert(
        "schemaVersion".into(),
        Value::Number(schema_version(conn)?.into()),
    );
    root.insert("exportedAt".into(), Value::Number(now_ms.into()));
    root.insert("tables".into(), Value::Object(tables));
    serde_json::to_string(&Value::Object(root)).map_err(|e| AppError::Internal(e.to_string()))
}

/// Xem trước file: số dòng từng bảng, không đụng DB.
pub fn preview(conn: &Connection, text: &str) -> AppResult<SnapshotPreview> {
    let snapshot = parse(text, schema_version(conn)?)?;
    let mut tables = Vec::new();
    let mut total = 0u32;
    for table in TABLES {
        let rows = snapshot.tables.get(table).map_or(0, Vec::len);
        let rows = u32::try_from(rows).unwrap_or(u32::MAX);
        total = total.saturating_add(rows);
        tables.push(TableCount {
            name: table.to_owned(),
            rows,
        });
    }
    Ok(SnapshotPreview {
        schema_version: snapshot.schema_version,
        exported_at: snapshot.exported_at,
        tables,
        total_rows: total,
    })
}

fn to_sql(value: &Value) -> AppResult<SqlValue> {
    Ok(match value {
        Value::Null => SqlValue::Null,
        Value::Bool(b) => SqlValue::Integer(i64::from(*b)),
        Value::Number(n) => match n.as_i64() {
            Some(i) => SqlValue::Integer(i),
            None => SqlValue::Real(
                n.as_f64()
                    .ok_or_else(|| AppError::InvalidInput("number".into()))?,
            ),
        },
        Value::String(s) => SqlValue::Text(s.clone()),
        Value::Array(_) | Value::Object(_) => {
            return Err(AppError::InvalidInput("cell value".into()));
        }
    })
}

/// Khôi phục: **thay thế** toàn bộ dữ liệu hiện có bằng nội dung file. Làm trong một giao dịch:
/// lỗi ở bất kỳ dòng nào thì DB giữ nguyên như cũ.
pub fn restore(conn: &Connection, text: &str) -> AppResult<RestoreReport> {
    let snapshot = parse(text, schema_version(conn)?)?;
    let tx = conn.unchecked_transaction()?;
    for table in TABLES.iter().rev() {
        tx.execute(&format!("DELETE FROM {table}"), [])?;
    }
    let mut restored = 0u32;
    for table in TABLES {
        let Some(rows) = snapshot.tables.get(table) else {
            continue;
        };
        let known = columns(&tx, table)?;
        for row in rows {
            // Chỉ nhận cột có thật trong bảng: file lạ không thể chèn tên cột tuỳ ý vào câu lệnh
            let cells: Vec<(&String, &Value)> =
                row.iter().filter(|(k, _)| known.contains(k)).collect();
            if cells.is_empty() {
                continue;
            }
            let names = cells
                .iter()
                .map(|(k, _)| k.as_str())
                .collect::<Vec<_>>()
                .join(", ");
            let marks = vec!["?"; cells.len()].join(", ");
            let params = cells
                .iter()
                .map(|(_, v)| to_sql(v))
                .collect::<AppResult<Vec<_>>>()?;
            tx.execute(
                &format!("INSERT INTO {table} ({names}) VALUES ({marks})"),
                rusqlite::params_from_iter(params),
            )?;
            restored = restored.saturating_add(1);
        }
    }
    tx.commit()?;
    Ok(RestoreReport {
        restored_rows: restored,
        ignored_tables: unknown_tables(&snapshot),
    })
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::core::db::open_in_memory;

    /// DB có dữ liệu ở đủ các bảng chính, kể cả tham chiếu chéo.
    fn populated() -> Connection {
        let conn = open_in_memory().unwrap();
        let run = |sql: &str| conn.execute(sql, []).unwrap();
        run(
            "INSERT INTO accounts (name, kind, initial_balance, icon, created_at, updated_at) VALUES ('Ví', 'cash', 1000, 'wallet', 1, 1), ('Bank', 'bank', 0, NULL, 1, 1)",
        );
        run(
            "INSERT INTO categories (name, kind, created_at, updated_at) VALUES ('Cà phê', 'expense', 1, 1)",
        );
        run(
            "INSERT INTO tags (name, name_key, created_at, updated_at) VALUES ('Du lịch', 'du lich', 1, 1)",
        );
        run(
            "INSERT INTO transactions (account_id, category_id, kind, amount, occurred_at, title, title_key, search_key, created_at, updated_at) VALUES (1, (SELECT id FROM categories WHERE name = 'Cà phê'), 'expense', 50000, 1700000000000, 'Phở', 'pho', 'pho', 1, 1)",
        );
        run("INSERT INTO transaction_tags (transaction_id, tag_id) VALUES (1, 1)");
        run(
            "INSERT INTO transfers (from_account_id, to_account_id, amount, fee, occurred_at, created_at, updated_at) VALUES (1, 2, 300, 5, 1700000000001, 1, 1)",
        );
        run(
            "INSERT INTO budgets (name, amount, created_at, updated_at) VALUES ('Ăn', 3000000, 1, 1)",
        );
        run("INSERT INTO budget_accounts (budget_id, account_id) VALUES (1, 1)");
        run(
            "INSERT INTO schedules (kind, amount, account_id, title, title_key, start_date, frequency, created_at, updated_at) VALUES ('expense', 5000000, 1, 'Nhà', 'nha', '2026-11-05', 'monthly', 1, 1)",
        );
        run(
            "INSERT INTO schedule_occurrences (schedule_id, due_date, status, transaction_id, updated_at) VALUES (1, '2026-11-05', 'paid', 1, 1)",
        );
        run(
            "INSERT INTO people (name, name_key, created_at, updated_at) VALUES ('An', 'an', 1, 1)",
        );
        run(
            "INSERT INTO debts (person_id, direction, amount, occurred_at, created_at, updated_at) VALUES (1, 'lent', 100, 1, 1, 1)",
        );
        run(
            "INSERT INTO debt_records (debt_id, type, amount, occurred_at, created_at, updated_at) VALUES (1, 'repay', 30, 2, 1, 1)",
        );
        run("INSERT INTO app_settings (key, value, updated_at) VALUES ('theme', 'dark', 1)");
        conn
    }

    fn strip_time(json: &str) -> Value {
        let mut v: Value = serde_json::from_str(json).unwrap();
        v["exportedAt"] = Value::Null;
        v
    }

    #[test]
    fn export_then_restore_into_empty_db_reproduces_everything() {
        let source = populated();
        let json = export(&source, 99).unwrap();
        let target = open_in_memory().unwrap();
        let report = restore(&target, &json).unwrap();
        assert!(report.ignored_tables.is_empty());
        assert!(report.restored_rows > 20);
        assert_eq!(strip_time(&export(&target, 99).unwrap()), strip_time(&json));
    }

    #[test]
    fn restore_replaces_existing_data_and_keeps_foreign_keys_valid() {
        let source = populated();
        let json = export(&source, 1).unwrap();
        let target = open_in_memory().unwrap();
        target
            .execute("INSERT INTO accounts (name, kind, created_at, updated_at) VALUES ('Cũ', 'cash', 1, 1)", [])
            .unwrap();
        restore(&target, &json).unwrap();
        let names: Vec<String> = target
            .prepare("SELECT name FROM accounts ORDER BY id")
            .unwrap()
            .query_map([], |r| r.get(0))
            .unwrap()
            .collect::<Result<_, _>>()
            .unwrap();
        assert_eq!(names, ["Ví", "Bank"]);
        let violations: i64 = target
            .query_row("SELECT COUNT(*) FROM pragma_foreign_key_check", [], |r| {
                r.get(0)
            })
            .unwrap();
        assert_eq!(violations, 0);
        // dữ liệu liên kết còn nguyên
        let tagged: i64 = target
            .query_row("SELECT COUNT(*) FROM transaction_tags", [], |r| r.get(0))
            .unwrap();
        assert_eq!(tagged, 1);
    }

    #[test]
    fn restored_db_keeps_working_for_new_rows() {
        let source = populated();
        let json = export(&source, 1).unwrap();
        let target = open_in_memory().unwrap();
        restore(&target, &json).unwrap();
        target
            .execute("INSERT INTO accounts (name, kind, created_at, updated_at) VALUES ('Mới', 'cash', 1, 1)", [])
            .unwrap();
        let id: i64 = target
            .query_row("SELECT MAX(id) FROM accounts", [], |r| r.get(0))
            .unwrap();
        assert_eq!(id, 3); // không đụng mã cũ
    }

    #[test]
    fn preview_counts_rows_without_touching_the_database() {
        let source = populated();
        let json = export(&source, 42).unwrap();
        let target = open_in_memory().unwrap();
        let p = preview(&target, &json).unwrap();
        assert_eq!(p.exported_at, 42);
        let accounts = p.tables.iter().find(|t| t.name == "accounts").unwrap();
        assert_eq!(accounts.rows, 2);
        assert_eq!(p.total_rows, p.tables.iter().map(|t| t.rows).sum::<u32>());
        let n: i64 = target
            .query_row("SELECT COUNT(*) FROM accounts", [], |r| r.get(0))
            .unwrap();
        assert_eq!(n, 0);
    }

    #[test]
    fn failed_restore_leaves_existing_data_untouched() {
        let target = populated();
        // dòng giao dịch trỏ tới ví không tồn tại → vi phạm khoá ngoại giữa chừng
        let bad = r#"{"app":"JWP-Rust","schemaVersion":1,"exportedAt":1,"tables":{
            "accounts":[{"id":1,"name":"A","kind":"cash","created_at":1,"updated_at":1}],
            "transactions":[{"id":1,"account_id":999,"kind":"expense","amount":5,"occurred_at":1,"created_at":1,"updated_at":1}]}}"#;
        assert!(restore(&target, bad).is_err());
        let accounts: i64 = target
            .query_row("SELECT COUNT(*) FROM accounts", [], |r| r.get(0))
            .unwrap();
        assert_eq!(accounts, 2); // dữ liệu cũ còn nguyên
        let txs: i64 = target
            .query_row("SELECT COUNT(*) FROM transactions", [], |r| r.get(0))
            .unwrap();
        assert_eq!(txs, 1);
    }

    #[test]
    fn unknown_tables_and_columns_are_ignored_safely() {
        let target = open_in_memory().unwrap();
        let text = r#"{"app":"JWP-Rust","schemaVersion":1,"exportedAt":1,"tables":{
            "evil":[{"x":1}],
            "accounts":[{"id":1,"name":"A","kind":"cash","created_at":1,"updated_at":1,"name) VALUES ('x'); DROP TABLE accounts; --":"y"}]}}"#;
        let report = restore(&target, text).unwrap();
        assert_eq!(report.ignored_tables, vec!["evil".to_owned()]);
        assert_eq!(report.restored_rows, 1);
        let n: i64 = target
            .query_row("SELECT COUNT(*) FROM accounts", [], |r| r.get(0))
            .unwrap();
        assert_eq!(n, 1);
    }

    #[test]
    fn rejects_old_app_files_and_nested_cells() {
        let target = open_in_memory().unwrap();
        assert!(restore(&target, r#"{"app":"JWP","schemaVersion":1,"data":{}}"#).is_err());
        let nested = r#"{"app":"JWP-Rust","schemaVersion":1,"exportedAt":1,"tables":{"accounts":[{"id":1,"name":{"a":1}}]}}"#;
        assert_eq!(
            restore(&target, nested).unwrap_err().code(),
            "invalid_input"
        );
    }

    #[test]
    fn unicode_and_floats_roundtrip() {
        let source = open_in_memory().unwrap();
        source
            .execute("INSERT INTO accounts (name, kind, created_at, updated_at) VALUES ('Tiền mặt — ví 💰', 'cash', 1, 1)", [])
            .unwrap();
        let json = export(&source, 1).unwrap();
        let target = open_in_memory().unwrap();
        restore(&target, &json).unwrap();
        let name: String = target
            .query_row("SELECT name FROM accounts", [], |r| r.get(0))
            .unwrap();
        assert_eq!(name, "Tiền mặt — ví 💰");
    }
}
