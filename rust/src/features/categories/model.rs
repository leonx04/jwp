use crate::core::flow::Flow;

/// Danh mục thu/chi. Danh mục mặc định có `key` (giao diện dịch theo key);
/// danh mục người dùng tự tạo có `name`.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct Category {
    pub id: i64,
    pub key: Option<String>,
    pub name: Option<String>,
    pub kind: Flow,
    pub color: Option<String>,
    pub archived: bool,
    /// Khoá biểu tượng; `None` = mặc định theo khoá / chiều của danh mục.
    pub icon: Option<String>,
}

/// Dữ liệu tạo hoặc sửa danh mục tự tạo.
#[derive(Debug, Clone, uniffi::Record)]
pub struct CategoryInput {
    pub name: String,
    pub kind: Flow,
    #[uniffi(default = None)]
    pub color: Option<String>,
    #[uniffi(default = None)]
    pub icon: Option<String>,
}
