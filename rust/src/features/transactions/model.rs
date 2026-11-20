use crate::core::flow::Flow;

/// Giao dịch thu hoặc chi. `amount` luôn dương (đồng); chiều thu/chi nằm ở `kind`.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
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
    /// Tiêu đề ngắn (vd "Phở bò"); rỗng nếu người dùng không nhập.
    pub title: String,
}

/// Dữ liệu tạo hoặc sửa giao dịch.
#[derive(Debug, Clone, uniffi::Record)]
pub struct TransactionInput {
    pub account_id: i64,
    #[uniffi(default = None)]
    pub category_id: Option<i64>,
    pub kind: Flow,
    pub amount: i64,
    #[uniffi(default = "")]
    pub title: String,
    #[uniffi(default = None)]
    pub note: Option<String>,
    pub occurred_at: i64,
}

/// Bộ lọc danh sách giao dịch. Trường nào bỏ trống thì không lọc.
#[derive(Debug, Clone, Default, uniffi::Record)]
pub struct TransactionFilter {
    #[uniffi(default = None)]
    pub account_id: Option<i64>,
    #[uniffi(default = None)]
    pub category_id: Option<i64>,
    #[uniffi(default = None)]
    pub kind: Option<Flow>,
    /// Từ thời điểm này (bao gồm), UTC ms.
    #[uniffi(default = None)]
    pub from: Option<i64>,
    /// Đến thời điểm này (không bao gồm), UTC ms.
    #[uniffi(default = None)]
    pub to: Option<i64>,
    /// Chỉ giao dịch gắn tag này.
    #[uniffi(default = None)]
    pub tag_id: Option<i64>,
    /// Số tiền tối thiểu (bao gồm), đồng.
    #[uniffi(default = None)]
    pub min_amount: Option<i64>,
    /// Số tiền tối đa (bao gồm), đồng.
    #[uniffi(default = None)]
    pub max_amount: Option<i64>,
    /// Tìm trong tiêu đề và ghi chú (không phân biệt dấu).
    #[uniffi(default = None)]
    pub search: Option<String>,
    #[uniffi(default = None)]
    pub limit: Option<u32>,
    #[uniffi(default = None)]
    pub offset: Option<u32>,
}

/// Tổng thu và tổng chi trong một khoảng thời gian (đồng).
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Record)]
pub struct FlowSummary {
    pub income: i64,
    pub expense: i64,
}
