//! Kiểu dữ liệu ảnh đính kèm.

/// Một ảnh đính kèm của một giao dịch.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct Attachment {
    pub id: i64,
    pub transaction_id: i64,
    /// Tên file (không có thư mục) trong thư mục ảnh đính kèm của app.
    pub file_name: String,
    pub created_at: i64,
}
