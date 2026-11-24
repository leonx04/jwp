//! Hiểu câu hỏi tiếng Việt bằng luật. Thuần, không đụng DB.

use std::collections::HashSet;

use super::model::{AskKind, AskPeriod, Question};
use crate::core::{
    calendar::{Date, local_start_ms},
    flow::Flow,
    text::normalize_for_search,
};

/// Từ không mang nghĩa tìm kiếm (đã bỏ dấu): từ hỏi, từ nối và các từ đã dùng để chọn loại câu hỏi.
const STOPWORDS: &[&str] = &[
    "toi", "minh", "tui", "to", "ban", "bao", "nhieu", "het", "la", "khong", "the", "nao", "tong", "cac",
    "cua", "da", "hoi", "cho", "tien", "so", "gi", "duoc", "co", "bi", "vao", "ra", "trong", "luc", "nay",
    "qua", "truoc", "roi", "ngay", "gan", "day", "thang", "tuan", "nam", "o", "tai", "bang", "mot", "nhung",
    "va", "thi", "a", "oi", "khoan", "moi", "tat", "ve", "con", "dang", "hien", "giup", "xem", "lan",
    "nhat", "lon", "hon", "it", "chi", "tieu", "thu", "nhan", "luong", "kiem", "thuong", "mat", "mua", "du",
    "ai", "no", "vay", "di", "hom", "ngoai", "toan", "bo", "hay", "nhe", "dau",
];

/// Cách gọi quen thuộc của các danh mục mặc định (đã bỏ dấu), vì tên hiển thị của chúng do giao diện dịch.
pub fn default_aliases(key: &str) -> &'static [&'static str] {
    match key {
        "food" => &["an uong", "do an", "thuc an", "an"],
        "transport" => &["di chuyen", "giao thong", "xe co", "xe"],
        "shopping" => &["mua sam"],
        "bills" => &["hoa don"],
        "housing" => &["nha o", "nha", "thue nha"],
        "health" => &["suc khoe", "y te"],
        "entertainment" => &["giai tri"],
        "education" => &["hoc tap", "giao duc", "hoc"],
        "bonus" => &["thuong"],
        "gift" => &["qua tang"],
        _ => &[],
    }
}

/// Một danh mục để nhận diện trong câu: id, các cách gọi (đã bỏ dấu) và chiều thu / chi.
pub struct CategoryRef {
    pub id: i64,
    pub aliases: Vec<String>,
    pub flow: Flow,
}

pub struct AskContext<'a> {
    pub today: Date,
    pub categories: &'a [CategoryRef],
    /// `(id, tên)` các ví.
    pub accounts: &'a [(i64, String)],
}

fn tokens_of(question: &str) -> Vec<String> {
    let cleaned: String = normalize_for_search(question)
        .chars()
        .map(|c| if c.is_alphanumeric() || c == ' ' { c } else { ' ' })
        .collect();
    cleaned.split_whitespace().map(str::to_owned).collect()
}

fn find_phrase(tokens: &[String], phrase: &[&str]) -> Option<usize> {
    if phrase.is_empty() || phrase.len() > tokens.len() {
        return None;
    }
    (0..=tokens.len() - phrase.len()).find(|&i| tokens[i..i + phrase.len()].iter().map(String::as_str).eq(phrase.iter().copied()))
}

fn has(tokens: &[String], word: &str) -> bool {
    tokens.iter().any(|t| t == word)
}

fn position(tokens: &[String], word: &str) -> Option<usize> {
    tokens.iter().position(|t| t == word)
}

