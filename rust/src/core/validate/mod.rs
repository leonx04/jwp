//! Kiểm tra và làm sạch dữ liệu người dùng nhập. Hàm thuần, không đụng DB.

use super::error::{AppError, AppResult};

fn invalid(what: &str) -> AppError {
    AppError::InvalidInput(what.to_owned())
}

/// Tên bắt buộc: cắt khoảng trắng hai đầu, độ dài `1..=max` ký tự.
pub fn clean_name(raw: &str, max: usize) -> AppResult<String> {
    let name = raw.trim();
    if name.is_empty() || name.chars().count() > max {
        return Err(invalid("name length"));
    }
    Ok(name.to_owned())
}

/// Văn bản tuỳ chọn (ghi chú): rỗng thì thành `None`, quá dài thì lỗi.
pub fn clean_optional_text(raw: Option<&str>, max: usize) -> AppResult<Option<String>> {
    let Some(text) = raw.map(str::trim).filter(|t| !t.is_empty()) else {
        return Ok(None);
    };
    if text.chars().count() > max {
        return Err(invalid("text length"));
    }
    Ok(Some(text.to_owned()))
}

/// Màu tuỳ chọn dạng `#RRGGBB`.
pub fn check_color(raw: Option<&str>) -> AppResult<Option<String>> {
    let Some(color) = raw.map(str::trim).filter(|c| !c.is_empty()) else {
        return Ok(None);
    };
    let ok = color.len() == 7
        && color.starts_with('#')
        && color[1..].chars().all(|c| c.is_ascii_hexdigit());
    if !ok {
        return Err(invalid("color"));
    }
    Ok(Some(color.to_ascii_lowercase()))
}

/// Độ dài tối đa của khoá biểu tượng.
pub const MAX_ICON_LEN: usize = 40;

/// Khoá biểu tượng tuỳ chọn: chữ thường, số, `-`, `_`, `:`; rỗng thì thành `None`.
/// Giao diện tra khoá này trong bảng biểu tượng; khoá lạ chỉ làm hiện biểu tượng mặc định.
pub fn check_icon(raw: Option<&str>) -> AppResult<Option<String>> {
    let Some(icon) = raw.map(str::trim).filter(|i| !i.is_empty()) else {
        return Ok(None);
    };
    let ok = icon.len() <= MAX_ICON_LEN
        && icon
            .chars()
            .all(|c| c.is_ascii_lowercase() || c.is_ascii_digit() || matches!(c, '-' | '_' | ':'));
    if !ok {
        return Err(invalid("icon"));
    }
    Ok(Some(icon.to_owned()))
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;

    #[test]
    fn name_is_trimmed_and_bounded() {
        assert_eq!(clean_name("  Ví chính ", 60).unwrap(), "Ví chính");
        assert!(clean_name("   ", 60).is_err());
        assert!(clean_name(&"a".repeat(61), 60).is_err());
        // đếm theo ký tự, không theo byte
        assert!(clean_name(&"ế".repeat(60), 60).is_ok());
    }

    #[test]
    fn optional_text_empty_becomes_none() {
        assert_eq!(clean_optional_text(None, 10).unwrap(), None);
        assert_eq!(clean_optional_text(Some("  "), 10).unwrap(), None);
        assert_eq!(
            clean_optional_text(Some(" ăn trưa "), 10).unwrap(),
            Some("ăn trưa".to_owned())
        );
        assert!(clean_optional_text(Some("abcdefghijk"), 10).is_err());
    }

    #[test]
    fn color_format() {
        assert_eq!(
            check_color(Some("#FF00aa")).unwrap(),
            Some("#ff00aa".into())
        );
        assert_eq!(check_color(None).unwrap(), None);
        for bad in ["red", "#fff", "#gggggg", "ff00aa1"] {
            assert!(check_color(Some(bad)).is_err(), "{bad}");
        }
    }

    #[test]
    fn icon_key_is_validated() {
        assert_eq!(check_icon(None).unwrap(), None);
        assert_eq!(check_icon(Some("  ")).unwrap(), None);
        assert_eq!(
            check_icon(Some(" restaurant-outline ")).unwrap().as_deref(),
            Some("restaurant-outline")
        );
        assert_eq!(
            check_icon(Some("mci:gas-station")).unwrap().as_deref(),
            Some("mci:gas-station")
        );
        assert!(check_icon(Some("Có Dấu")).is_err());
        assert!(check_icon(Some("a b")).is_err());
        assert!(check_icon(Some(&"a".repeat(MAX_ICON_LEN + 1))).is_err());
    }
}
