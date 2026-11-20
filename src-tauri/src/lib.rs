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
            features::money::commands::parse_amount,
            features::settings::commands::get_setting,
            features::settings::commands::set_setting,
        ])
        .run(tauri::generate_context!());

    if let Err(err) = result {
        eprintln!("không khởi động được ứng dụng: {err}");
        std::process::exit(1);
    }
}
