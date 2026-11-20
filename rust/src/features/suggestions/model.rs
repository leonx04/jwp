use crate::core::flow::Flow;

/// Một tiêu đề đã dùng trước đây, kèm giá trị gần nhất để điền sẵn.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct TitleSuggestion {
    pub title: String,
    pub kind: Flow,
    /// Số tiền của lần dùng gần nhất.
    pub amount: i64,
    pub account_id: i64,
    pub category_id: Option<i64>,
    /// Số lần tiêu đề này xuất hiện (cùng loại thu/chi).
    pub uses: i64,
}
