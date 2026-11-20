//! Nhập dữ liệu từ bản sao lưu JSON của app JWP cũ (bản Expo).
//!
//! - `model`: cấu trúc file cũ (chỉ phần cần) và báo cáo kết quả trả về Kotlin
//! - `logic`: đọc file và lập kế hoạch ánh xạ sang cấu trúc mới (thuần, không đụng DB)
//! - `repo`: ghi kế hoạch vào DB trong một transaction

pub(crate) mod logic;
pub mod model;
pub(crate) mod repo;
