use serde::{Deserialize, Serialize};

use crate::core::flow::Flow;

/// Giao dịch thu hoặc chi. `amount` luôn dương (đồng); chiều thu/chi nằm ở `kind`.
#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Transaction {
    pub id: i64,
    pub account_id: i64,
    pub category_id: Option<i64>,
    pub kind: Flow,
    pub amount: i64,
    pub note: Option<String>,
    /// Thời điểm xảy ra, UTC mili-giây.
    pub occurred_at: i64,
    /// Giao dịch sinh ra khi điều chỉnh số dư; thống kê nên bỏ qua loại này.
    pub is_adjustment: bool,
}

/// Dữ liệu tạo hoặc sửa giao dịch.
#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct TransactionInput {
    pub account_id: i64,
    pub category_id: Option<i64>,
    pub kind: Flow,
    pub amount: i64,
    pub note: Option<String>,
    pub occurred_at: i64,
}

/// Bộ lọc danh sách giao dịch. Trường nào bỏ trống thì không lọc.
#[derive(Debug, Clone, Default, Deserialize)]
#[serde(rename_all = "camelCase", default)]
pub struct TransactionFilter {
    pub account_id: Option<i64>,
    pub category_id: Option<i64>,
    pub kind: Option<Flow>,
    /// Từ thời điểm này (bao gồm), UTC ms.
    pub from: Option<i64>,
    /// Đến thời điểm này (không bao gồm), UTC ms.
    pub to: Option<i64>,
    /// Tìm trong ghi chú.
    pub search: Option<String>,
    pub limit: Option<u32>,
    pub offset: Option<u32>,
}
