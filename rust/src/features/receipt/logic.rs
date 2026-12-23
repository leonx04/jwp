//! Phân tích chữ OCR của biên lai. Thuần, không đụng DB.
//!
//! ML Kit (bản Latin) hay làm mất / hỏng dấu tiếng Việt và nhầm O↔0, l↔1, nên mọi so khớp chạy trên chữ đã
//! bỏ dấu (giữ nguyên vị trí từng ký tự để lấy lại chữ gốc) và đã sửa lỗi trong cụm số. Biên lai hai cột
//! "Nhãn ··· Giá trị" được giao diện ghép lại cùng hàng trước khi gọi vào đây.

use unicode_normalization::{UnicodeNormalization, char::is_combining_mark};

use super::model::ReceiptDraft;
use crate::core::{
    calendar::{Date, VN_OFFSET_MS, days_in_month, local_date, local_start_ms},
    flow::Flow,
    money::MAX_AMOUNT,
};

// ---------------------------------------------------------------- hàng chữ

/// Một hàng chữ: chữ gốc, chữ đã bỏ dấu và chữ đã bỏ dấu + sửa số. Ba mảng cùng độ dài, cùng vị trí.
struct Row {
    raw: Vec<char>,
    folded: Vec<char>,
    fixed: Vec<char>,
}

fn fold_char(c: char) -> char {
    if c == 'đ' || c == 'Đ' {
        return 'd';
    }
    c.to_string()
        .nfd()
        .find(|x| !is_combining_mark(*x))
        .and_then(|x| x.to_lowercase().next())
        .unwrap_or(' ')
}

/// Sửa lỗi OCR trong cụm trông như số: `l50.ooo` → `150.000`, `11/1o/2026` → `11/10/2026`.
fn fix_digits(folded: &[char]) -> Vec<char> {
    let mut out = folded.to_vec();
    let mut start = 0;
    while start < folded.len() {
        if folded[start].is_whitespace() {
            start += 1;
            continue;
        }
        let end = folded[start..].iter().position(|c| c.is_whitespace()).map_or(folded.len(), |p| start + p);
        let token = &folded[start..end];
        let digits = token.iter().filter(|c| c.is_ascii_digit()).count();
        let digit_like = token.iter().all(|c| "0123456789oil|.,:/-+()dvn₫".contains(*c));
        if digits > 0 && digit_like && digits * 2 >= token.len().saturating_sub(3) {
            for (k, c) in token.iter().enumerate() {
                out[start + k] = match c {
                    'o' => '0',
                    'i' | 'l' | '|' => '1',
                    other => *other,
                };
            }
        }
        start = end;
    }
    out
}

fn make_row(raw: &str) -> Row {
    let raw: Vec<char> = raw.trim().chars().collect();
    let folded: Vec<char> = raw.iter().map(|c| fold_char(*c)).collect();
    let fixed = fix_digits(&folded);
    Row { raw, folded, fixed }
}

fn text_of(chars: &[char]) -> String {
    chars.iter().collect()
}

fn is_word(c: char) -> bool {
    c.is_alphanumeric()
}

/// Khớp cụm `phrase` (đã bỏ dấu, các từ cách nhau một dấu cách) tại `pos`; khoảng trắng trong chữ có thể dài hơn.
/// Trả về vị trí ngay sau cụm nếu khớp VÀ ký tự kế tiếp không phải chữ / số.
fn match_at(folded: &[char], pos: usize, phrase: &str) -> Option<usize> {
    let mut i = pos;
    for p in phrase.chars() {
        if p == ' ' {
            if !folded.get(i)?.is_whitespace() {
                return None;
            }
            while folded.get(i).is_some_and(|c| c.is_whitespace()) {
                i += 1;
            }
        } else {
            // Mẫu viết 'o' khớp cả '0' (OCR nhầm)
            let c = *folded.get(i)?;
            if c != p && !(p == 'o' && c == '0') {
                return None;
            }
            i += 1;
        }
    }
    folded.get(i).is_none_or(|c| !is_word(*c)).then_some(i)
}

// ---------------------------------------------------------------- nhãn

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
enum Label {
    Words,
    Balance,
    Fee,
    Total,
    Amount,
    ReceiverBank,
    SenderBank,
    Source,
    ReceiverName,
    SenderName,
    Ref,
    Content,
    Time,
    Status,
    Service,
    Category,
}

