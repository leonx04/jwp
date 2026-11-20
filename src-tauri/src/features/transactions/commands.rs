//! Command Tauri cho giao dịch.

use tauri::State;

use super::{
    logic,
    model::{Transaction, TransactionFilter, TransactionInput},
    repo,
};
use crate::core::{error::AppResult, state::AppState};

#[tauri::command]
pub fn create_transaction(
    state: State<'_, AppState>,
    input: TransactionInput,
) -> AppResult<Transaction> {
    let clean = logic::clean(&input)?;
    let conn = state.db()?;
    repo::insert(&conn, &input, &clean, state.now_ms())
}

#[tauri::command]
pub fn update_transaction(
    state: State<'_, AppState>,
    id: i64,
    input: TransactionInput,
) -> AppResult<Transaction> {
    let clean = logic::clean(&input)?;
    let conn = state.db()?;
    repo::update(&conn, id, &input, &clean, state.now_ms())
}

/// Đưa số dư ví về đúng `target_balance`. Trả `null` nếu đã khớp.
#[tauri::command]
pub fn adjust_account_balance(
    state: State<'_, AppState>,
    account_id: i64,
    target_balance: i64,
    occurred_at: i64,
) -> AppResult<Option<Transaction>> {
    let conn = state.db()?;
    repo::adjust_balance(
        &conn,
        account_id,
        target_balance,
        occurred_at,
        state.now_ms(),
    )
}

#[tauri::command]
pub fn delete_transaction(state: State<'_, AppState>, id: i64) -> AppResult<()> {
    let conn = state.db()?;
    repo::delete(&conn, id)
}

#[tauri::command]
pub fn list_transactions(
    state: State<'_, AppState>,
    filter: Option<TransactionFilter>,
) -> AppResult<Vec<Transaction>> {
    let conn = state.db()?;
    repo::list(&conn, &filter.unwrap_or_default())
}
