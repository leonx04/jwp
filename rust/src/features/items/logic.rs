//! Tách từng món từ chữ OCR của hoá đơn mua hàng. Thuần, không đụng DB.
//!
//! Chữ đầu vào đã được ghép theo hàng: các cột trên cùng một hàng cách nhau bằng khoảng trắng. Các dạng thường
//! gặp: `Tên  SL  Đơn giá  Thành tiền`, `Tên  x2  26.000`, `Tên  26.000`, hoặc tên ở một hàng và
//! `2 x 13.000  26.000` ở hàng dưới. Chỉ nhận khi đủ chắc: ảnh chuyển khoản không được biến thành "món hàng".

use super::model::{LineItem, ParsedItems};
use crate::core::{money::MAX_AMOUNT, text::normalize_for_search};

const MAX_ITEMS: usize = 100;
const MAX_NAME: usize = 80;
/// Số tiền của một món phải từ mức này (nhỏ hơn thường là số lượng hay mã).
const MIN_PRICE: i64 = 500;
const MAX_QUANTITY: i64 = 999;

/// Hàng chứa một trong các cụm này nghĩa là đã hết phần món (tổng, thanh toán).
const END_MARKERS: &[&str] = &[
    "tong cong", "tong tien", "tong thanh toan", "tong so tien", "cong tien hang", "tien khach", "khach dua",
    "khach tra", "tien thua", "tien thoi", "phai thanh toan", "can thanh toan", "total", "subtotal", "tam tinh",
];

/// Hàng chứa các cụm này không phải món (thông tin cửa hàng, thanh toán, chuyển khoản).
const SKIP_MARKERS: &[&str] = &[
    "hoa don", "phieu", "dia chi", "dien thoai", "hotline", "sdt", "mst", "ma so thue", "ngay", "gio", "thu ngan",
    "nhan vien", "ban so", "so ban", "quay", "cam on", "hen gap", "website", "wifi", "giam gia", "chiet khau",
    "khuyen mai", "thue", "vat", "diem", "so du", "so tien", "phi giao dich", "ma giao dich", "ma gd", "tai khoan",
    "so the", "ngan hang", "nguoi nhan", "nguoi chuyen", "noi dung", "thoi gian", "trang thai", "danh muc",
    "chuyen tien", "thanh toan", "don gia", "ten hang", "mat hang", "so luong", "tien mat", "tong",
];

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
enum Column {
    /// Số tiền (có dấu ngăn nghìn, đuôi đ / k, hoặc từ 1.000 trở lên).
    Money(i64),
    /// Số nhỏ: số lượng (×1000).
    Quantity(i64),
    /// Dấu nhân đứng riêng.
    Times,
}

fn has_marker(folded: &str, markers: &[&str]) -> bool {
    let padded = format!(" {folded} ");
    markers.iter().any(|m| padded.contains(&format!(" {m} ")) || padded.contains(&format!(" {m}:")))
}

/// Đọc một từ thành cột số; `None` nếu là chữ (kể cả "330ml", "1L").
fn column(token: &str) -> Option<Column> {
    let lower = token.to_lowercase();
    if lower == "x" || lower == "×" || lower == "*" {
        return Some(Column::Times);
    }
    // "x2", "2x", "sl:2"
    let trimmed = lower.trim_start_matches("sl:").trim_start_matches(['x', '×']).trim_end_matches(['x', '×']);
    let explicit_quantity = trimmed.len() != lower.len();
    let money_suffix = trimmed.ends_with("vnd") || trimmed.ends_with('đ') || trimmed.ends_with('d') || trimmed.ends_with('₫');
    let body = trimmed.trim_end_matches("vnd").trim_end_matches(['đ', 'd', '₫']);
    if body.is_empty() || !body.chars().all(|c| c.is_ascii_digit() || c == '.' || c == ',') || !body.starts_with(|c: char| c.is_ascii_digit()) {
        return None;
    }
    let groups: Vec<&str> = body.split(['.', ',']).collect();
    let grouped = groups.len() > 1 && groups[1..].iter().all(|g| g.len() == 3) && groups[0].len() <= 3;
    if grouped || groups.len() == 1 {
        let digits: String = groups.concat();
        // Mã vạch, số điện thoại: dãy số trần quá dài không phải tiền
        if !grouped && digits.len() > 7 {
            return None;
        }
        let value: i64 = digits.parse().ok()?;
        if explicit_quantity && !grouped && (1..=MAX_QUANTITY).contains(&value) {
            return Some(Column::Quantity(value * 1000));
        }
        if grouped || money_suffix || value >= 1000 {
            return (value <= MAX_AMOUNT).then_some(Column::Money(value));
        }
        return (1..=MAX_QUANTITY).contains(&value).then_some(Column::Quantity(value * 1000));
    }
    // Số lẻ: "0,5" hay "1.25" kg
    let [whole, fraction] = groups.as_slice() else { return None };
    if fraction.is_empty() || fraction.len() > 2 {
        return None;
    }
    let milli = whole.parse::<i64>().ok()? * 1000 + format!("{fraction:0<3}").parse::<i64>().ok()?;
    (milli > 0 && milli <= MAX_QUANTITY * 1000).then_some(Column::Quantity(milli))
}