/// Thứ tự quan trọng: nhãn cụ thể trước, chung chung sau. So khớp ở ĐẦU hàng.
const LABELS: &[(Label, &[&str])] = &[
    (Label::Words, &["so tien bang chu", "bang chu"]),
    (
        Label::Balance,
        &["so du kha dung", "so du cuoi ky", "so du hien tai", "so du tai khoan", "so du sau giao dich", "so du", "sd"],
    ),
    (
        Label::Fee,
        &["tong phi", "phi giao dich", "phi chuyen tien", "phi chuyen khoan", "phi dich vu", "phi thanh toan", "phi xu ly", "phi gd", "phi"],
    ),
    (
        Label::Total,
        &["tong thanh toan", "tong tien thanh toan", "tong so tien", "tong tien", "tong cong", "thanh tien", "tong"],
    ),
    (
        Label::Amount,
        &[
            "so tien giao dich", "so tien thanh toan", "so tien chuyen khoan", "so tien chuyen", "so tien gd",
            "so tien", "gia tri giao dich", "gia tri", "amount", "st", "gd",
        ],
    ),
    (Label::Category, &["danh muc", "phan loai", "loai chi tieu"]),
    (
        Label::ReceiverBank,
        &["ngan hang nguoi nhan", "ngan hang thu huong", "ngan hang nhan", "ngan hang huong", "den ngan hang", "toi ngan hang"],
    ),
    (Label::SenderBank, &["ngan hang nguoi chuyen", "ngan hang chuyen", "ngan hang gui", "tu ngan hang"]),
    (
        Label::Source,
        &[
            "nguon tien", "tai khoan nguon", "tu tai khoan", "tu vi", "phuong thuc thanh toan", "hinh thuc thanh toan",
            "thanh toan bang", "thanh toan qua", "thanh toan tu", "nguon thanh toan", "tai khoan the", "tai khoan/the",
        ],
    ),
    (
        Label::ReceiverName,
        &[
            "ten nguoi nhan", "ten nguoi thu huong", "nguoi thu huong", "nguoi nhan", "don vi thu huong",
            "ten tai khoan nhan", "chuyen den", "chuyen toi", "nha cung cap", "ten cua hang", "cua hang", "merchant",
            "doi tac", "thanh toan cho", "diem ban",
        ],
    ),
    (Label::SenderName, &["ten nguoi chuyen", "nguoi chuyen", "nguoi gui", "ten tai khoan chuyen", "tu:"]),
    (
        Label::Ref,
        &[
            "ma giao dich", "ma gd", "ma tham chieu", "ma yeu cau", "ma thanh toan", "ma don hang", "ma hoa don",
            "ma lenh", "ma bien lai", "so tham chieu", "so but toan", "so giao dich", "so lenh", "so chung tu",
            "transaction id", "id giao dich", "ref", "trace",
        ],
    ),
    (
        Label::Content,
        &[
            "noi dung chuyen khoan", "noi dung chuyen tien", "noi dung giao dich", "noi dung thanh toan", "noi dung",
            "nd:", "loi nhan", "tin nhan", "dien giai", "mo ta", "ghi chu", "message", "chi tiet giao dich", "don hang", "san pham",
        ],
    ),
    (Label::Service, &["dich vu", "loai giao dich", "loai dich vu"]),
    (
        Label::Time,
        &[
            "thoi gian giao dich", "thoi gian thuc hien", "thoi gian thanh toan", "thoi gian", "ngay giao dich",
            "ngay thuc hien", "ngay gio", "ngay", "gio giao dich", "time", "date", "luc",
        ],
    ),
    (Label::Status, &["trang thai"]),
];

/// Tiêu đề đứng một mình ("Chuyển tiền đến") không phải nhãn người nhận.
const HEADINGS: &[&str] = &["chuyen tien den", "chuyen khoan den", "chuyen tien nhanh den", "chi tiet giao dich", "thong tin giao dich"];

fn leading(folded: &[char]) -> usize {
    folded.iter().position(|c| is_word(*c)).unwrap_or(folded.len())
}

fn label_of(row: &Row) -> Option<(Label, usize)> {
    let start = leading(&row.folded);
    let whole = text_of(&row.folded[start..]);
    let whole = whole.trim();
    if HEADINGS.contains(&whole) {
        return None;
    }
    LABELS.iter().find_map(|(label, phrases)| {
        phrases.iter().find_map(|p| match_at(&row.folded, start, p).map(|end| (*label, end)))
    })
}

fn clean_value(raw: &[char]) -> String {
    let s: String = raw.iter().collect();
    s.trim_start_matches(|c: char| c.is_whitespace() || ":：|•·.-–".contains(c)).trim().to_owned()
}

/// Hàng đã gắn nhãn: nhãn (nếu có) và giá trị phía sau nhãn (chữ gốc).
struct Tagged {
    label: Option<Label>,
    value: String,
    /// Giá trị nằm ở hàng dưới hàng nhãn (bố cục xếp chồng).
    inherited: bool,
}

fn tag_rows(rows: &[Row]) -> Vec<Tagged> {
    let mut out = Vec::with_capacity(rows.len());
    let mut i = 0;
    while i < rows.len() {
        let row = &rows[i];
        let Some((label, end)) = label_of(row) else {
            out.push(Tagged { label: None, value: text_of(&row.raw), inherited: false });
            i += 1;
            continue;
        };
        let value = clean_value(&row.raw[end.min(row.raw.len())..]);
        out.push(Tagged { label: Some(label), value: value.clone(), inherited: false });
        // Nhãn đứng riêng một hàng, giá trị ở hàng dưới
        if value.is_empty() && let Some(next) = rows.get(i + 1) && label_of(next).is_none() {
            let next_value = clean_value(&next.raw);
            out[i].value.clone_from(&next_value);
            out.push(Tagged { label: Some(label), value: next_value, inherited: true });
            i += 1;
        }
        i += 1;
    }
    out
}

// ---------------------------------------------------------------- số tiền

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
enum Ctx {
    Words,
    Balance,
    Fee,
    Total,
    Ref,
    Amount,
    Account,
    Phone,
    Time,
}

/// Từ khoá đứng trước một con số (cùng hàng) cho biết con số đó là gì.
const CONTEXTS: &[(Ctx, &[&str])] = &[
    (Ctx::Words, &["so tien bang chu", "bang chu"]),
    (Ctx::Balance, &["so du kha dung", "so du cuoi ky", "so du hien tai", "so du tai khoan", "so du", "sd"]),
    (Ctx::Fee, &["tong phi", "phi giao dich", "phi chuyen tien", "phi chuyen khoan", "phi dich vu", "phi gd", "phi"]),
    (Ctx::Total, &["tong thanh toan", "tong tien thanh toan", "tong so tien", "tong tien", "tong cong", "thanh tien"]),
    (Ctx::Ref, &["ma giao dich", "ma gd", "so tham chieu", "ma tham chieu", "so but toan", "so giao dich", "ref", "trace"]),
    (
        Ctx::Amount,
        &[
            "so tien giao dich", "so tien thanh toan", "so tien chuyen", "so tien gd", "so tien", "gia tri giao dich",
            "gia tri", "giao dich", "gd", "st", "amount",
        ],
    ),
    (Ctx::Account, &["so tai khoan", "tai khoan", "stk", "tk", "so the"]),
    (Ctx::Phone, &["so dien thoai", "sdt", "dien thoai"]),
    (Ctx::Time, &["thoi gian", "ngay giao dich", "ngay", "luc"]),
];

