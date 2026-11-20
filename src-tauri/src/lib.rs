//! Lõi Rust của JWP: dựng ứng dụng Tauri và đăng ký các command.

/// Khởi chạy ứng dụng. Thoát với mã lỗi nếu Tauri không khởi động được.
pub fn run() {
    let result = tauri::Builder::default()
        .plugin(tauri_plugin_opener::init())
        .run(tauri::generate_context!());

    if let Err(err) = result {
        eprintln!("không khởi động được ứng dụng: {err}");
        std::process::exit(1);
    }
}
