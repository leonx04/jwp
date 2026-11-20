//! Lỗi chung của ứng dụng. UI chỉ nhận `code` ổn định rồi tự dịch, Rust không trả câu chữ cho người dùng.

use serde::{Serialize, Serializer, ser::SerializeStruct};

/// Kết quả chuẩn của mọi command và hàm nghiệp vụ.
pub type AppResult<T> = Result<T, AppError>;

#[derive(Debug, thiserror::Error)]
pub enum AppError {
    #[error("database error: {0}")]
    Database(#[from] rusqlite::Error),
    #[cfg_attr(
        not(test),
        expect(dead_code, reason = "sẽ dùng từ Phase 2 (ví, giao dịch)")
    )]
    #[error("not found: {0}")]
    NotFound(String),
    #[error("invalid input: {0}")]
    InvalidInput(String),
    #[error("internal error: {0}")]
    Internal(String),
}

impl AppError {
    /// Mã ổn định, khớp key trong `src/i18n/locales/*/errors.json`.
    pub fn code(&self) -> &'static str {
        match self {
            Self::Database(_) => "database",
            Self::NotFound(_) => "not_found",
            Self::InvalidInput(_) => "invalid_input",
            Self::Internal(_) => "unknown",
        }
    }
}

/// Gửi về UI dạng `{ code, detail }`. `detail` chỉ để chẩn đoán, không hiển thị cho người dùng.
impl Serialize for AppError {
    fn serialize<S: Serializer>(&self, serializer: S) -> Result<S::Ok, S::Error> {
        let mut state = serializer.serialize_struct("AppError", 2)?;
        state.serialize_field("code", self.code())?;
        state.serialize_field("detail", &self.to_string())?;
        state.end()
    }
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;

    #[test]
    fn code_is_stable() {
        assert_eq!(AppError::NotFound("x".into()).code(), "not_found");
        assert_eq!(AppError::InvalidInput("x".into()).code(), "invalid_input");
    }

    #[test]
    fn serializes_code_and_detail() {
        let json = serde_json::to_value(AppError::NotFound("ví 3".into())).unwrap();
        assert_eq!(json["code"], "not_found");
        assert!(json["detail"].as_str().unwrap().contains("ví 3"));
    }
}