/// Từ khoá gần nhất kết thúc trước vị trí `before` trong hàng.
fn context_before(folded: &[char], before: usize) -> Option<Ctx> {
    let mut best: Option<(usize, Ctx)> = None;
    for pos in 0..before {
        if pos > 0 && is_word(folded[pos - 1]) {
            continue;
        }
        for (ctx, phrases) in CONTEXTS {
            for p in *phrases {
                if let Some(end) = match_at(folded, pos, p)
                    && end <= before
                    && best.is_none_or(|(e, _)| end > e)
                {
                    best = Some((end, *ctx));
                }
            }
        }
    }
    best.map(|(_, c)| c)
}

#[derive(Debug, Clone, Copy)]
struct Candidate {
    value: i64,
    sign: Option<char>,
    currency: bool,
    grouped: bool,
    ctx: Option<Ctx>,
    alone: bool,
    row: usize,
    row_label: Option<Label>,
}

/// Đọc nhóm chữ số có dấu ngăn nghìn (`88.500`, `1,234,567`) bắt đầu tại `i`; trả về (chữ số, vị trí kết thúc, có nhóm).
fn read_number(f: &[char], i: usize) -> (String, usize, bool) {
    let mut digits = String::new();
    let mut j = i;
    while f.get(j).is_some_and(char::is_ascii_digit) {
        digits.push(f[j]);
        j += 1;
    }
    let mut grouped = false;
    while f.get(j).is_some_and(|c| *c == '.' || *c == ',')
        && f[j + 1..].iter().take(3).filter(|c| c.is_ascii_digit()).count() == 3
        && f.get(j + 4).is_none_or(|c| !c.is_ascii_digit())
    {
        digits.extend(&f[j + 1..j + 4]);
        j += 4;
        grouped = true;
    }
    // Phần thập phân (một hoặc hai chữ số) bị bỏ
    if f.get(j).is_some_and(|c| *c == '.' || *c == ',')
        && f.get(j + 1).is_some_and(char::is_ascii_digit)
        && f.get(j + 2).is_none_or(|c| !c.is_ascii_digit() || f.get(j + 3).is_none_or(|d| !d.is_ascii_digit()))
    {
        let frac = f[j + 1..].iter().take_while(|c| c.is_ascii_digit()).count();
        if frac <= 2 {
            j += 1 + frac;
        }
    }
    (digits, j, grouped)
}

fn currency_suffix(f: &[char], mut j: usize) -> Option<usize> {
    let mut spaces = 0;
    while f.get(j).is_some_and(|c| c.is_whitespace()) && spaces < 3 {
        j += 1;
        spaces += 1;
    }
    for word in ["vnd", "dong", "d"] {
        if let Some(end) = match_at(f, j, word) {
            return Some(end);
        }
    }
    (f.get(j) == Some(&'₫')).then_some(j + 1)
}

fn candidates_in(row: &Row, row_index: usize, label: Option<Label>, inherited: Option<Ctx>) -> Vec<Candidate> {
    let f = &row.fixed;
    let mut out = Vec::new();
    let mut i = 0;
    while i < f.len() {
        let starts_number = f[i].is_ascii_digit() && (i == 0 || !(is_word(f[i - 1]) || f[i - 1] == '.' || f[i - 1] == ','));
        if !starts_number {
            i += 1;
            continue;
        }
        let (digits, mut end, grouped) = read_number(f, i);
        let suffix = currency_suffix(f, end);
        let boundary_ok = suffix.is_some() || f.get(end).is_none_or(|c| !is_word(*c));
        let prefix = {
            let mut k = i;
            while k > 0 && f[k - 1].is_whitespace() {
                k -= 1;
            }
            (k >= 3 && text_of(&f[k - 3..k]) == "vnd" && (k == 3 || !is_word(f[k - 4]))) || (k >= 1 && f[k - 1] == '₫')
        };
        let value = digits.parse::<i64>().ok().filter(|v| *v <= MAX_AMOUNT && digits.len() <= 13);
        if let (true, Some(value)) = (boundary_ok, value) {
            if let Some(s) = suffix {
                end = s;
            }
            let sign = {
                let mut k = i;
                while k > 0 && f[k - 1].is_whitespace() && i - k < 1 {
                    k -= 1;
                }
                (k > 0 && "+-−–".contains(f[k - 1])).then(|| if f[k - 1] == '+' { '+' } else { '-' })
            };
            let rest: String = f[..i].iter().chain(f[end..].iter()).collect();
            let rest = rest.replace("vnd", "").replace("dong", "").replace('₫', "");
            let alone = rest.chars().all(|c| c.is_whitespace() || "+-−–:.,()*d".contains(c));
            out.push(Candidate {
                value,
                sign,
                currency: prefix || suffix.is_some(),
                grouped,
                ctx: context_before(&row.folded, i).or(inherited),
                alone,
                row: row_index,
                row_label: label,
            });
        }
        i = end.max(i + 1);
    }
    out
}

fn score(c: &Candidate, row_count: usize) -> Option<i32> {
    if matches!(c.ctx, Some(Ctx::Balance | Ctx::Words | Ctx::Fee)) {
        return None;
    }
    let labelled = matches!(c.ctx, Some(Ctx::Amount | Ctx::Total));
    // Số trơn (mã giao dịch, số tài khoản, năm...) chỉ là tiền khi có đơn vị hoặc nhãn số tiền
    if !c.currency && !labelled && !c.grouped {
        return None;
    }
    if matches!(c.ctx, Some(Ctx::Ref | Ctx::Account | Ctx::Phone | Ctx::Time)) && !c.currency {
        return None;
    }
    if c.value <= 0 {
        return None;
    }
    let mut s = 0;
    match c.ctx {
        Some(Ctx::Amount) => s += 6,
        Some(Ctx::Total) => s += 4,
        _ => {}
    }
    if c.currency {
        s += 3;
    }
    if c.sign.is_some() {
        s += 2;
    }
    if c.grouped {
        s += 1;
    }
    if c.alone {
        s += 2;
    }
    if c.row < (row_count * 2 / 5).max(3) {
        s += 1;
    }
    if c.value < 1_000 {
        s -= 4;
    }
    if matches!(c.row_label, Some(Label::Content | Label::ReceiverName | Label::SenderName | Label::Service | Label::Status)) {
        s -= 4;
    }
    Some(s)
}

