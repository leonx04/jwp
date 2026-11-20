use serde::{Deserialize, Serialize};

/// Một lần chuyển tiền. Ví nguồn bị trừ `amount + fee`, ví đích được cộng `amount`.
#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Transfer {
    pub id: i64,
    pub from_account_id: i64,
    pub to_account_id: i64,
    pub amount: i64,
    /// Phí chuyển (đồng), 0 nếu không mất phí.
    pub fee: i64,
    pub note: Option<String>,
    /// UTC mili-giây.
    pub occurred_at: i64,
}

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct TransferInput {
    pub from_account_id: i64,
    pub to_account_id: i64,
    pub amount: i64,
    #[serde(default)]
    pub fee: i64,
    pub note: Option<String>,
    pub occurred_at: i64,
}

#[derive(Debug, Clone, Default, Deserialize)]
#[serde(rename_all = "camelCase", default)]
pub struct TransferFilter {
    /// Lấy các lần chuyển đi hoặc đến ví này.
    pub account_id: Option<i64>,
    pub from: Option<i64>,
    pub to: Option<i64>,
    pub limit: Option<u32>,
    pub offset: Option<u32>,
}

/// Cặp ví hay chuyển, dùng để gợi ý nhanh ("MB → Momo").
#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct TransferPair {
    pub from_account_id: i64,
    pub to_account_id: i64,
    pub count: i64,
}
