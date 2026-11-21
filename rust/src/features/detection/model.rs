use crate::core::flow::Flow;

/// Một khoản có vẻ lặp hằng tháng, gợi ý biến thành lịch định kỳ.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct RecurringSuggestion {
    pub title: String,
    pub flow: Flow,
    /// Số tiền của lần gần nhất.
    pub amount: i64,
    pub account_id: i64,
    pub category_id: Option<i64>,
    /// Ngày trong tháng của lần gần nhất (gợi ý làm ngày lặp).
    pub day_of_month: u32,
    /// Số lần đã thấy.
    pub occurrences: u32,
    /// Ngày gần nhất `YYYY-MM-DD`.
    pub last_date: String,
}
