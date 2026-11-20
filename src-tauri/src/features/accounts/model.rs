use serde::{Deserialize, Serialize};

use crate::core::sql_enum::sql_enum;

sql_enum! {
    #[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
    #[serde(rename_all = "snake_case")]
    pub enum AccountKind {
        Cash => "cash",
        Bank => "bank",
        Ewallet => "ewallet",
        Credit => "credit",
        Other => "other",
    }
}

/// Ví kèm số dư hiện tại. Tiền là số đồng.
#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Account {
    pub id: i64,
    pub name: String,
    pub kind: AccountKind,
    pub initial_balance: i64,
    /// Số dư hiện tại = số dư ban đầu + thu − chi.
    pub balance: i64,
    pub color: Option<String>,
    pub include_in_total: bool,
    pub archived: bool,
}

/// Dữ liệu tạo hoặc sửa ví.
#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct AccountInput {
    pub name: String,
    pub kind: AccountKind,
    #[serde(default)]
    pub initial_balance: i64,
    pub color: Option<String>,
    #[serde(default = "default_true")]
    pub include_in_total: bool,
}

fn default_true() -> bool {
    true
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;

    #[test]
    fn db_text_matches_serde_name() {
        for kind in AccountKind::ALL {
            let json = serde_json::to_string(kind).unwrap();
            assert_eq!(json, format!("\"{}\"", kind.as_str()));
        }
    }

    #[test]
    fn input_defaults() {
        let input: AccountInput =
            serde_json::from_str(r#"{"name":"Ví","kind":"cash","color":null}"#).unwrap();
        assert_eq!(input.initial_balance, 0);
        assert!(input.include_in_total);
    }
}
