//! Command Tauri cho chuyển tiền.

use tauri::State;

use super::{
    logic,
    model::{Transfer, TransferFilter, TransferInput, TransferPair},
    repo,
};
use crate::core::{error::AppResult, state::AppState};

#[tauri::command]
pub fn create_transfer(state: State<'_, AppState>, input: TransferInput) -> AppResult<Transfer> {
    let clean = logic::clean(&input)?;
    let conn = state.db()?;
    repo::insert(&conn, &input, &clean, state.now_ms())
}

#[tauri::command]
pub fn update_transfer(
    state: State<'_, AppState>,
    id: i64,
    input: TransferInput,
) -> AppResult<Transfer> {
    let clean = logic::clean(&input)?;
    let conn = state.db()?;
    repo::update(&conn, id, &input, &clean, state.now_ms())
}

#[tauri::command]
pub fn delete_transfer(state: State<'_, AppState>, id: i64) -> AppResult<()> {
    let conn = state.db()?;
    repo::delete(&conn, id)
}

#[tauri::command]
pub fn list_transfers(
    state: State<'_, AppState>,
    filter: Option<TransferFilter>,
) -> AppResult<Vec<Transfer>> {
    let conn = state.db()?;
    repo::list(&conn, &filter.unwrap_or_default())
}

/// Các cặp ví hay chuyển nhất, để gợi ý nhanh.
#[tauri::command]
pub fn get_frequent_transfer_pairs(
    state: State<'_, AppState>,
    limit: Option<u32>,
) -> AppResult<Vec<TransferPair>> {
    let conn = state.db()?;
    repo::frequent_pairs(&conn, limit.unwrap_or(5))
}
