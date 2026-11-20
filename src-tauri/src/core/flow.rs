//! Chiều của dòng tiền: thu hoặc chi. Dùng chung cho danh mục và giao dịch.

use serde::{Deserialize, Serialize};

use super::sql_enum::sql_enum;

sql_enum! {
    #[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
    #[serde(rename_all = "snake_case")]
    pub enum Flow {
        Income => "income",
        Expense => "expense",
    }
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;

    #[test]
    fn db_text_matches_serde_name() {
        for flow in Flow::ALL {
            let json = serde_json::to_string(flow).unwrap();
            assert_eq!(json, format!("\"{}\"", flow.as_str()));
        }
    }
}
