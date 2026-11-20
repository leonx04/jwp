//! Command Tauri cho tiền. Logic nằm ở `core::money`.

use crate::core::{error::AppResult, money};

/// Đọc số tiền người dùng gõ (`1,5tr`, `50k`, `1.500.000`) thành số đồng.
#[tauri::command]
pub fn parse_amount(input: String) -> AppResult<i64> {
    money::parse_amount(&input)
}
