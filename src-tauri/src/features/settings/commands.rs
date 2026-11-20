//! Command Tauri cho cài đặt. Lớp mỏng: chỉ lấy DB rồi gọi repo.

use tauri::State;

use super::repo;
use crate::core::{error::AppResult, state::AppState};

#[tauri::command]
pub fn get_setting(state: State<'_, AppState>, key: String) -> AppResult<Option<String>> {
    let conn = state.db()?;
    repo::get(&conn, &key)
}

#[tauri::command]
pub fn set_setting(state: State<'_, AppState>, key: String, value: String) -> AppResult<()> {
    let conn = state.db()?;
    repo::set(&conn, &key, &value, state.now_ms())
}