/// Tìm khoảng thời gian đầu tiên trong câu; đánh dấu các token đã dùng.
fn find_period(tokens: &[String], today: Date, used: &mut HashSet<usize>) -> Option<AskPeriod> {
    const PHRASES: &[(&[&str], AskPeriod)] = &[
        (&["hom", "nay"], AskPeriod::Today),
        (&["hom", "qua"], AskPeriod::Yesterday),
        (&["tuan", "nay"], AskPeriod::ThisWeek),
        (&["tuan", "truoc"], AskPeriod::LastWeek),
        (&["tuan", "roi"], AskPeriod::LastWeek),
        (&["thang", "nay"], AskPeriod::ThisMonth),
        (&["thang", "truoc"], AskPeriod::LastMonth),
        (&["thang", "roi"], AskPeriod::LastMonth),
        (&["7", "ngay"], AskPeriod::Last7Days),
        (&["30", "ngay"], AskPeriod::Last30Days),
        (&["nam", "nay"], AskPeriod::ThisYear),
        (&["nam", "ngoai"], AskPeriod::LastYear),
        (&["nam", "truoc"], AskPeriod::LastYear),
        (&["tat", "ca"], AskPeriod::AllTime),
        (&["toan", "bo"], AskPeriod::AllTime),
        (&["tu", "truoc", "den", "nay"], AskPeriod::AllTime),
    ];
    for (phrase, period) in PHRASES {
        if let Some(i) = find_phrase(tokens, phrase) {
            used.extend(i..i + phrase.len());
            return Some(*period);
        }
    }
    // "tháng 10", "tháng 3 năm 2025"
    let i = position(tokens, "thang")?;
    let month: u32 = tokens.get(i + 1)?.parse().ok().filter(|m| (1..=12).contains(m))?;
    used.extend(i..=i + 1);
    let explicit_year = (tokens.get(i + 2).map(String::as_str) == Some("nam"))
        .then(|| tokens.get(i + 3).and_then(|y| y.parse::<i32>().ok()).filter(|y| (1970..=2200).contains(y)))
        .flatten();
    if explicit_year.is_some() {
        used.extend(i + 2..=i + 3);
    }
    // Không nói năm mà tháng đó chưa tới → tháng của năm trước
    let year = explicit_year.unwrap_or(if month > today.month { today.year - 1 } else { today.year });
    Some(AskPeriod::SpecificMonth { year, month })
}

/// Danh mục được nhắc (cách gọi dài nhất thắng).
fn find_category(tokens: &[String], cats: &[CategoryRef], used: &mut HashSet<usize>) -> Option<(i64, Flow)> {
    let mut best: Option<(usize, usize, usize, i64, Flow)> = None; // (độ dài, vị trí, số token, id, chiều)
    for cat in cats {
        for alias in &cat.aliases {
            let words: Vec<&str> = alias.split_whitespace().collect();
            if let Some(i) = find_phrase(tokens, &words) {
                if (i..i + words.len()).any(|k| used.contains(&k)) {
                    continue;
                }
                if best.is_none_or(|(len, ..)| alias.len() > len) {
                    best = Some((alias.len(), i, words.len(), cat.id, cat.flow));
                }
            }
        }
    }
    let (_, start, count, id, flow) = best?;
    used.extend(start..start + count);
    Some((id, flow))
}

/// Ví được nhắc (tên nguyên vẹn, tên dài nhất thắng).
fn find_account(tokens: &[String], accounts: &[(i64, String)], used: &mut HashSet<usize>) -> Option<i64> {
    let mut best: Option<(usize, usize, i64)> = None; // (số token, vị trí, id)
    for (id, name) in accounts {
        let norm = normalize_for_search(name);
        let words: Vec<&str> = norm.split_whitespace().collect();
        if let Some(i) = find_phrase(tokens, &words)
            && (i..i + words.len()).all(|k| !used.contains(&k))
            && best.is_none_or(|(n, ..)| words.len() > n)
        {
            best = Some((words.len(), i, *id));
        }
    }
    let (count, start, id) = best?;
    used.extend(start..start + count);
    Some(id)
}

fn detect_kind(tokens: &[String]) -> Option<AskKind> {
    if find_phrase(tokens, &["con", "duoc", "chi"]).is_some()
        || find_phrase(tokens, &["duoc", "tieu"]).is_some()
        || find_phrase(tokens, &["duoc", "chi"]).is_some()
        || (has(tokens, "con") && has(tokens, "hom") && has(tokens, "nay") && (has(tokens, "chi") || has(tokens, "tieu")))
    {
        return Some(AskKind::SafeToSpend);
    }
    if find_phrase(tokens, &["so", "du"]).is_some() {
        return Some(AskKind::Balance);
    }
    if has(tokens, "no") || (has(tokens, "cho") && has(tokens, "vay")) {
        // "ai nợ tôi" / "nợ tôi" → người khác nợ mình; "tôi nợ ai" / "tôi nợ" → mình nợ người khác
        let me = position(tokens, "toi").or_else(|| position(tokens, "minh"));
        let debt = position(tokens, "no");
        return Some(match (me, debt) {
            (Some(m), Some(d)) if m < d => AskKind::IOwe,
            (Some(_), Some(_)) => AskKind::OwedToMe,
            (None, Some(d)) if position(tokens, "ai").is_some_and(|a| a > d) => AskKind::IOwe,
            _ if has(tokens, "cho") && has(tokens, "vay") => AskKind::OwedToMe,
            _ => AskKind::OwedToMe,
        });
    }
    if has(tokens, "lon") && has(tokens, "nhat") && !has(tokens, "thu") && !has(tokens, "luong") {
        return Some(AskKind::BiggestExpense);
    }
    let income = ["thu", "nhan", "luong", "kiem", "thuong"].iter().any(|w| has(tokens, w));
    let expense = ["chi", "tieu", "het", "mat", "mua"].iter().any(|w| has(tokens, w));
    match (income, expense) {
        (true, false) => Some(AskKind::Earned),
        (_, true) => Some(AskKind::Spent),
        _ => None,
    }
}

