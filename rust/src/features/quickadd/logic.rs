//! Bộ phân tích câu nhập nhanh. Thuần, không đụng DB.
//!
//! Hiểu được: số tiền, thu / chi, tiêu đề, và (khi có ngữ cảnh) ngày ("hôm qua", "ngày 5", "5/11",
//! "thứ hai") và ví ("momo", "tiền mặt").

use std::collections::HashSet;

use super::model::QuickEntry;
use crate::core::{
    calendar::{Date, days_in_month},
    flow::Flow,
    money::parse_amount,
    text::normalize_for_search,
};

/// Từ khoá (đã bỏ dấu) báo đây là khoản thu.
const INCOME_WORDS: [&str; 6] = ["luong", "thu", "thuong", "nhan", "hoan", "ban"];

/// Từ nối đứng ngay trước tên ví ("bằng momo", "từ vcb") được bỏ khỏi tiêu đề cùng tên ví.
const WALLET_CONNECTORS: [&str; 4] = ["bang", "tu", "vi", "qua"];

/// Ngữ cảnh để hiểu ngày và ví: hôm nay (giờ Việt Nam) và danh sách ví đang dùng.
pub struct QuickContext<'a> {
    pub today: Date,
    /// `(id, tên)` của các ví.
    pub accounts: &'a [(i64, String)],
}

/// Hiểu một câu nhập nhanh, không có ngữ cảnh (không nhận ngày và ví).
pub fn parse(input: &str) -> QuickEntry {
    parse_inner(input, None)
}

/// Như [`parse`] nhưng nhận thêm ngày và ví trong câu.
pub fn parse_with_context(input: &str, ctx: &QuickContext) -> QuickEntry {
    parse_inner(input, Some(ctx))
}

/// Chỉ số các token đã dùng cho ngày / ví.
type Used = HashSet<usize>;

fn parse_inner(input: &str, ctx: Option<&QuickContext>) -> QuickEntry {
    let text = input.trim();
    let (sign_income, text) = match text.chars().next() {
        Some('+') => (true, text[1..].trim()),
        Some('-') => (false, text[1..].trim()),
        _ => (false, text),
    };

    let all_tokens: Vec<&str> = text.split_whitespace().collect();
    let norm: Vec<String> = all_tokens.iter().map(|t| normalize_for_search(t)).collect();

    let mut used = Used::new();
    let mut date = None;
    let mut account_id = None;
    if let Some(ctx) = ctx {
        date = extract_date(&norm, ctx.today, &mut used).map(Date::to_iso);
        account_id = extract_account(&norm, ctx.accounts, &mut used);
    }

    let tokens: Vec<&str> = all_tokens
        .iter()
        .enumerate()
        .filter(|(i, _)| !used.contains(i))
        .map(|(_, t)| *t)
        .collect();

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
        date,
        account_id,
    }
}

fn is_day_number(token: &str) -> Option<u32> {
    token.parse::<u32>().ok().filter(|d| (1..=31).contains(d))
}

/// Tìm biểu thức ngày đầu tiên; đánh dấu các token đã dùng. Ngày chưa tới thì lùi về quá khứ
/// (người dùng ghi lại khoản đã tiêu).
fn extract_date(norm: &[String], today: Date, used: &mut Used) -> Option<Date> {
    for i in 0..norm.len() {
        let next = norm.get(i + 1).map(String::as_str);
        let found = match (norm[i].as_str(), next) {
            ("hom", Some("nay")) => Some((today, 2)),
            ("hom", Some("qua")) => Some((today.add_days(-1), 2)),
            ("hom", Some("kia")) => Some((today.add_days(-2), 2)),
            ("ngay", Some(d)) => is_day_number(d).and_then(|d| day_of_recent_month(today, d)).map(|x| (x, 2)),
            ("thu", Some(w)) => weekday_after_thu(w).map(|wd| (most_recent_weekday(today, wd), 2)),
            ("chu", Some("nhat")) => Some((most_recent_weekday(today, 6), 2)),
            ("cn", _) => Some((most_recent_weekday(today, 6), 1)),
            (token, _) => parse_numeric_date(token, today).map(|d| (d, 1)),
        };
        if let Some((date, len)) = found {
            used.extend(i..i + len);
            return Some(date);
        }
    }
    None
}

/// "thứ 2" … "thứ 7", "thứ hai" … "thứ bảy" → 0 = Thứ Hai … 5 = Thứ Bảy.
fn weekday_after_thu(word: &str) -> Option<u32> {
    match word {
        "2" | "hai" => Some(0),
        "3" | "ba" => Some(1),
        "4" | "tu" => Some(2),
        "5" | "nam" => Some(3),
        "6" | "sau" => Some(4),
        "7" | "bay" => Some(5),
        _ => None,
    }
}

/// Ngày gần nhất (không muộn hơn hôm nay) rơi vào thứ `weekday` (0 = Thứ Hai).
fn most_recent_weekday(today: Date, weekday: u32) -> Date {
    let back = (i64::from(today.weekday()) - i64::from(weekday)).rem_euclid(7);
    today.add_days(-back)
}

