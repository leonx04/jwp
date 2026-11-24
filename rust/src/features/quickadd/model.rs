use crate::core::flow::Flow;

/// Kết quả hiểu một câu nhập nhanh. Mọi trường chỉ là gợi ý để điền sẵn vào form.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct QuickEntry {
    /// Số tiền (đồng); `None` nếu câu không có số tiền hợp lệ.
    pub amount: Option<i64>,
    /// Phần chữ còn lại sau khi bỏ số tiền, làm tiêu đề.
    pub title: String,
    /// Thu hay chi (mặc định chi, trừ khi có dấu `+` hoặc từ khoá thu).
    pub kind: Flow,
    /// Ngày được nhắc trong câu (`YYYY-MM-DD`, giờ Việt Nam): "hôm qua", "ngày 5", "5/11", "thứ hai".
    pub date: Option<String>,
    /// Ví được nhắc trong câu (khớp nguyên tên ví).
    pub account_id: Option<i64>,
}
