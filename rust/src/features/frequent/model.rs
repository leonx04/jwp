/// Một khoản chi hay lặp lại, đủ thông tin để ghi ngay bằng một chạm.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct FrequentEntry {
    /// Tiêu đề của lần gần nhất.
    pub title: String,
    /// Số tiền hay dùng (đồng).
    pub amount: i64,
    /// Ví và danh mục hay dùng.
    pub account_id: i64,
    pub category_id: Option<i64>,
    /// Số lần trong khoảng thời gian xét.
    pub uses: u32,
    /// Hôm nay đã ghi khoản này rồi (để người dùng khỏi ghi trùng).
    pub done_today: bool,
}
