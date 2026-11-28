//! Kiểu dữ liệu của các món trong hoá đơn.

use crate::core::flow::Flow;

/// Một món trong khoản chi. `quantity_milli` = số lượng × 1000 (để ghi được 0,5 kg).
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct LineItem {
    pub name: String,
    pub quantity_milli: i64,
    /// Thành tiền của dòng (đồng), không phải đơn giá.
    pub amount: i64,
}

/// Các món đọc được từ một hoá đơn.
#[derive(Debug, Clone, Default, PartialEq, Eq, uniffi::Record)]
pub struct ParsedItems {
    pub items: Vec<LineItem>,
    /// Tổng thành tiền các món.
    pub items_total: i64,
    /// Tên nơi bán đọc được trên hoá đơn.
    pub store: Option<String>,
}

/// Một thứ đã mua, gộp theo tên.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct PurchasedItem {
    /// Tên của lần mua gần nhất.
    pub name: String,
    /// Khoá gộp (tên đã bỏ dấu).
    pub name_key: String,
    /// Số lần mua (số hoá đơn có món này).
    pub times: u32,
    pub quantity_milli: i64,
    pub total: i64,
    pub last_at: i64,
    /// Đơn giá lần mua gần nhất.
    pub last_unit_price: i64,
}

/// Một lần mua của một món.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct ItemPurchase {
    pub transaction_id: i64,
    pub occurred_at: i64,
    /// Tiêu đề khoản chi (thường là cửa hàng).
    pub store: String,
    pub name: String,
    pub quantity_milli: i64,
    pub amount: i64,
    pub unit_price: i64,
    pub kind: Flow,
}

/// Cách xếp danh sách món đã mua.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum ItemSort {
    /// Mua nhiều lần nhất.
    Times,
    /// Tốn nhiều tiền nhất.
    Money,
}
