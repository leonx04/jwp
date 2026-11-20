//! Command Tauri cho ví. Lớp mỏng: kiểm tra đầu vào (logic) rồi gọi repo.

use tauri::State;

use super::{
    logic,
    model::{Account, AccountInput},
    repo,
};
use crate::core::{error::AppResult, state::AppState};

#[tauri::command]
pub fn list_accounts(
    state: State<'_, AppState>,
    include_archived: Option<bool>,
) -> AppResult<Vec<Account>> {
    let conn = state.db()?;
    repo::list(&conn, include_archived.unwrap_or(false))
}

#[tauri::command]
pub fn create_account(state: State<'_, AppState>, input: AccountInput) -> AppResult<Account> {
    let clean = logic::clean(&input)?;
    let conn = state.db()?;
    repo::insert(
        &conn,
        input.kind,
        &clean,
        input.include_in_total,
        state.now_ms(),
    )
}

#[tauri::command]
pub fn update_account(
    state: State<'_, AppState>,
    id: i64,
    input: AccountInput,
) -> AppResult<Account> {
    let clean = logic::clean(&input)?;
    let conn = state.db()?;
    repo::update(
        &conn,
        id,
        input.kind,
        &clean,
        input.include_in_total,
        state.now_ms(),
    )
}

#[tauri::command]
pub fn archive_account(state: State<'_, AppState>, id: i64, archived: bool) -> AppResult<Account> {
    let conn = state.db()?;
    repo::set_archived(&conn, id, archived, state.now_ms())
}

/// Tổng số dư các ví được tính vào tổng.
#[tauri::command]
pub fn get_total_balance(state: State<'_, AppState>) -> AppResult<i64> {
    let conn = state.db()?;
    logic::total_balance(&repo::list(&conn, false)?)
}
