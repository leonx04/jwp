/// Một lần chuyển tiền. Ví nguồn bị trừ `amount + fee`, ví đích được cộng `amount`.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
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
    /// Tiêu đề ngắn; rỗng nếu không nhập.
    pub title: String,
}

/// Dữ liệu tạo hoặc sửa lần chuyển tiền.
#[derive(Debug, Clone, uniffi::Record)]
pub struct TransferInput {
    pub from_account_id: i64,
    pub to_account_id: i64,
    pub amount: i64,
    #[uniffi(default = 0)]
    pub fee: i64,
    #[uniffi(default = "")]
    pub title: String,
    #[uniffi(default = None)]
    pub note: Option<String>,
    pub occurred_at: i64,
}

/// Bộ lọc danh sách chuyển tiền. Trường nào bỏ trống thì không lọc.
#[derive(Debug, Clone, Default, uniffi::Record)]
pub struct TransferFilter {
    /// Lấy các lần chuyển đi hoặc đến ví này.
    #[uniffi(default = None)]
    pub account_id: Option<i64>,
    #[uniffi(default = None)]
    pub from: Option<i64>,
    #[uniffi(default = None)]
    pub to: Option<i64>,
    #[uniffi(default = None)]
    pub limit: Option<u32>,
    #[uniffi(default = None)]
    pub offset: Option<u32>,
}

/// Cặp ví hay chuyển, dùng để gợi ý nhanh ("MB → Momo").
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct TransferPair {
    pub from_account_id: i64,
    pub to_account_id: i64,
    pub count: i64,
}
