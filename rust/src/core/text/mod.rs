//! Chuẩn hoá chữ để tìm kiếm và gom nhóm: bỏ dấu tiếng Việt, viết thường, gộp khoảng trắng.
//! Nhờ đó gõ "ca phe" vẫn tìm ra "Cà phê", và "Phở" với "pho" là một.

use unicode_normalization::{UnicodeNormalization, char::is_combining_mark};

/// Bỏ dấu, viết thường, `đ` → `d`, gộp khoảng trắng thừa. Ví dụ: `"  Cà  Phê Đá "` → `"ca phe da"`.
pub fn normalize_for_search(text: &str) -> String {
    let stripped: String = text
        .nfd()
        .filter(|c| !is_combining_mark(*c))
        .flat_map(char::to_lowercase)
        .map(|c| if c == 'đ' { 'd' } else { c })
        .collect();
    stripped.split_whitespace().collect::<Vec<_>>().join(" ")
}

/// Khoá tìm kiếm của một giao dịch: tiêu đề + ghi chú, đã chuẩn hoá.
pub fn search_key(title: &str, note: Option<&str>) -> String {
    normalize_for_search(&format!("{title} {}", note.unwrap_or("")))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn strips_vietnamese_diacritics() {
        assert_eq!(normalize_for_search("Cà phê"), "ca phe");
        assert_eq!(normalize_for_search("Phở bò tái nạm"), "pho bo tai nam");
        assert_eq!(normalize_for_search("ĐƯỜNG Đi"), "duong di");
    }

    #[test]
    fn composed_and_decomposed_forms_match() {
        // "ế" dựng sẵn (U+1EBF) và "e" + dấu mũ + dấu sắc (dạng tổ hợp) cho cùng kết quả
        assert_eq!(normalize_for_search("\u{1ebf}"), "e");
        assert_eq!(normalize_for_search("e\u{0302}\u{0301}"), "e");
    }

    #[test]
    fn collapses_whitespace_and_trims() {
        assert_eq!(normalize_for_search("  a   b\tc \n"), "a b c");
        assert_eq!(normalize_for_search("   "), "");
    }

    #[test]
    fn keeps_digits_and_symbols() {
        assert_eq!(normalize_for_search("Grab 50K!"), "grab 50k!");
    }

    #[test]
    fn search_key_joins_title_and_note() {
        assert_eq!(search_key("Phở", Some("Quán Bà Tư")), "pho quan ba tu");
        assert_eq!(search_key("Phở", None), "pho");
        assert_eq!(search_key("", Some("ghi chú")), "ghi chu");
    }
}
