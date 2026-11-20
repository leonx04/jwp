//! Nghiệp vụ thuần của tag: làm sạch tên, tạo khoá chống trùng.

use super::model::TagInput;
use crate::core::{
    error::AppResult,
    text::normalize_for_search,
    validate::{check_color, clean_name},
};

pub const MAX_NAME_LEN: usize = 40;

/// Tag đã làm sạch.
#[derive(Debug, PartialEq, Eq)]
pub struct CleanTag {
    pub name: String,
    /// Tên đã bỏ dấu, viết thường: hai tag cùng khoá bị coi là trùng.
    pub name_key: String,
    pub color: Option<String>,
}

pub fn clean(input: &TagInput) -> AppResult<CleanTag> {
    let name = clean_name(&input.name, MAX_NAME_LEN)?;
    Ok(CleanTag {
        name_key: normalize_for_search(&name),
        name,
        color: check_color(input.color.as_deref())?,
    })
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;

    fn input(name: &str) -> TagInput {
        TagInput {
            name: name.into(),
            color: None,
        }
    }

    #[test]
    fn name_is_trimmed_and_keyed_without_accents() {
        let tag = clean(&input("  Du Lịch ")).unwrap();
        assert_eq!(tag.name, "Du Lịch");
        assert_eq!(tag.name_key, "du lich");
    }

    #[test]
    fn rejects_empty_and_too_long() {
        assert!(clean(&input("   ")).is_err());
        assert!(clean(&input(&"a".repeat(MAX_NAME_LEN + 1))).is_err());
    }

    #[test]
    fn color_is_validated() {
        let mut data = input("x");
        data.color = Some("#ABCDEF".into());
        assert_eq!(clean(&data).unwrap().color.as_deref(), Some("#abcdef"));
        data.color = Some("đỏ".into());
        assert!(clean(&data).is_err());
    }
}
