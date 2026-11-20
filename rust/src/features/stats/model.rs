/// Tổng tiền của một danh mục trong một khoảng thời gian.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct CategoryTotal {
    /// `None` = giao dịch chưa có danh mục.
    pub category_id: Option<i64>,
    pub amount: i64,
    /// Số giao dịch.
    pub count: i64,
}

/// Tổng thu và chi của một tháng dương lịch (giờ Việt Nam).
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Record)]
pub struct MonthTotal {
    pub year: i32,
    /// 1–12.
    pub month: u32,
    pub income: i64,
    pub expense: i64,
}
