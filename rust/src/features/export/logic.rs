//! Ghép dòng CSV. Thuần.

use crate::core::calendar::{VN_OFFSET_MS, local_date};

/// Tiêu đề cột của file CSV.
pub const HEADER: [&str; 8] = [
    "date", "type", "amount", "account", "category", "title", "note", "tags",
];

const MS_PER_MINUTE: i64 = 60_000;
const MINUTES_PER_DAY: i64 = 24 * 60;

/// Ô CSV theo RFC 4180: có dấu phẩy, nháy kép hoặc xuống dòng thì bọc trong nháy kép và nhân đôi nháy.
/// Ô bắt đầu bằng `=`, `+`, `-`, `@` được thêm `'` đầu để Excel không hiểu là công thức (chống chèn công thức).
pub fn cell(text: &str) -> String {
    let guarded = if text.starts_with(['=', '+', '-', '@']) && text.parse::<f64>().is_err() {
        format!("'{text}")
    } else {
        text.to_owned()
    };
    if guarded.contains([',', '"', '\n', '\r']) {
        format!("\"{}\"", guarded.replace('"', "\"\""))
    } else {
        guarded
    }
}

/// Ngày giờ giờ Việt Nam dạng `YYYY-MM-DD HH:MM`.
pub fn local_datetime(utc_ms: i64) -> String {
    let date = local_date(utc_ms);
    let minutes = (utc_ms + VN_OFFSET_MS)
        .div_euclid(MS_PER_MINUTE)
        .rem_euclid(MINUTES_PER_DAY);
    format!("{} {:02}:{:02}", date.to_iso(), minutes / 60, minutes % 60)
}

/// Một dòng CSV từ các ô đã chuẩn bị.
pub fn line(cells: &[String]) -> String {
    cells.iter().map(|c| cell(c)).collect::<Vec<_>>().join(",")
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn plain_cells_are_unchanged_and_special_ones_quoted() {
        assert_eq!(cell("Phở bò"), "Phở bò");
        assert_eq!(cell("a,b"), "\"a,b\"");
        assert_eq!(cell("nói \"hay\""), "\"nói \"\"hay\"\"\"");
        assert_eq!(cell("dòng 1\ndòng 2"), "\"dòng 1\ndòng 2\"");
    }

    #[test]
    fn formula_like_cells_are_neutralised_but_numbers_stay() {
        assert_eq!(cell("=SUM(A1:A2)"), "'=SUM(A1:A2)");
        assert_eq!(cell("@cmd"), "'@cmd");
        assert_eq!(cell("-5"), "-5"); // số âm thật
        assert_eq!(cell("+84 912"), "'+84 912");
    }

    #[test]
    fn datetime_uses_vietnam_time() {
        // 1970-01-01 00:00 UTC = 07:00 giờ Việt Nam
        assert_eq!(local_datetime(0), "1970-01-01 07:00");
        // 17:00 UTC = 00:00 ngày hôm sau
        assert_eq!(local_datetime(17 * 3_600_000), "1970-01-02 00:00");
    }

    #[test]
    fn line_joins_and_escapes() {
        assert_eq!(line(&["a".into(), "b,c".into()]), "a,\"b,c\"");
    }
}
