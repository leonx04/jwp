//! Trạng thái dùng chung được Tauri quản lý.

use std::sync::{Arc, Mutex, MutexGuard};

use rusqlite::Connection;

use super::clock::{Clock, SystemClock};
use super::error::{AppError, AppResult};

/// Kết nối DB duy nhất của ứng dụng (SQLite chỉ cần một writer).
pub struct AppState {
    db: Mutex<Connection>,
    clock: Arc<dyn Clock>,
}

impl AppState {
    pub fn new(conn: Connection) -> Self {
        Self {
            db: Mutex::new(conn),
            clock: Arc::new(SystemClock),
        }
    }

    /// Thời điểm hiện tại (UTC, mili-giây).
    pub fn now_ms(&self) -> i64 {
        self.clock.now_ms()
    }

    /// Khoá kết nối DB để dùng. Lỗi nếu mutex bị hỏng do một luồng khác panic.
    pub fn db(&self) -> AppResult<MutexGuard<'_, Connection>> {
        self.db
            .lock()
            .map_err(|_| AppError::Internal("db mutex poisoned".into()))
    }
}