/// Hiểu một câu hỏi. Thiếu khoảng thời gian thì mặc định "tháng này".
pub fn parse(question: &str, ctx: &AskContext) -> Question {
    let tokens = tokens_of(question);
    let mut used = HashSet::new();
    let period = find_period(&tokens, ctx.today, &mut used);
    let category = find_category(&tokens, ctx.categories, &mut used);
    let account = find_account(&tokens, ctx.accounts, &mut used);

    let mut kind = detect_kind(&tokens);
    if kind.is_none() {
        // Chỉ nhắc tới một danh mục hoặc ví thì hiểu là hỏi tổng chi (hoặc thu) của nó
        kind = match (category, account) {
            (Some((_, Flow::Income)), _) => Some(AskKind::Earned),
            (Some(_), _) | (None, Some(_)) => Some(AskKind::Spent),
            _ => None,
        };
    }
    let kind = kind.unwrap_or(AskKind::NotUnderstood);

    let keyword = matches!(kind, AskKind::Spent | AskKind::Earned | AskKind::BiggestExpense)
        .then(|| {
            let words: Vec<&str> = tokens
                .iter()
                .enumerate()
                .filter(|(i, t)| !used.contains(i) && t.len() >= 2 && !STOPWORDS.contains(&t.as_str()) && !t.chars().all(|c| c.is_ascii_digit()))
                .map(|(_, t)| t.as_str())
                .take(3)
                .collect();
            (!words.is_empty() && category.is_none()).then(|| words.join(" "))
        })
        .flatten();

    Question {
        kind,
        period: period.unwrap_or(AskPeriod::ThisMonth),
        category_id: category.map(|c| c.0),
        account_id: account,
        keyword,
    }
}