/// Ngày `day` của tháng này, hoặc của tháng trước nếu ngày đó chưa tới. Ngày không có trong tháng thì bỏ.
fn day_of_recent_month(today: Date, day: u32) -> Option<Date> {
    if day <= today.day && day <= days_in_month(today.year, today.month) {
        return Some(Date {
            year: today.year,
            month: today.month,
            day,
        });
    }
    let previous = today.first_of_month().add_months(-1);
    (day <= days_in_month(previous.year, previous.month)).then_some(Date {
        year: previous.year,
        month: previous.month,
        day,
    })
}

/// "5/11", "05-11", "5/11/2026", "5/11/26".
fn parse_numeric_date(token: &str, today: Date) -> Option<Date> {
    let parts: Vec<&str> = token.split(['/', '-']).collect();
    if !(2..=3).contains(&parts.len()) || parts.iter().any(|p| p.is_empty() || !p.chars().all(|c| c.is_ascii_digit())) {
        return None;
    }
    let day = is_day_number(parts[0])?;
    let month = parts[1].parse::<u32>().ok().filter(|m| (1..=12).contains(m))?;
    let explicit_year = match parts.get(2) {
        Some(y) if y.len() == 4 => Some(y.parse::<i32>().ok()?),
        Some(y) if y.len() == 2 => Some(2000 + y.parse::<i32>().ok()?),
        Some(_) => return None,
        None => None,
    };
    let year = explicit_year.unwrap_or(today.year);
    if day > days_in_month(year, month) {
        return None;
    }
    let date = Date { year, month, day };
    // Không ghi năm mà ngày đó chưa tới → năm trước
    if explicit_year.is_none() && date > today {
        let last_year = year - 1;
        return (day <= days_in_month(last_year, month)).then_some(Date {
            year: last_year,
            month,
            day,
        });
    }
    Some(date)
}

