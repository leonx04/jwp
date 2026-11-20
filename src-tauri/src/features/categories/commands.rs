//! Command Tauri cho danh mục.

use tauri::State;

use super::{
    model::{Category, CategoryInput},
    repo,
};
use crate::core::{error::AppResult, state::AppState};

#[tauri::command]
pub fn list_categories(
    state: State<'_, AppState>,
    include_archived: Option<bool>,
) -> AppResult<Vec<Category>> {
    let conn = state.db()?;
    repo::list(&conn, include_archived.unwrap_or(false))
}

#[tauri::command]
pub fn create_category(state: State<'_, AppState>, input: CategoryInput) -> AppResult<Category> {
    let conn = state.db()?;
    repo::insert(
        &conn,
        &input.name,
        input.kind,
        input.color.as_deref(),
        state.now_ms(),
    )
}

#[tauri::command]
pub fn update_category(
    state: State<'_, AppState>,
    id: i64,
    input: CategoryInput,
) -> AppResult<Category> {
    let conn = state.db()?;
    repo::update(
        &conn,
        id,
        &input.name,
        input.color.as_deref(),
        state.now_ms(),
    )
}

#[tauri::command]
pub fn archive_category(
    state: State<'_, AppState>,
    id: i64,
    archived: bool,
) -> AppResult<Category> {
    let conn = state.db()?;
    repo::set_archived(&conn, id, archived, state.now_ms())
}
