//! Lỗi chung của ứng dụng. Phía Kotlin nhận từng loại lỗi thành một lớp ngoại lệ riêng
//! (`AppException.NotFound`...) rồi tự dịch; Rust không trả câu chữ cho người dùng.

/// Kết quả chuẩn của mọi hàm nghiệp vụ.
pub type AppResult<T> = Result<T, AppError>;

/// Lỗi trả về cho Kotlin. `flat_error`: Kotlin chỉ nhận loại lỗi và chuỗi chẩn đoán.
#[derive(Debug, thiserror::Error, uniffi::Error)]
#[uniffi(flat_error)]
pub enum AppError {
    #[error("database error: {0}")]
    Database(#[from] rusqlite::Error),
    #[error("not found: {0}")]
    NotFound(String),
    #[error("invalid input: {0}")]
    InvalidInput(String),
    #[error("internal error: {0}")]
    Internal(String),
}

impl AppError {
    /// Mã ổn định, dùng trong test và log. Kotlin dựa vào lớp ngoại lệ, không cần mã này.
    pub fn code(&self) -> &'static str {
        match self {
            Self::Database(_) => "database",
            Self::NotFound(_) => "not_found",
            Self::InvalidInput(_) => "invalid_input",
            Self::Internal(_) => "unknown",
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn code_is_stable() {
        assert_eq!(AppError::NotFound("x".into()).code(), "not_found");
        assert_eq!(AppError::InvalidInput("x".into()).code(), "invalid_input");
        assert_eq!(AppError::Internal("x".into()).code(), "unknown");
    }

    #[test]
    fn display_keeps_detail_for_diagnostics() {
        let text = AppError::NotFound("ví 3".into()).to_string();
        assert!(text.contains("ví 3"));
    }
}