/// Khoảng `[từ, đến)` (UTC ms) của một khoảng thời gian, tính từ hôm nay.
pub fn period_range(period: AskPeriod, today: Date) -> (i64, i64) {
    let start = |d: Date| local_start_ms(d);
    let first_of_month = today.first_of_month();
    match period {
        AskPeriod::Today => (start(today), start(today.add_days(1))),
        AskPeriod::Yesterday => (start(today.add_days(-1)), start(today)),
        AskPeriod::ThisWeek => {
            let monday = today.add_days(-i64::from(today.weekday()));
            (start(monday), start(monday.add_days(7)))
        }
        AskPeriod::LastWeek => {
            let monday = today.add_days(-i64::from(today.weekday()));
            (start(monday.add_days(-7)), start(monday))
        }
        AskPeriod::ThisMonth => (start(first_of_month), start(first_of_month.add_months(1))),
        AskPeriod::LastMonth => (start(first_of_month.add_months(-1)), start(first_of_month)),
        AskPeriod::Last7Days => (start(today.add_days(-6)), start(today.add_days(1))),
        AskPeriod::Last30Days => (start(today.add_days(-29)), start(today.add_days(1))),
        AskPeriod::ThisYear => {
            let jan = Date { year: today.year, month: 1, day: 1 };
            (start(jan), start(Date { year: today.year + 1, month: 1, day: 1 }))
        }
        AskPeriod::LastYear => (
            start(Date { year: today.year - 1, month: 1, day: 1 }),
            start(Date { year: today.year, month: 1, day: 1 }),
        ),
        AskPeriod::SpecificMonth { year, month } => {
            let first = Date { year, month, day: 1 };
            (start(first), start(first.add_months(1)))
        }
        AskPeriod::AllTime => (0, i64::MAX / 2),
    }
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;

    /// Hôm nay = Thứ Bảy 21/11/2026.
    const TODAY: Date = Date { year: 2026, month: 11, day: 21 };

    fn cats() -> Vec<CategoryRef> {
        vec![
            CategoryRef { id: 1, aliases: vec!["an uong".into(), "do an".into(), "an".into()], flow: Flow::Expense },
            CategoryRef { id: 2, aliases: vec!["xang xe".into()], flow: Flow::Expense },
            CategoryRef { id: 3, aliases: vec!["luong".into()], flow: Flow::Income },
            CategoryRef { id: 4, aliases: vec!["hoa don".into()], flow: Flow::Expense },
        ]
    }

    fn wallets() -> Vec<(i64, String)> {
        vec![(10, "Tiền mặt".into()), (11, "Momo".into()), (12, "MB bank".into())]
    }

    fn ask(q: &str) -> Question {
        let (c, w) = (cats(), wallets());
        parse(q, &AskContext { today: TODAY, categories: &c, accounts: &w })
    }

    #[test]
    fn spending_with_period() {
        let q = ask("Tháng này tôi chi bao nhiêu?");
        assert_eq!((q.kind, q.period, q.category_id, q.keyword), (AskKind::Spent, AskPeriod::ThisMonth, None, None));
        assert_eq!(ask("hôm nay tiêu hết bao nhiêu").period, AskPeriod::Today);
        assert_eq!(ask("hôm qua mình chi gì").period, AskPeriod::Yesterday);
        assert_eq!(ask("tuần này chi bao nhiêu").period, AskPeriod::ThisWeek);
        assert_eq!(ask("tuần trước chi bao nhiêu").period, AskPeriod::LastWeek);
        assert_eq!(ask("tháng trước chi bao nhiêu").period, AskPeriod::LastMonth);
        assert_eq!(ask("7 ngày qua chi bao nhiêu").period, AskPeriod::Last7Days);
        assert_eq!(ask("30 ngày gần đây chi bao nhiêu").period, AskPeriod::Last30Days);
        assert_eq!(ask("năm nay chi bao nhiêu").period, AskPeriod::ThisYear);
        assert_eq!(ask("năm ngoái chi bao nhiêu").period, AskPeriod::LastYear);
        assert_eq!(ask("từ trước đến nay chi bao nhiêu").period, AskPeriod::AllTime);
    }

    #[test]
    fn period_defaults_to_this_month() {
        assert_eq!(ask("chi bao nhiêu").period, AskPeriod::ThisMonth);
    }

    #[test]
    fn specific_month_goes_to_previous_year_when_in_the_future() {
        assert_eq!(ask("tháng 10 chi bao nhiêu").period, AskPeriod::SpecificMonth { year: 2026, month: 10 });
        assert_eq!(ask("tháng 12 chi bao nhiêu").period, AskPeriod::SpecificMonth { year: 2025, month: 12 });
        assert_eq!(ask("tháng 3 năm 2024 chi bao nhiêu").period, AskPeriod::SpecificMonth { year: 2024, month: 3 });
        // tháng 13 không phải tháng
        assert_eq!(ask("tháng 13 chi bao nhiêu").period, AskPeriod::ThisMonth);
    }

    #[test]
    fn category_questions() {
        let q = ask("tháng này ăn uống hết bao nhiêu?");
        assert_eq!((q.kind, q.category_id, q.keyword), (AskKind::Spent, Some(1), None));
        let q = ask("Tháng trước tiền hóa đơn là bao nhiêu");
        assert_eq!((q.category_id, q.period), (Some(4), AskPeriod::LastMonth));
        // danh mục thu → hỏi thu
        let q = ask("lương tháng này");
        assert_eq!((q.kind, q.category_id), (AskKind::Earned, Some(3)));
        // dài nhất thắng: "ăn uống" thay vì "ăn"
        assert_eq!(ask("ăn uống bao nhiêu").category_id, Some(1));
    }

    #[test]
    fn income_questions() {
        assert_eq!(ask("tháng này tôi thu bao nhiêu").kind, AskKind::Earned);
        assert_eq!(ask("năm nay kiếm được bao nhiêu").kind, AskKind::Earned);
        assert_eq!(ask("nhận được bao nhiêu tuần này").kind, AskKind::Earned);
    }

    #[test]
    fn keyword_when_no_category_matches() {
        let q = ask("tháng này đổ xăng hết bao nhiêu");
        assert_eq!((q.kind, q.keyword.as_deref()), (AskKind::Spent, Some("do xang")));
        let q = ask("cà phê tuần này hết bao nhiêu");
        assert_eq!(q.keyword.as_deref(), Some("ca phe"));
        // đã có danh mục thì không dùng từ khoá
        assert_eq!(ask("ăn uống tháng này").keyword, None);
        // chỉ có từ hỏi → không có từ khoá
        assert_eq!(ask("tháng này tôi chi bao nhiêu").keyword, None);
    }

    #[test]
    fn wallet_balance_and_total() {
        let q = ask("số dư momo là bao nhiêu");
        assert_eq!((q.kind, q.account_id), (AskKind::Balance, Some(11)));
        let q = ask("số dư tiền mặt");
        assert_eq!(q.account_id, Some(10));
        let q = ask("tổng số dư của tôi");
        assert_eq!((q.kind, q.account_id), (AskKind::Balance, None));
        let q = ask("tháng này chi bằng momo bao nhiêu");
        assert_eq!((q.kind, q.account_id), (AskKind::Spent, Some(11)));
    }

    #[test]
    fn safe_to_spend_questions() {
        assert_eq!(ask("hôm nay còn được chi bao nhiêu").kind, AskKind::SafeToSpend);
        assert_eq!(ask("tôi được tiêu bao nhiêu mỗi ngày").kind, AskKind::SafeToSpend);
        assert_eq!(ask("còn chi được bao nhiêu hôm nay").kind, AskKind::SafeToSpend);
    }

    #[test]
    fn debt_questions_distinguish_direction() {
        assert_eq!(ask("ai nợ tôi").kind, AskKind::OwedToMe);
        assert_eq!(ask("người ta nợ tôi bao nhiêu").kind, AskKind::OwedToMe);
        assert_eq!(ask("tôi nợ ai").kind, AskKind::IOwe);
        assert_eq!(ask("tôi đang nợ bao nhiêu").kind, AskKind::IOwe);
        assert_eq!(ask("tôi cho vay bao nhiêu").kind, AskKind::OwedToMe);
    }

    #[test]
    fn biggest_expense() {
        assert_eq!(ask("khoản chi lớn nhất tháng này").kind, AskKind::BiggestExpense);
        assert_eq!(ask("tôi tiêu nhiều nhất vào đâu").kind, AskKind::Spent); // không có "lớn nhất"
    }

    #[test]
    fn unrelated_text_is_not_understood() {
        assert_eq!(ask("xin chào").kind, AskKind::NotUnderstood);
        assert_eq!(ask("").kind, AskKind::NotUnderstood);
        assert_eq!(ask("???").kind, AskKind::NotUnderstood);
    }

    #[test]
    fn ranges_follow_the_calendar() {
        let ms = |y, m, d| local_start_ms(Date { year: y, month: m, day: d });
        assert_eq!(period_range(AskPeriod::ThisMonth, TODAY), (ms(2026, 11, 1), ms(2026, 12, 1)));
        assert_eq!(period_range(AskPeriod::LastMonth, TODAY), (ms(2026, 10, 1), ms(2026, 11, 1)));
        // Thứ Bảy 21/11 → tuần này bắt đầu Thứ Hai 16/11
        assert_eq!(period_range(AskPeriod::ThisWeek, TODAY), (ms(2026, 11, 16), ms(2026, 11, 23)));
        assert_eq!(period_range(AskPeriod::LastWeek, TODAY), (ms(2026, 11, 9), ms(2026, 11, 16)));
        assert_eq!(period_range(AskPeriod::Last7Days, TODAY), (ms(2026, 11, 15), ms(2026, 11, 22)));
        assert_eq!(period_range(AskPeriod::Yesterday, TODAY), (ms(2026, 11, 20), ms(2026, 11, 21)));
        assert_eq!(period_range(AskPeriod::LastYear, TODAY), (ms(2025, 1, 1), ms(2026, 1, 1)));
        assert_eq!(
            period_range(AskPeriod::SpecificMonth { year: 2025, month: 12 }, TODAY),
            (ms(2025, 12, 1), ms(2026, 1, 1))
        );
        assert_eq!(period_range(AskPeriod::AllTime, TODAY).0, 0);
    }
}