struct Picked {
    value: i64,
    sign: Option<char>,
    confidence: u32,
}

fn pick_amount(all: &[Candidate], row_count: usize) -> Option<Picked> {
    let mut scored: Vec<(Candidate, i32)> = all.iter().filter_map(|c| score(c, row_count).map(|s| (*c, s))).collect();
    if scored.is_empty() {
        return pick_loose(all);
    }
    // Cùng một số xuất hiện nhiều lần (số lớn ở đầu + dòng "Số tiền") thì chắc chắn hơn
    let values: Vec<i64> = scored.iter().map(|(c, _)| c.value).collect();
    for (c, s) in &mut scored {
        let repeats = values.iter().filter(|v| **v == c.value).count().saturating_sub(1);
        *s += i32::try_from(repeats.min(2)).unwrap_or(0);
    }
    scored.sort_by(|a, b| b.1.cmp(&a.1).then(b.0.value.cmp(&a.0.value)).then(a.0.row.cmp(&b.0.row)));
    let (best, best_score) = scored[0];
    let sign = best.sign.or_else(|| scored.iter().find(|(c, _)| c.value == best.value && c.sign.is_some()).and_then(|(c, _)| c.sign));
    let confidence = match best_score {
        10.. => 95,
        8..=9 => 85,
        6..=7 => 70,
        4..=5 => 50,
        _ => 30,
    };
    Some(Picked { value: best.value, sign, confidence })
}

/// Phương án cuối khi không số nào có đơn vị, nhãn hay dấu ngăn nghìn: ảnh chỉ ghi trơn "50000". Lấy số trông
/// giống tiền nhất (đứng riêng một hàng, có dấu +/−, nằm cao trong ảnh) để người dùng chỉ việc soát lại.
/// Bỏ qua số thuộc số dư, phí, mã giao dịch, số tài khoản, số điện thoại, giờ; độ tin cậy thấp.
fn pick_loose(all: &[Candidate]) -> Option<Picked> {
    all.iter()
        .filter(|c| {
            c.value >= 1_000
                && !matches!(c.ctx, Some(Ctx::Balance | Ctx::Words | Ctx::Fee | Ctx::Ref | Ctx::Account | Ctx::Phone | Ctx::Time))
                && !matches!(c.row_label, Some(Label::Content | Label::ReceiverName | Label::SenderName | Label::Service | Label::Status))
        })
        .max_by_key(|c| (i32::from(c.alone) * 2 + i32::from(c.sign.is_some()), std::cmp::Reverse(c.row), c.value))
        .map(|c| Picked { value: c.value, sign: c.sign, confidence: 20 })
}

fn pick_fee(all: &[Candidate], rows: &[Row], tags: &[Tagged]) -> Option<i64> {
    if let Some(c) = all.iter().find(|c| c.ctx == Some(Ctx::Fee) && (c.currency || c.grouped || c.value == 0)) {
        return Some(c.value);
    }
    let free = tags.iter().enumerate().any(|(i, t)| {
        matches!(t.label, Some(Label::Fee | Label::Total)) && {
            let norm = text_of(&rows[i.min(rows.len() - 1)].folded);
            norm.contains("mien phi") || norm.contains("free") || norm.contains("khong mat phi")
        }
    });
    free.then_some(0)
}

// ---------------------------------------------------------------- ngày giờ

fn parse_u32(chars: &[char]) -> Option<u32> {
    text_of(chars).parse().ok()
}

/// Tìm ngày `d/m/yyyy`, `d-m-yyyy`, `d.m.yyyy`, `yyyy-m-d` trong hàng; kèm giờ `h:mm` đứng sau nếu có.
fn find_date(fixed: &[char], now_ms: i64) -> Option<(Date, Option<u32>)> {
    let today = local_date(now_ms);
    let n = fixed.len();
    let mut i = 0;
    while i < n {
        if !fixed[i].is_ascii_digit() || (i > 0 && is_word(fixed[i - 1])) {
            i += 1;
            continue;
        }
        // đọc tối đa ba cụm số cách nhau bằng một dấu / - .
        let mut parts: Vec<(usize, usize)> = Vec::new();
        let mut j = i;
        loop {
            let s = j;
            while j < n && fixed[j].is_ascii_digit() {
                j += 1;
            }
            parts.push((s, j));
            if parts.len() == 3 || !(j + 1 < n && "/-.".contains(fixed[j]) && fixed[j + 1].is_ascii_digit()) {
                break;
            }
            j += 1;
        }
        if parts.len() == 3 {
            let nums: Vec<u32> = parts.iter().filter_map(|(s, e)| parse_u32(&fixed[*s..*e])).collect();
            let lens: Vec<usize> = parts.iter().map(|(s, e)| e - s).collect();
            let candidate = if nums.len() == 3 && lens[0] == 4 {
                Some((i32::try_from(nums[0]).ok()?, nums[1], nums[2]))
            } else if nums.len() == 3 && (lens[2] == 4 || lens[2] == 2) && lens[0] <= 2 && lens[1] <= 2 {
                let y = i32::try_from(nums[2]).ok()?;
                Some((if lens[2] == 2 { 2000 + y } else { y }, nums[1], nums[0]))
            } else {
                None
            };
            if let Some((year, month, day)) = candidate
                && (1..=12).contains(&month)
                && year >= 2000
                && year <= today.year + 1
                && (1..=days_in_month(year, month)).contains(&day)
            {
                let date = Date { year, month, day };
                // Ngày ở tương lai xa hơn một ngày là đọc sai
                if date <= today.add_days(1) {
                    let minutes = find_time(fixed, parts[2].1);
                    return Some((date, minutes));
                }
            }
        }
        i = j.max(i + 1);
    }
    None
}

