//! Kiểu dữ liệu của việc tự phân loại.

use crate::core::flow::Flow;

/// Vì sao app đề xuất danh mục này.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum CategoryBasis {
    /// Đã từng xếp đúng tiêu đề này vào danh mục đó.
    SameTitle,
    /// Tiêu đề chứa tên danh mục ("Đổ xăng xe thuê" ↔ "Đổ Xăng").
    CategoryName,
    /// Các từ trong tiêu đề thường đi với danh mục đó.
    SimilarWords,
}

/// Danh mục đề xuất cho một tiêu đề.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct CategorySuggestion {
    pub category_id: i64,
    pub basis: CategoryBasis,
}

/// Một nhóm giao dịch cùng tiêu đề chưa có danh mục.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct UncategorizedGroup {
    /// Tiêu đề của lần gần nhất.
    pub title: String,
    /// Khoá gom nhóm (tiêu đề đã bỏ dấu); dùng khi gán.
    pub title_key: String,
    pub kind: Flow,
    pub count: u32,
    pub total: i64,
    pub suggestion: Option<CategorySuggestion>,
}

/// Số lần một tiêu đề được xếp vào một danh mục.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct CategoryShare {
    pub category_id: i64,
    pub uses: u32,
}

/// Một tiêu đề đang bị xếp vào nhiều danh mục khác nhau.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct MixedGroup {
    pub title: String,
    pub title_key: String,
    pub kind: Flow,
    /// Tổng số giao dịch (đã có danh mục) mang tiêu đề này.
    pub count: u32,
    /// Từ dùng nhiều nhất đến ít nhất.
    pub shares: Vec<CategoryShare>,
}

/// Danh mục cũ của một giao dịch, giữ lại để hoàn tác việc gán hàng loạt.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct CategoryChange {
    pub transaction_id: i64,
    pub previous_category_id: Option<i64>,
}

/// Một việc gán: mọi giao dịch mang tiêu đề `title_key` (loại `kind`) vào danh mục `category_id`.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct CategoryAssignment {
    pub title_key: String,
    pub kind: Flow,
    pub category_id: i64,
    /// `true`: chỉ gán giao dịch chưa có danh mục; `false`: thống nhất cả những cái đang ở danh mục khác.
    pub only_uncategorized: bool,
}
