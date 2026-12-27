//! Kiểm tên file ảnh đính kèm. Tên đến từ app nhưng vẫn kiểm chặt để không bao giờ trỏ ra ngoài thư mục ảnh.

use crate::core::error::{AppError, AppResult};

/// Số ảnh tối đa của một giao dịch.
pub const MAX_PER_TRANSACTION: usize = 5;

/// Đuôi file được nhận.
const EXTENSIONS: [&str; 4] = ["jpg", "jpeg", "png", "webp"];

const MAX_NAME_LEN: usize = 80;

/// Tên hợp lệ: chữ thường, số, `-`, `_`, một dấu chấm trước đuôi ảnh; không có dấu gạch chéo hay `..`.
pub fn check_file_name(raw: &str) -> AppResult<String> {
    let name = raw.trim();
    let invalid = || AppError::InvalidInput("attachment file name".into());
    let (stem, ext) = name.rsplit_once('.').ok_or_else(invalid)?;
    let stem_ok = !stem.is_empty()
        && stem
            .chars()
            .all(|c| c.is_ascii_lowercase() || c.is_ascii_digit() || matches!(c, '-' | '_'));
    if name.len() > MAX_NAME_LEN || !stem_ok || !EXTENSIONS.contains(&ext) {
        return Err(invalid());
    }
    Ok(name.to_owned())
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;

    #[test]
    fn accepts_plain_image_names() {
        assert_eq!(check_file_name(" a1b2-c3_d4.jpg ").unwrap(), "a1b2-c3_d4.jpg");
        assert!(check_file_name("x.webp").is_ok());
    }

    #[test]
    fn rejects_paths_and_odd_names() {
        for bad in ["", ".jpg", "a.gif", "a", "../a.jpg", "a/b.jpg", "a\\b.jpg", "A.jpg", "a.b.jpg", "a b.jpg"] {
            assert!(check_file_name(bad).is_err(), "{bad}");
        }
        assert!(check_file_name(&format!("{}.jpg", "a".repeat(80))).is_err());
    }
}