/// Tách một hàng thành phần tên và các cột số ở cuối.
fn split_row(line: &str) -> (String, Vec<Column>) {
    let tokens: Vec<&str> = line.split_whitespace().collect();
    let mut start = tokens.len();
    while start > 0 && column(tokens[start - 1]).is_some() {
        start -= 1;
    }
    let columns = tokens[start..].iter().filter_map(|t| column(t)).collect();
    (tokens[..start].join(" "), columns)
}

/// Số lượng và thành tiền từ các cột số: thành tiền là số tiền cuối cùng; số lượng là cột số nhỏ, hoặc suy từ
/// thành tiền chia đơn giá khi chia hết.
fn read_columns(columns: &[Column]) -> Option<(i64, i64)> {
    let money: Vec<i64> = columns.iter().filter_map(|c| match c {
        Column::Money(v) => Some(*v),
        _ => None,
    }).collect();
    let amount = *money.last()?;
    if amount < MIN_PRICE || !matches!(columns.last(), Some(Column::Money(_))) {
        return None;
    }
    let quantities: Vec<i64> = columns.iter().filter_map(|c| match c {
        Column::Quantity(v) => Some(*v),
        _ => None,
    }).collect();
    let unit = (money.len() >= 2).then(|| money[money.len() - 2]).filter(|u| *u > 0);
    // Có nhiều số nhỏ (vd số thứ tự rồi số lượng): chọn số khớp đơn giá × số lượng = thành tiền
    let matching = unit.and_then(|u| quantities.iter().copied().find(|q| i128::from(u) * i128::from(*q) == i128::from(amount) * 1000));
    let derived = unit.filter(|u| amount % u == 0).map(|u| amount / u * 1000).filter(|q| *q <= MAX_QUANTITY * 1000);
    let quantity = matching.or_else(|| quantities.last().copied()).or(derived).unwrap_or(1000);
    Some((quantity, amount))
}

fn clean_name(raw: &str) -> Option<String> {
    // Bỏ số thứ tự đầu dòng ("1.", "2)") và dấu phân cách thừa
    let mut name = raw.trim();
    let digits = name.chars().take_while(char::is_ascii_digit).count();
    if digits > 0 && digits <= 3 && name[digits..].starts_with(['.', ')', ' ']) {
        name = name[digits..].trim_start_matches(['.', ')', ' ']);
    }
    let name = name.trim_matches(|c: char| c.is_whitespace() || "-–:|*.·".contains(c));
    let letters = name.chars().filter(|c| c.is_alphabetic()).count();
    (letters >= 2).then(|| name.chars().take(MAX_NAME).collect::<String>().trim().to_owned())
}

