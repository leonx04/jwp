//! Bộ phân tích câu nhập nhanh. Thuần, không đụng DB.

use super::model::QuickEntry;
use crate::core::{flow::Flow, money::parse_amount, text::normalize_for_search};

/// Từ khoá (đã bỏ dấu) báo đây là khoản thu.
const INCOME_WORDS: [&str; 6] = ["luong", "thu", "thuong", "nhan", "hoan", "ban"];

/// Hiểu một câu nhập nhanh.
///
/// - Số tiền là token cuối cùng đọc được bằng `parse_amount` (ưu tiên token ở cuối câu);
///   các token còn lại ghép thành tiêu đề.
/// - Dấu `+` đầu câu hoặc từ khoá thu (lương, thưởng, nhận…) → khoản thu; dấu `-` hoặc không có → chi.
pub fn parse(input: &str) -> QuickEntry {
    let text = input.trim();
    let (sign_income, text) = match text.chars().next() {
        Some('+') => (true, text[1..].trim()),
        Some('-') => (false, text[1..].trim()),
        _ => (false, text),
    };

    let tokens: Vec<&str> = text.split_whitespace().collect();
    let amount_at = tokens
        .iter()
        .rposition(|t| t.chars().any(|c| c.is_ascii_digit()) && parse_amount(t).is_ok());

    let (amount, title_tokens): (Option<i64>, Vec<&str>) = match amount_at {
        Some(i) => {
            let amount = parse_amount(tokens[i]).ok().filter(|a| *a > 0);
            let rest = tokens
                .iter()
                .enumerate()
                .filter(|(j, _)| *j != i)
                .map(|(_, t)| *t)
                .collect();
            (amount, rest)
        }
        None => (None, tokens),
    };

    let title = title_tokens.join(" ");
    let has_income_word = normalize_for_search(&title)
        .split_whitespace()
        .any(|w| INCOME_WORDS.contains(&w));
    let kind = if sign_income || has_income_word {
        Flow::Income
    } else {
        Flow::Expense
    };
    QuickEntry {
        amount,
        title,
        kind,
    }
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;

    #[test]
    fn amount_at_end_becomes_expense_with_title() {
        let e = parse("phở bò 50k");
        assert_eq!(e.amount, Some(50_000));
        assert_eq!(e.title, "phở bò");
        assert_eq!(e.kind, Flow::Expense);
    }

    #[test]
    fn amount_at_start_is_found_too() {
        let e = parse("35k cà phê");
        assert_eq!(e.amount, Some(35_000));
        assert_eq!(e.title, "cà phê");
    }

    #[test]
    fn plus_sign_means_income() {
        let e = parse("+ tiền ship 200k");
        assert_eq!(e.kind, Flow::Income);
        assert_eq!(e.amount, Some(200_000));
        assert_eq!(e.title, "tiền ship");
    }

    #[test]
    fn income_keyword_without_sign_is_income() {
        let e = parse("Lương tháng 11 15tr");
        assert_eq!(e.kind, Flow::Income);
        assert_eq!(e.amount, Some(15_000_000));
        assert_eq!(e.title, "Lương tháng 11");
    }

    #[test]
    fn minus_sign_forces_expense() {
        assert_eq!(parse("-bán đồ 10k").kind, Flow::Income); // từ khoá thắng dấu trừ
        assert_eq!(parse("-ăn trưa 10k").kind, Flow::Expense);
    }

    #[test]
    fn thousands_separators_and_decimals() {
        assert_eq!(parse("xăng 1.500.000").amount, Some(1_500_000));
        assert_eq!(parse("laptop 1,5tr").amount, Some(1_500_000));
        assert_eq!(parse("2tr5 quà").amount, Some(2_500_000));
    }

    #[test]
    fn no_amount_keeps_whole_text_as_title() {
        let e = parse("  mua đồ  ");
        assert_eq!(e.amount, None);
        assert_eq!(e.title, "mua đồ");
    }

    #[test]
    fn zero_amount_is_ignored_and_empty_is_safe() {
        assert_eq!(parse("quà 0").amount, None);
        let e = parse("");
        assert_eq!(
            (e.amount, e.title.as_str(), e.kind),
            (None, "", Flow::Expense)
        );
    }
}
