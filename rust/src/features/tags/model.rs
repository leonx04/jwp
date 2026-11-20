/// Một tag kèm số giao dịch đang dùng nó.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct Tag {
    pub id: i64,
    pub name: String,
    pub color: Option<String>,
    /// Số giao dịch đang gắn tag này.
    pub usage_count: i64,
}

/// Dữ liệu tạo hoặc sửa tag.
#[derive(Debug, Clone, uniffi::Record)]
pub struct TagInput {
    pub name: String,
    #[uniffi(default = None)]
    pub color: Option<String>,
}