/// Tìm tên ví xuất hiện nguyên vẹn trong câu (khớp dài nhất thắng); bỏ cả từ nối đứng ngay trước nó.
fn extract_account(norm: &[String], accounts: &[(i64, String)], used: &mut Used) -> Option<i64> {
    let mut best: Option<(usize, usize, i64)> = None; // (vị trí, số token, id)
    for (id, name) in accounts {
        let words: Vec<String> = normalize_for_search(name).split_whitespace().map(str::to_owned).collect();
        if words.is_empty() || words.len() > norm.len() {
            continue;
        }
        for start in 0..=norm.len() - words.len() {
            let window = &norm[start..start + words.len()];
            let free = (start..start + words.len()).all(|i| !used.contains(&i));
            if free && window == words.as_slice() && best.is_none_or(|(_, len, _)| words.len() > len) {
                best = Some((start, words.len(), *id));
            }
        }
    }
    let (start, len, id) = best?;
    used.extend(start..start + len);
    if start > 0 && !used.contains(&(start - 1)) && WALLET_CONNECTORS.contains(&norm[start - 1].as_str()) {
        used.insert(start - 1);
    }
    Some(id)
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;

    fn d(y: i32, m: u32, day: u32) -> Date {
        Date { year: y, month: m, day }
    }

    /// Hôm nay = Thứ Bảy 21/11/2026.
    fn ctx(accounts: &[(i64, String)]) -> QuickContext<'_> {
        QuickContext {
            today: d(2026, 11, 21),
            accounts,
        }
    }

    fn wallets() -> Vec<(i64, String)> {
        vec![
            (1, "Tiền mặt".into()),
            (2, "Momo".into()),
            (3, "MB bank".into()),
            (4, "MB".into()),
        ]
    }

    #[test]
    fn amount_at_end_becomes_expense_with_title() {
        let e = parse("phở bò 50k");
        assert_eq!(e.amount, Some(50_000));
        assert_eq!(e.title, "phở bò");
        assert_eq!(e.kind, Flow::Expense);
        assert_eq!((e.date, e.account_id), (None, None));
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
        assert_eq!((e.amount, e.title.as_str(), e.kind), (None, "", Flow::Expense));
    }

    #[test]
    fn relative_days() {
        let w = wallets();
        let e = parse_with_context("cafe 35k hôm qua", &ctx(&w));
        assert_eq!(e.date.as_deref(), Some("2026-11-20"));
        assert_eq!((e.title.as_str(), e.amount), ("cafe", Some(35_000)));
        assert_eq!(parse_with_context("hôm kia ăn sáng 20k", &ctx(&w)).date.as_deref(), Some("2026-11-19"));
        assert_eq!(parse_with_context("hôm nay phở 50k", &ctx(&w)).date.as_deref(), Some("2026-11-21"));
        assert_eq!(parse_with_context("HOM QUA xe 10k", &ctx(&w)).date.as_deref(), Some("2026-11-20"));
    }

    #[test]
    fn day_of_month_goes_back_when_not_yet_reached() {
        let w = wallets();
        assert_eq!(parse_with_context("điện 500k ngày 5", &ctx(&w)).date.as_deref(), Some("2026-11-05"));
        // 25 chưa tới → 25/10
        assert_eq!(parse_with_context("điện 500k ngày 25", &ctx(&w)).date.as_deref(), Some("2026-10-25"));
        // 31/10 có; 31 không có ở tháng 11 nhưng tháng 10 có
        assert_eq!(parse_with_context("quà ngày 31 100k", &ctx(&w)).date.as_deref(), Some("2026-10-31"));
        // "ngày 0" và "ngày 40" không phải ngày
        assert_eq!(parse_with_context("a ngày 40 5k", &ctx(&w)).date, None);
    }

    #[test]
    fn numeric_dates() {
        let w = wallets();
        assert_eq!(parse_with_context("5/11 ăn trưa 40k", &ctx(&w)).date.as_deref(), Some("2026-11-05"));
        assert_eq!(parse_with_context("ăn trưa 40k 05-11", &ctx(&w)).date.as_deref(), Some("2026-11-05"));
        // 25/12 chưa tới → năm trước
        assert_eq!(parse_with_context("quà 25/12 1tr", &ctx(&w)).date.as_deref(), Some("2025-12-25"));
        assert_eq!(parse_with_context("quà 25/12/2026 1tr", &ctx(&w)).date.as_deref(), Some("2026-12-25"));
        assert_eq!(parse_with_context("quà 1/2/25 1tr", &ctx(&w)).date.as_deref(), Some("2025-02-01"));
        // không phải ngày
        assert_eq!(parse_with_context("quà 31/2 1tr", &ctx(&w)).date, None);
        assert_eq!(parse_with_context("quà 5/13 1tr", &ctx(&w)).date, None);
        assert_eq!(parse_with_context("quà 1-2-3-4 1tr", &ctx(&w)).date, None);
    }

    #[test]
    fn weekdays_resolve_to_most_recent() {
        let w = wallets();
        // Hôm nay Thứ Bảy 21/11: thứ hai gần nhất là 16/11, thứ bảy là chính hôm nay, chủ nhật là 15/11
        assert_eq!(parse_with_context("cafe 30k thứ hai", &ctx(&w)).date.as_deref(), Some("2026-11-16"));
        assert_eq!(parse_with_context("cafe 30k thứ 2", &ctx(&w)).date.as_deref(), Some("2026-11-16"));
        assert_eq!(parse_with_context("cafe 30k thứ bảy", &ctx(&w)).date.as_deref(), Some("2026-11-21"));
        assert_eq!(parse_with_context("cafe 30k chủ nhật", &ctx(&w)).date.as_deref(), Some("2026-11-15"));
        assert_eq!(parse_with_context("cafe 30k cn", &ctx(&w)).date.as_deref(), Some("2026-11-15"));
        // "thu nhập" không phải thứ
        let e = parse_with_context("thu nhập thêm 1tr", &ctx(&w));
        assert_eq!((e.date, e.kind), (None, Flow::Income));
    }

    #[test]
    fn wallet_matching_picks_longest_name_and_strips_connector() {
        let w = wallets();
        let e = parse_with_context("cafe 35k momo", &ctx(&w));
        assert_eq!((e.account_id, e.title.as_str()), (Some(2), "cafe"));
        let e = parse_with_context("cafe 35k bằng momo", &ctx(&w));
        assert_eq!((e.account_id, e.title.as_str()), (Some(2), "cafe"));
        // "mb bank" dài hơn "mb"
        assert_eq!(parse_with_context("xăng 50k mb bank", &ctx(&w)).account_id, Some(3));
        assert_eq!(parse_with_context("xăng 50k mb", &ctx(&w)).account_id, Some(4));
        assert_eq!(parse_with_context("lấy tiền mặt 200k", &ctx(&w)).account_id, Some(1));
        assert_eq!(parse_with_context("cafe 35k", &ctx(&w)).account_id, None);
    }

    #[test]
    fn date_and_wallet_together() {
        let w = wallets();
        let e = parse_with_context("cafe 35k hôm qua momo", &ctx(&w));
        assert_eq!(e.date.as_deref(), Some("2026-11-20"));
        assert_eq!(e.account_id, Some(2));
        assert_eq!((e.title.as_str(), e.amount, e.kind), ("cafe", Some(35_000), Flow::Expense));
    }

    #[test]
    fn date_token_never_becomes_the_amount() {
        let w = wallets();
        let e = parse_with_context("ngày 5 điện 500k", &ctx(&w));
        assert_eq!(e.amount, Some(500_000));
        assert_eq!(e.title, "điện");
    }

    #[test]
    fn without_context_dates_stay_in_title() {
        let e = parse("cafe 35k hôm qua");
        assert_eq!(e.date, None);
        assert_eq!(e.title, "cafe hôm qua");
    }
}
