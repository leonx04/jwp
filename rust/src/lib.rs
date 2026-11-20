//! Lõi Rust của JWP: SQLite, nghiệp vụ và giao diện UniFFI cho app Android (Kotlin).
//!
//! - `core`: phần dùng chung (lỗi, tiền, DB, đồng hồ, kiểm tra dữ liệu).
//! - `features`: mỗi tính năng một thư mục (model, logic, repo).
//! - `api`: đối tượng `JwpCore` mà Kotlin gọi.

pub mod api;
pub mod core;
pub mod features;

uniffi::setup_scaffolding!();
