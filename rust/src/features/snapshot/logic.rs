//! Định dạng file sao lưu: đọc, kiểm tra. Thuần, không đụng DB.

use std::collections::BTreeMap;

use serde_json::{Map, Value};

use crate::core::error::{AppError, AppResult};

/// Dấu nhận biết file sao lưu của app này (khác `"JWP"` của app cũ).
pub const SNAPSHOT_APP: &str = "JWP-Rust";

/// Các bảng được sao lưu, cha trước con sau. Thứ tự xoá khi khôi phục là ngược lại.
pub const TABLES: [&str; 20] = [
    "app_settings",
    "accounts",
    "categories",
    "pay_envelopes",
    "people",
    "tags",
    "transactions",
    "transfers",
    "transaction_tags",
    "transaction_items",
    "budgets",
    "budget_categories",
    "budget_accounts",
    "schedules",
    "schedule_occurrences",
    "debts",
    "debt_records",
    "debt_plans",
    "goals",
    "fuel_logs",
];

/// Một dòng: tên cột → giá trị.
pub type Row = Map<String, Value>;

/// File sao lưu đã đọc.
#[derive(Debug)]
pub struct Snapshot {
    pub schema_version: i64,
    pub exported_at: i64,
    pub tables: BTreeMap<String, Vec<Row>>,
}

fn invalid(what: &str) -> AppError {
    AppError::InvalidInput(what.to_owned())
}

/// Đọc và kiểm tra file. `max_schema` là phiên bản DB cao nhất bản này hiểu: file mới hơn bị từ chối
/// để không khôi phục nhầm dữ liệu có cấu trúc lạ.
pub fn parse(text: &str, max_schema: i64) -> AppResult<Snapshot> {
    let root: Value = serde_json::from_str(text).map_err(|_| invalid("backup json"))?;
    let obj = root.as_object().ok_or_else(|| invalid("backup root"))?;
    if obj.get("app").and_then(Value::as_str) != Some(SNAPSHOT_APP) {
        return Err(invalid("backup app"));
    }
    let schema_version = obj
        .get("schemaVersion")
        .and_then(Value::as_i64)
        .ok_or_else(|| invalid("backup schema"))?;
    if !(1..=max_schema).contains(&schema_version) {
        return Err(invalid("backup schema version"));
    }
    let exported_at = obj.get("exportedAt").and_then(Value::as_i64).unwrap_or(0);
    let mut tables = BTreeMap::new();
    let raw_tables = obj
        .get("tables")
        .and_then(Value::as_object)
        .ok_or_else(|| invalid("backup tables"))?;
    for (name, rows) in raw_tables {
        let list = rows
            .as_array()
            .ok_or_else(|| invalid("backup table rows"))?;
        let mut out = Vec::with_capacity(list.len());
        for row in list {
            out.push(
                row.as_object()
                    .ok_or_else(|| invalid("backup row"))?
                    .clone(),
            );
        }
        tables.insert(name.clone(), out);
    }
    Ok(Snapshot {
        schema_version,
        exported_at,
        tables,
    })
}

/// Bảng trong file mà bản này không biết.
pub fn unknown_tables(snapshot: &Snapshot) -> Vec<String> {
    snapshot
        .tables
        .keys()
        .filter(|name| !TABLES.contains(&name.as_str()))
        .cloned()
        .collect()
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;

    fn text(app: &str, schema: i64, tables: &str) -> String {
        format!(r#"{{"app":"{app}","schemaVersion":{schema},"exportedAt":5,"tables":{tables}}}"#)
    }

    #[test]
    fn parses_valid_snapshot() {
        let s = parse(
            &text(
                "JWP-Rust",
                3,
                r#"{"accounts":[{"id":1,"name":"A"}],"xyz":[]}"#,
            ),
            10,
        )
        .unwrap();
        assert_eq!((s.schema_version, s.exported_at), (3, 5));
        assert_eq!(s.tables["accounts"].len(), 1);
        assert_eq!(unknown_tables(&s), vec!["xyz".to_owned()]);
    }

    #[test]
    fn rejects_wrong_app_future_schema_and_garbage() {
        for bad in [
            text("JWP", 3, "{}"),
            text("JWP-Rust", 99, "{}"),
            text("JWP-Rust", 0, "{}"),
            "not json".into(),
            "[]".into(),
            r#"{"app":"JWP-Rust","schemaVersion":1}"#.into(),
            text("JWP-Rust", 1, r#"{"accounts":5}"#),
            text("JWP-Rust", 1, r#"{"accounts":[5]}"#),
        ] {
            assert_eq!(
                parse(&bad, 10).unwrap_err().code(),
                "invalid_input",
                "{bad}"
            );
        }
    }

    #[test]
    fn table_order_has_parents_before_children() {
        let pos = |t: &str| TABLES.iter().position(|x| *x == t).unwrap();
        for (parent, child) in [
            ("accounts", "transactions"),
            ("categories", "transactions"),
            ("transactions", "transaction_tags"),
            ("tags", "transaction_tags"),
            ("budgets", "budget_categories"),
            ("schedules", "schedule_occurrences"),
            ("transactions", "schedule_occurrences"),
            ("people", "debts"),
            ("debts", "debt_records"),
            ("accounts", "transfers"),
        ] {
            assert!(pos(parent) < pos(child), "{parent} < {child}");
        }
    }
}
