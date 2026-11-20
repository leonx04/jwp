//! Lõi Rust của JWP: dựng ứng dụng Tauri và đăng ký các command.

mod core;
mod features;

use tauri::Manager;

use crate::core::{db, state::AppState};

const DB_FILE_NAME: &str = "jwp.db";

/// Khởi chạy ứng dụng. Thoát với mã lỗi nếu Tauri không khởi động được.
pub fn run() {
    let result = tauri::Builder::default()
        .plugin(tauri_plugin_opener::init())
        .setup(|app| {
            let dir = app.path().app_data_dir()?;
            std::fs::create_dir_all(&dir)?;
            let conn = db::open(&dir.join(DB_FILE_NAME))?;
            app.manage(AppState::new(conn));
            Ok(())
        })
        .invoke_handler(tauri::generate_handler![
            features::accounts::commands::archive_account,
            features::accounts::commands::create_account,
            features::accounts::commands::get_total_balance,
            features::accounts::commands::list_accounts,
            features::accounts::commands::update_account,
            features::categories::commands::archive_category,
            features::categories::commands::create_category,
            features::categories::commands::list_categories,
            features::categories::commands::update_category,
            features::money::commands::parse_amount,
            features::settings::commands::get_setting,
            features::settings::commands::set_setting,
            features::transactions::commands::adjust_account_balance,
            features::transactions::commands::create_transaction,
            features::transactions::commands::delete_transaction,
            features::transactions::commands::list_transactions,
            features::transactions::commands::update_transaction,
            features::transfers::commands::create_transfer,
            features::transfers::commands::delete_transfer,
            features::transfers::commands::get_frequent_transfer_pairs,
            features::transfers::commands::list_transfers,
            features::transfers::commands::update_transfer,
        ])
        .run(tauri::generate_context!());

    if let Err(err) = result {
        eprintln!("không khởi động được ứng dụng: {err}");
        std::process::exit(1);
    }
}