/// Giờ `h:mm` (hoặc `hh:mm:ss`) trong khoảng ngắn quanh vị trí `near` (trước hoặc sau ngày).
fn find_time(fixed: &[char], near: usize) -> Option<u32> {
    let n = fixed.len();
    let from = near.saturating_sub(24);
    let to = (near + 12).min(n);
    for i in from..to {
        if fixed[i] != ':' || i == 0 || i + 2 >= n {
            continue;
        }
        let hs = (0..2).take_while(|k| i > *k && fixed[i - 1 - k].is_ascii_digit()).count();
        if hs == 0 || !fixed[i + 1].is_ascii_digit() || !fixed[i + 2].is_ascii_digit() {
            continue;
        }
        let h = parse_u32(&fixed[i - hs..i])?;
        let m = parse_u32(&fixed[i + 1..i + 3])?;
        if h < 24 && m < 60 {
            return Some(h * 60 + m);
        }
    }
    None
}

fn to_ms(date: Date, minutes: Option<u32>) -> i64 {
    // Không đọc được giờ thì lấy giữa trưa để ngày không lệch khi đổi múi giờ
    local_start_ms(date) + i64::from(minutes.unwrap_or(12 * 60)) * 60_000
}

// ---------------------------------------------------------------- chữ

/// `NGUYEN VAN AN` → `Nguyen Van An` (chỉ khi toàn chữ hoa).
fn title_case(name: &str) -> String {
    let has_lower = name.chars().any(char::is_lowercase);
    if has_lower || !name.chars().any(char::is_alphabetic) {
        return name.to_owned();
    }
    name.split(' ')
        .map(|w| {
            let mut chars = w.chars();
            chars.next().map_or_else(String::new, |f| f.to_uppercase().collect::<String>() + &chars.as_str().to_lowercase())
        })
        .collect::<Vec<_>>()
        .join(" ")
}

fn letters(s: &str) -> usize {
    s.chars().filter(|c| c.is_alphabetic()).count()
}

fn first_value(tags: &[Tagged], label: Label) -> Option<String> {
    tags.iter()
        .find(|t| t.label == Some(label) && !t.value.is_empty() && letters(&t.value) >= 2)
        .map(|t| t.value.clone())
}

/// Tên người / cửa hàng: nhiều chỗ cùng nhãn thì lấy chỗ đầy đủ nhất (tiêu đề MoMo hay bị cắt xuống dòng,
/// còn dòng "Người nhận" thì đủ tên). Bỏ dấu gạch / ngăn cách thừa ở cuối ("NGUYEN VAN A -").
fn best_name(tags: &[Tagged], label: Label) -> Option<String> {
    let mut best: Option<&Tagged> = None;
    for t in tags.iter().filter(|t| t.label == Some(label) && letters(&t.value) >= 2) {
        if best.is_none_or(|b| letters(&t.value) > letters(&b.value)) {
            best = Some(t);
        }
    }
    best.map(|t| t.value.trim_end_matches(|c: char| c.is_whitespace() || "-–|:".contains(c)).to_owned())
}

/// Mã giao dịch: từ đầu tiên dài ≥ 6 ký tự chữ-số có chứa chữ số.
fn find_ref(tags: &[Tagged]) -> Option<String> {
    tags.iter()
        .filter(|t| t.label == Some(Label::Ref))
        .flat_map(|t| t.value.split_whitespace())
        .map(|w| w.trim_matches(|c: char| !c.is_alphanumeric()))
        .find(|w| w.chars().count() >= 6 && w.chars().any(|c| c.is_ascii_digit()) && w.chars().all(|c| c.is_ascii_alphanumeric()))
        .map(str::to_owned)
}

const INCOME_PHRASES: &[&str] = &[
    "nhan tien thanh cong", "ban da nhan", "ban nhan", "da nhan duoc", "nhan duoc tien", "duoc cong", "cong tien", "tien vao",
    "hoan tien", "ghi co", "nap tien thanh cong", "nhan tien tu",
];
const EXPENSE_PHRASES: &[&str] = &[
    "chuyen tien den", "chuyen khoan den", "chuyen tien thanh cong", "chuyen khoan thanh cong", "chuyen thanh cong",
    "thanh toan thanh cong", "da thanh toan", "ban da chuyen", "da chuyen", "da tra", "tru tien", "ghi no", "rut tien",
    "thanh toan hoa don", "mua hang thanh cong", "thanh toan qr", "thanh toan don hang",
];

fn detect_kind(rows: &[Row], tags: &[Tagged], sign: Option<char>) -> Option<Flow> {
    let text = rows
        .iter()
        .zip(tags.iter())
        .filter(|(_, t)| !matches!(t.label, Some(Label::Content | Label::ReceiverName | Label::SenderName | Label::Service)))
        .map(|(r, _)| text_of(&r.folded))
        .collect::<Vec<_>>()
        .join(" | ");
    let count = |phrases: &[&str]| -> i32 {
        i32::try_from(phrases.iter().map(|p| text.matches(p).count()).sum::<usize>().min(2)).unwrap_or(0) * 2
    };
    let mut income = count(INCOME_PHRASES) * 2;
    let mut expense = count(EXPENSE_PHRASES) * 2;
    if sign == Some('+') {
        income += 8;
    }
    if sign == Some('-') {
        expense += 8;
    }
    let has = |l: Label| tags.iter().any(|t| t.label == Some(l));
    let receiver = has(Label::ReceiverName) || has(Label::ReceiverBank);
    let sender = has(Label::SenderName) || has(Label::SenderBank);
    if receiver {
        expense += 2;
    }
    if sender && !receiver {
        income += 3;
    }
    match income.cmp(&expense) {
        std::cmp::Ordering::Greater => Some(Flow::Income),
        std::cmp::Ordering::Less => Some(Flow::Expense),
        std::cmp::Ordering::Equal => None,
    }
}

