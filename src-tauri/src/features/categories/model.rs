use serde::{Deserialize, Serialize};

use crate::core::flow::Flow;

/// Danh mục thu/chi. Danh mục mặc định có `key` (UI dịch theo key);
/// danh mục người dùng tự tạo có `name`.
#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Category {
    pub id: i64,
    pub key: Option<String>,
    pub name: Option<String>,
    pub kind: Flow,
    pub color: Option<String>,
    pub archived: bool,
}

/// Dữ liệu tạo hoặc sửa danh mục tự tạo.
#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CategoryInput {
    pub name: String,
    pub kind: Flow,
    pub color: Option<String>,
}