/// Đọc các món. `total` là tổng hoá đơn đọc được (nếu có), dùng để kiểm tra độ tin cậy: chỉ một món thì phải
/// khớp tổng và hoá đơn phải có dòng tổng, nếu không coi như không phải hoá đơn mua hàng.
pub fn parse_items(text: &str, total: Option<i64>) -> ParsedItems {
    let mut items: Vec<LineItem> = Vec::new();
    let mut pending_name: Option<String> = None;
    let mut saw_end = false;
    for line in text.lines().map(str::trim).filter(|l| !l.is_empty()) {
        let folded = normalize_for_search(line);
        if has_marker(&folded, END_MARKERS) {
            saw_end = true;
            if items.is_empty() {
                pending_name = None;
                continue;
            }
            break;
        }
        let (name_part, columns) = split_row(line);
        let name = clean_name(&name_part);
        if has_marker(&normalize_for_search(&name_part), SKIP_MARKERS) {
            pending_name = None;
            continue;
        }
        match (name, read_columns(&columns)) {
            (Some(name), Some((quantity_milli, amount))) => {
                items.push(LineItem { name, quantity_milli, amount });
                pending_name = None;
            }
            // Hàng chỉ có số, ngay dưới hàng tên: "2 x 13.000  26.000"
            (None, Some((quantity_milli, amount))) => {
                if let Some(name) = pending_name.take() {
                    items.push(LineItem { name, quantity_milli, amount });
                }
            }
            (Some(name), None) if columns.is_empty() => pending_name = Some(name),
            _ => pending_name = None,
        }
        if items.len() >= MAX_ITEMS {
            break;
        }
    }
    let items_total = items.iter().fold(0i64, |sum, i| sum.saturating_add(i.amount));
    let plausible = match items.len() {
        0 => false,
        1 => saw_end && total == Some(items_total),
        // Nhiều món: tổng các món không được vượt xa tổng hoá đơn (đọc nhầm mã / số tài khoản thành tiền)
        _ => total.is_none_or(|t| items_total <= t.saturating_mul(3) / 2),
    };
    if plausible { ParsedItems { items, items_total } } else { ParsedItems::default() }
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;

    fn read(text: &str, total: Option<i64>) -> Vec<(String, i64, i64)> {
        parse_items(text, total).items.into_iter().map(|i| (i.name, i.quantity_milli, i.amount)).collect()
    }

    fn item(name: &str, quantity_milli: i64, amount: i64) -> (String, i64, i64) {
        (name.to_owned(), quantity_milli, amount)
    }

    #[test]
    fn four_column_supermarket_bill() {
        let text = "SIÊU THỊ WINMART\nĐịa chỉ: 12 Trần Phú\nHOÁ ĐƠN BÁN HÀNG\nNgày 28/11/2026 10:15\n\
Tên hàng   SL   Đơn giá   Thành tiền\n1. Sữa tươi TH 1L   2   32.000   64.000\n2. Mì Hảo Hảo   10   4.500   45.000\n\
Coca 330ml   1   10.000   10.000\nTổng cộng   119.000\nTiền khách đưa   200.000\nTiền thừa   81.000\nCảm ơn quý khách";
        assert_eq!(
            read(text, Some(119_000)),
            vec![item("Sữa tươi TH 1L", 2000, 64_000), item("Mì Hảo Hảo", 10_000, 45_000), item("Coca 330ml", 1000, 10_000)],
        );
        assert_eq!(parse_items(text, Some(119_000)).items_total, 119_000);
    }

    #[test]
    fn name_on_one_line_numbers_on_the_next() {
        let text = "Bánh mì sandwich\n2 x 18.000   36.000\nThịt heo ba rọi\n8934563001   0,5   160.000   80.000\nThanh toán   116.000";
        assert_eq!(read(text, Some(116_000)), vec![item("Bánh mì sandwich", 2000, 36_000), item("Thịt heo ba rọi", 500, 80_000)]);
    }

    #[test]
    fn short_forms_and_derived_quantity() {
        let text = "Cà phê sữa   x2   58.000\nTrà đào   35.000đ\nBánh flan   12.000   36.000\nTotal   129.000";
        assert_eq!(
            read(text, Some(129_000)),
            vec![item("Cà phê sữa", 2000, 58_000), item("Trà đào", 1000, 35_000), item("Bánh flan", 3000, 36_000)],
        );
    }

    #[test]
    fn transfer_screenshots_are_not_item_lists() {
        let momo = "Chi Tiết Giao Dịch\nTHANH TOÁN CHO PHAM THI\nHOA (TPBANK)\n-75.000đ\nTrạng thái Thành công\n\
Thời gian 14:19 - 22/11/2026\nMã giao dịch 100000000001\nTài khoản/thẻ Túi Thần Tài\nTổng Miễn phí\nDanh mục Di chuyển\n\
Số thẻ/TK 10000000001\nNgân hàng Ngân hàng TMCP Tiên Phong\nNgười nhận PHAM THI HOA\nSố tiền 75.000đ\nTin nhắn chuyen tien";
        assert!(read(momo, Some(75_000)).is_empty());
        let sms = "TK 03xxx999\nGD: +500,000VND 21/11/26 22:40\nSD:\n503,492VND\nTU: TRAN VAN BINH\nND: chuyen tien";
        assert!(read(sms, Some(500_000)).is_empty());
        let merchant = "EM NƯỚNG\n-1.092.500đ\nTrạng thái Thành công\nDịch vụ EM NƯỚNG\nCửa hàng EM NƯỚNG\nMã đơn hàng 51EKEZKSB";
        assert!(read(merchant, Some(1_092_500)).is_empty());
    }

    #[test]
    fn single_item_needs_a_matching_total_line() {
        assert!(read("Gói bánh   25.000", Some(25_000)).is_empty());
        assert_eq!(read("Gói bánh   25.000\nTổng cộng 25.000", Some(25_000)), vec![item("Gói bánh", 1000, 25_000)]);
        assert!(read("Gói bánh   25.000\nTổng cộng 90.000", Some(90_000)).is_empty());
    }

    #[test]
    fn sums_far_above_the_total_are_rejected_but_discounts_are_fine() {
        let text = "Gạo ST25   180.000\nNước mắm   45.000";
        assert!(read(text, Some(100_000)).is_empty());
        assert_eq!(read(text, Some(200_000)).len(), 2);
    }

    #[test]
    fn columns_are_told_apart_from_codes_and_units() {
        assert_eq!(column("330ml"), None);
        assert_eq!(column("8934563001234"), None);
        assert_eq!(column("12.5"), Some(Column::Quantity(12_500)));
        assert_eq!(column("26.000đ"), Some(Column::Money(26_000)));
        assert_eq!(column("x3"), Some(Column::Quantity(3000)));
        assert_eq!(column("28/11"), None);
    }
}