/// Đọc chữ OCR của một biên lai. `now_ms` để loại ngày ở tương lai (đọc sai).
pub fn parse(text: &str, now_ms: i64) -> ReceiptDraft {
    // SMS ngân hàng ngăn các mục bằng '|' ("GD: +500,000VND | SD: ... | TU: ..."): mỗi mục là một hàng
    let rows: Vec<Row> = text.lines().flat_map(|l| l.split('|')).map(str::trim).filter(|l| !l.is_empty()).map(make_row).collect();
    if rows.is_empty() {
        return ReceiptDraft {
            amount: None,
            kind: None,
            counterparty: None,
            content: None,
            occurred_at: None,
            transaction_ref: None,
            fee: None,
            source_text: None,
            pay_later: false,
            top_up: false,
            confidence: 0,
        };
    }
    let tags = tag_rows(&rows);
    // `tags` có thể nhiều hơn `rows` (hàng giá trị kế thừa); dựng lại bản rows tương ứng để so khớp theo chỉ số
    let aligned: Vec<&Row> = {
        let mut v = Vec::with_capacity(tags.len());
        let mut r = 0;
        for t in &tags {
            v.push(&rows[r.min(rows.len() - 1)]);
            if !t.inherited {
                r += 1;
            }
        }
        v
    };

    let mut candidates = Vec::new();
    for (index, tag) in tags.iter().enumerate() {
        let inherited = if tag.inherited {
            match tag.label {
                Some(Label::Amount) => Some(Ctx::Amount),
                Some(Label::Total) => Some(Ctx::Total),
                Some(Label::Fee) => Some(Ctx::Fee),
                Some(Label::Balance) => Some(Ctx::Balance),
                Some(Label::Words) => Some(Ctx::Words),
                Some(Label::Ref) => Some(Ctx::Ref),
                Some(Label::Time) => Some(Ctx::Time),
                _ => None,
            }
        } else {
            None
        };
        candidates.extend(candidates_in(aligned[index], index, tag.label, inherited));
    }
    let picked = pick_amount(&candidates, tags.len());

    let aligned_rows: Vec<Row> = aligned
        .iter()
        .map(|r| Row { raw: r.raw.clone(), folded: r.folded.clone(), fixed: r.fixed.clone() })
        .collect();
    let kind = detect_kind(&aligned_rows, &tags, picked.as_ref().and_then(|p| p.sign));
    let fee = pick_fee(&candidates, &aligned_rows, &tags);

    // Ngày: ưu tiên hàng có nhãn thời gian, rồi mọi hàng
    let date = tags
        .iter()
        .enumerate()
        .filter(|(_, t)| t.label == Some(Label::Time))
        .chain(tags.iter().enumerate().filter(|(_, t)| t.label != Some(Label::Time)))
        .find_map(|(i, _)| find_date(&aligned[i].fixed, now_ms));
    // Phiếu ở quán in giờ trả tiền ở dòng riêng ("Giờ ra"): đó mới là giờ của khoản chi
    let left_at = aligned_rows.iter().find_map(|row| {
        let folded = text_of(&row.folded);
        let at = folded.find("gio ra")?;
        find_time(&row.fixed, folded[..at].chars().count() + "gio ra".len() + 8)
    });
    let occurred_at = date.map(|(d, minutes)| to_ms(d, left_at.or(minutes)));
    // Mốc thời gian quá xa trong tương lai (lệch múi giờ) thì bỏ
    let occurred_at = occurred_at.filter(|ms| *ms <= now_ms + 86_400_000 + VN_OFFSET_MS);

    let counterparty = match kind {
        Some(Flow::Income) => best_name(&tags, Label::SenderName).or_else(|| best_name(&tags, Label::ReceiverName)),
        _ => best_name(&tags, Label::ReceiverName).or_else(|| best_name(&tags, Label::SenderName)),
    }
    .map(|n| title_case(&n));
    let content = first_value(&tags, Label::Content);
    let source_text = first_value(&tags, Label::Source).or_else(|| first_value(&tags, Label::SenderBank));

    let whole: String = aligned_rows.iter().map(|r| text_of(&r.folded)).collect::<Vec<_>>().join(" | ");
    let pay_later = ["tra sau", "spaylater", "pay later", "paylater"].iter().any(|p| whole.contains(p));
    let top_up = ["nap tien", "rut tien", "nap vi"].iter().any(|p| whole.contains(p));

    ReceiptDraft {
        amount: picked.as_ref().map(|p| p.value),
        kind,
        counterparty,
        content,
        occurred_at,
        transaction_ref: find_ref(&tags),
        fee,
        source_text,
        pay_later,
        top_up,
        confidence: picked.map_or(0, |p| p.confidence),
    }
}

/// Ví nào khớp với chữ mô tả nguồn tiền trên biên lai ("Techcombank", "Ví MoMo"): tên ví (đã bỏ dấu, ≥ 3 ký tự)
/// phải xuất hiện nguyên vẹn trong chữ đó; tên dài nhất thắng.
pub fn match_account(text: &str, accounts: &[(i64, String)]) -> Option<i64> {
    let hay = crate::core::text::normalize_for_search(text);
    let padded = format!(" {hay} ");
    let compact_hay: String = hay.split_whitespace().collect();
    accounts
        .iter()
        .filter_map(|(id, name)| {
            let needle = crate::core::text::normalize_for_search(name);
            let whole = needle.chars().count() >= 3 && padded.contains(&format!(" {needle} "));
            // "TPBank" trên biên lai ↔ ví tên "TP Bank": so lại khi bỏ hết khoảng trắng (tên đủ dài để khỏi khớp nhầm)
            let compact: String = needle.split_whitespace().collect();
            let spaced = compact.chars().count() >= 4 && compact_hay.contains(&compact);
            (whole || spaced).then_some((needle.len(), *id))
        })
        .max_by_key(|(len, _)| *len)
        .map(|(_, id)| id)
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;

    /// 22/11/2026 08:00 giờ Việt Nam.
    fn now() -> i64 {
        local_start_ms(Date { year: 2026, month: 11, day: 22 }) + 8 * 3_600_000
    }

    fn at(y: i32, m: u32, d: u32, h: u32, min: u32) -> i64 {
        local_start_ms(Date { year: y, month: m, day: d }) + i64::from(h * 60 + min) * 60_000
    }

    const TRANSFER: &str = "Chuyển tiền thành công
- 150.000 VND
Số tiền 150.000 VND
Người nhận NGUYEN VAN AN
Ngân hàng nhận Vietcombank
Nội dung Tien com trua
Mã giao dịch FT26324123456
Thời gian 21/11/2026 15:42
Phí giao dịch Miễn phí
Số dư 3.500.000 VND";

    #[test]
    fn bare_number_without_unit_is_still_read_as_amount() {
        let r = parse("Chuyen khoan\n50000\nAn trua", now());
        assert_eq!(r.amount, Some(50_000), "{r:?}");
        assert_eq!(r.counterparty, None);
        let r = parse("Ma GD 123456789012\nSo du 5000000\n250000", now());
        assert_eq!(r.amount, Some(250_000), "{r:?}");
    }

    #[test]
    fn reads_a_bank_transfer() {
        let r = parse(TRANSFER, now());
        assert_eq!(r.amount, Some(150_000));
        assert_eq!(r.kind, Some(Flow::Expense));
        assert_eq!(r.counterparty.as_deref(), Some("Nguyen Van An"));
        assert_eq!(r.content.as_deref(), Some("Tien com trua"));
        assert_eq!(r.transaction_ref.as_deref(), Some("FT26324123456"));
        assert_eq!(r.occurred_at, Some(at(2026, 11, 21, 15, 42)));
        assert_eq!(r.fee, Some(0));
        assert!(r.confidence >= 85, "confidence = {}", r.confidence);
    }

    #[test]
    fn balance_and_words_are_never_the_amount() {
        let r = parse("Số dư 9.999.999 VND\nSố tiền 200.000 VND\nSố tiền bằng chữ Hai trăm nghìn đồng", now());
        assert_eq!(r.amount, Some(200_000));
    }

    #[test]
    fn fee_is_read_separately() {
        let r = parse("Số tiền 500.000 VND\nPhí giao dịch 3.300 VND", now());
        assert_eq!((r.amount, r.fee), (Some(500_000), Some(3_300)));
    }

    #[test]
    fn plus_sign_means_income() {
        let r = parse("Nhận tiền thành công\n+ 2.000.000 VND\nNgười chuyển TRAN THI B\nNội dung luong thang 11", now());
        assert_eq!(r.kind, Some(Flow::Income));
        assert_eq!(r.amount, Some(2_000_000));
        assert_eq!(r.counterparty.as_deref(), Some("Tran Thi B"));
    }

    #[test]
    fn ocr_digit_mistakes_are_repaired() {
        let r = parse("Số tiền l50.ooo VND\nThời gian 21/11/2O26", now());
        assert_eq!(r.amount, Some(150_000));
        assert_eq!(r.occurred_at, Some(at(2026, 11, 21, 12, 0)));
    }

    #[test]
    fn stacked_label_and_value_rows() {
        let r = parse("Số tiền\n85.000 VND\nNgười nhận\nQUÁN CƠM ABC\nNội dung\nMua banh mi", now());
        assert_eq!(r.amount, Some(85_000));
        assert_eq!(r.counterparty.as_deref(), Some("Quán Cơm Abc"));
        assert_eq!(r.content.as_deref(), Some("Mua banh mi"));
    }

    #[test]
    fn account_and_reference_numbers_are_not_money() {
        let r = parse("Số tài khoản 1234567890\nMã giao dịch 99887766\nSố tiền 40.000 VND", now());
        assert_eq!(r.amount, Some(40_000));
    }

    #[test]
    fn dates_in_various_formats_and_future_dates_rejected() {
        assert_eq!(parse("Ngày 05-11-2026 09:30\nSố tiền 10.000 VND", now()).occurred_at, Some(at(2026, 11, 5, 9, 30)));
        assert_eq!(parse("Ngày 2026-11-05\nSố tiền 10.000 VND", now()).occurred_at, Some(at(2026, 11, 5, 12, 0)));
        assert_eq!(parse("Ngày 05/11/26\nSố tiền 10.000 VND", now()).occurred_at, Some(at(2026, 11, 5, 12, 0)));
        // 31/02 không có; 25/12/2026 chưa tới
        assert_eq!(parse("Ngày 31/02/2026\nSố tiền 10.000 VND", now()).occurred_at, None);
        assert_eq!(parse("Ngày 25/12/2026\nSố tiền 10.000 VND", now()).occurred_at, None);
    }

    #[test]
    fn pay_later_and_top_up_flags() {
        assert!(parse("Thanh toán bằng SPayLater\nSố tiền 10.000 VND", now()).pay_later);
        assert!(parse("Nạp tiền vào ví\nSố tiền 100.000 VND", now()).top_up);
        let plain = parse("Số tiền 10.000 VND", now());
        assert!(!plain.pay_later && !plain.top_up);
    }

    #[test]
    fn source_text_comes_from_the_source_row() {
        let r = parse("Số tiền 10.000 VND\nNguồn tiền Techcombank", now());
        assert_eq!(r.source_text.as_deref(), Some("Techcombank"));
    }

    #[test]
    fn plain_receipt_with_total_line() {
        let r = parse("SIEU THI WINMART\nTổng cộng 88.500\nTiền khách đưa 100.000\nTiền thừa 11.500", now());
        assert_eq!(r.amount, Some(88_500));
    }

    #[test]
    fn nothing_readable_gives_empty_draft() {
        let r = parse("", now());
        assert_eq!((r.amount, r.kind, r.confidence), (None, None, 0));
        let r = parse("xin chao khong co so tien", now());
        assert_eq!(r.amount, None);
    }

    #[test]
    fn matches_wallet_by_whole_name() {
        let wallets = vec![(1, "MB".to_owned()), (2, "MB bank".to_owned()), (3, "Momo".to_owned()), (4, "Tiền mặt".to_owned())];
        assert_eq!(match_account("Ví MoMo", &wallets), Some(3));
        assert_eq!(match_account("MB Bank - 0123", &wallets), Some(2)); // tên dài nhất thắng
        assert_eq!(match_account("Techcombank", &wallets), None);
        assert_eq!(match_account("", &wallets), None);
        // "TPBank" trên biên lai ↔ ví đặt tên "TP Bank"
        let tp = vec![(9, "TP Bank".to_owned()), (3, "Momo".to_owned())];
        assert_eq!(match_account("TPBank", &tp), Some(9));
        // "MB" chỉ 2 ký tự: quá ngắn để khớp một mình
        assert_eq!(match_account("MB", &wallets), None);
    }

    #[test]
    fn huge_numbers_are_rejected() {
        let r = parse("Số tiền 99.999.999.999.999 VND", now());
        assert_eq!(r.amount, None);
    }

    // ---- Ảnh mẫu thật (docs/testing): SMS ngân hàng, MoMo chuyển tiền, MoMo trả quán ----

    #[test]
    fn real_bank_balance_sms() {
        let r = parse(
            "Thông báo biến động số dư
TK 03xxx999|GD: +500,000VND 21/11/26 22:40 |SD:
503,492VND|TU: TRAN VAN BINH -
10000000002|ND: TRAN VAN BINH chuyen tien
I2R9YYSI/371487",
            now(),
        );
        assert_eq!(r.amount, Some(500_000), "{r:?}");
        assert_eq!(r.kind, Some(Flow::Income), "{r:?}");
        assert_eq!(r.occurred_at, Some(at(2026, 11, 21, 22, 40)), "{r:?}");
        assert!(r.counterparty.as_deref().is_some_and(|c| c.contains("Tran Van Binh")), "{r:?}");
    }

    #[test]
    fn real_momo_transfer_to_person() {
        let r = parse(
            "Chi Tiết Giao Dịch
THANH TOÁN CHO PHAM THI
HOA (TPBANK)
-75.000đ
Trạng thái Thành công
Thời gian 14:19 - 22/11/2026
Quá trình giao dịch
Mã giao dịch 100000000001
Tài khoản/thẻ Túi Thần Tài *
Tổng Miễn phí
Danh mục Di chuyển
*Tiền từ Túi Thần Tài sẽ được rút về Ví và thanh toán từ Ví
Số thẻ/TK 10000000001
Ngân hàng Ngân hàng TMCP Tiên Phong
Người nhận PHAM THI HOA
Số tiền 75.000đ
Tin nhắn TRAN VAN BINH chuyen tien qua MoMo",
            now(),
        );
        assert_eq!(r.amount, Some(75_000), "{r:?}");
        assert_eq!(r.kind, Some(Flow::Expense), "{r:?}");
        assert_eq!(r.occurred_at, Some(at(2026, 11, 22, 14, 19)), "{r:?}");
        assert_eq!(r.transaction_ref.as_deref(), Some("100000000001"), "{r:?}");
        assert_eq!(r.fee, Some(0), "{r:?}");
        assert!(r.counterparty.as_deref().is_some_and(|c| c.contains("Pham Thi Hoa")), "{r:?}");
    }

    #[test]
    fn real_momo_merchant_payment() {
        let r = parse(
            "Chi Tiết Giao Dịch
EM NƯỚNG
-1.092.500đ
Trạng thái Thành công
Thời gian 20:36 - 22/11/2026
Quá trình giao dịch
Mã giao dịch 100000000002
Tài khoản/thẻ TPBank
Tổng Miễn phí
Danh mục Ăn uống
Dịch vụ EM NƯỚNG
Cửa hàng EM NƯỚNG
Nội dung 51EKEZKSBXGN7TD204NI
Mã đơn hàng 51EKEZKSBXGN7TD204NI",
            now(),
        );
        assert_eq!(r.amount, Some(1_092_500), "{r:?}");
        assert_eq!(r.kind, Some(Flow::Expense), "{r:?}");
        assert_eq!(r.occurred_at, Some(at(2026, 11, 22, 20, 36)), "{r:?}");
        assert_eq!(r.transaction_ref.as_deref(), Some("100000000002"), "{r:?}");
        assert!(r.counterparty.as_deref().is_some_and(|c| c.to_lowercase().contains("em n")), "{r:?}");
        assert_eq!(r.source_text.as_deref().map(str::to_lowercase).as_deref(), Some("tpbank"), "{r:?}");
    }

    #[test]
    fn real_restaurant_bill_total_and_time() {
        let text = "PHIỂU TẠM TÍNH\nMã HÐ: #NZTD2\nBàn: 8T5- KHU TRONG NHA   GIò vào::18:30   TN: Thu ngán   Ngày: 22/11/2026\nGIờ ra: 20:35\nSTT   Tèn món   SL   Don   Thanh\n1 Trà sâm dứa (ca)   2 20,000   40,000\n3   Nam Em Nuong   5 72,500   362,500\nThành tièn:   1,092,500d\nTổng tiên:   1,092,500 d\nNhận chuyến khoản qua mọl ứng dụng\nMã QR chl ton tạl trong 60 phút (dến 21:35).\nEM NUỚNG";
        let r = parse(text, now() + 7 * 86_400_000);
        assert_eq!(r.amount, Some(1_092_500), "{r:?}");
        assert_eq!(r.occurred_at, Some(at(2026, 11, 22, 20, 35)), "{r:?}");
        assert_eq!(r.kind, None, "{r:?}");
    }
}

