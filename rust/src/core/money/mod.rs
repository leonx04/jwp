//! Tiền: luôn là số nguyên `i64` (đồng), không dùng số thực.
//! Việc hiển thị (`1.500.000 ₫`) do UI làm bằng `Intl` theo ngôn ngữ.

use super::error::{AppError, AppResult};

/// Giá trị tối đa cho một khoản tiền nhập vào: 1.000 tỷ đồng.
pub const MAX_AMOUNT: i64 = 1_000_000_000_000;

/// Đọc số tiền người dùng gõ. Hỗ trợ: `1500000`, `1.500.000`, `1,500,000`,
/// `50k`, `1,5tr`, `2tr5`, `1.2 tỷ`. Trả về số đồng (không âm).
pub fn parse_amount(input: &str) -> AppResult<i64> {
    let invalid = || AppError::InvalidInput(format!("amount: {input:?}"));
    let s: String = input
        .trim()
        .to_lowercase()
        .chars()
        .filter(|c| !c.is_whitespace())
        .collect();
    if s.is_empty() {
        return Err(invalid());
    }

    // Tách phần số và hậu tố đơn vị.
    let split = s
        .find(|c: char| !(c.is_ascii_digit() || c == '.' || c == ','))
        .unwrap_or(s.len());
    let (num, unit) = s.split_at(split);
    if num.is_empty() {
        return Err(invalid());
    }

    let value = match unit {
        // Không có đơn vị: dấu . và , là dấu phân cách hàng nghìn.
        "" | "đ" | "d" | "vnd" | "₫" => {
            let digits: String = num.chars().filter(char::is_ascii_digit).collect();
            digits.parse::<i64>().ok()
        }
        "k" | "nghìn" | "ngàn" => parse_decimal(num, 1_000),
        "tr" | "triệu" | "m" => parse_decimal(num, 1_000_000),
        "tỷ" | "tỉ" | "ty" | "b" => parse_decimal(num, 1_000_000_000),
        // "2tr5" = 2,5 triệu
        _ => match unit.strip_prefix("tr") {
            Some(frac) if !frac.is_empty() && frac.chars().all(|c| c.is_ascii_digit()) => {
                parse_shorthand(num, frac, 1_000_000)
            }
            _ => None,
        },
    };

    value
        .filter(|v| (0..=MAX_AMOUNT).contains(v))
        .ok_or_else(invalid)
}

/// `2tr5` → 2.500.000 (phần sau "tr" là các chữ số thập phân).
fn parse_shorthand(whole: &str, frac: &str, multiplier: i64) -> Option<i64> {
    let whole: i64 = whole.parse().ok()?;
    let frac_value: i64 = frac.parse().ok()?;
    let scale = 10_i64.checked_pow(u32::try_from(frac.len()).ok()?)?;
    whole
        .checked_mul(multiplier)?
        .checked_add(frac_value.checked_mul(multiplier)? / scale)
}

/// `1,5` hoặc `1.5` nhân với đơn vị, tính bằng số nguyên (tối đa 6 chữ số thập phân).
fn parse_decimal(num: &str, multiplier: i64) -> Option<i64> {
    let mut parts = num.split(['.', ',']);
    let whole = parts.next()?;
    let frac = parts.next().unwrap_or("");
    if parts.next().is_some() || whole.is_empty() || frac.len() > 6 {
        return None;
    }
    let whole: i64 = whole.parse().ok()?;
    let mut value = whole.checked_mul(multiplier)?;
    if !frac.is_empty() {
        let frac_value: i64 = frac.parse().ok()?;
        let scale = 10_i64.checked_pow(u32::try_from(frac.len()).ok()?)?;
        value = value.checked_add(frac_value.checked_mul(multiplier)? / scale)?;
    }
    Some(value)
}

/// Như `parse_amount` nhưng cho phép dấu `-` (hoặc `−`) phía trước, vd số dư ban đầu của thẻ tín dụng.
pub fn parse_signed_amount(input: &str) -> AppResult<i64> {
    let text = input.trim();
    match text.strip_prefix(['-', '−']) {
        Some(rest) => parse_amount(rest).map(|v| -v),
        None => parse_amount(text),
    }
}

/// Cộng nhiều khoản, báo lỗi nếu tràn số thay vì cộng sai âm thầm.
pub fn checked_sum(values: impl IntoIterator<Item = i64>) -> AppResult<i64> {
    values
        .into_iter()
        .try_fold(0_i64, i64::checked_add)
        .ok_or_else(|| AppError::InvalidInput("amount overflow".into()))
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;

    #[test]
    fn parses_plain_numbers_and_separators() {
        assert_eq!(parse_amount("1500000").unwrap(), 1_500_000);
        assert_eq!(parse_amount("1.500.000").unwrap(), 1_500_000);
        assert_eq!(parse_amount("1,500,000").unwrap(), 1_500_000);
        assert_eq!(parse_amount(" 1.500.000 ₫ ").unwrap(), 1_500_000);
        assert_eq!(parse_amount("0").unwrap(), 0);
    }

    #[test]
    fn parses_units() {
        assert_eq!(parse_amount("50k").unwrap(), 50_000);
        assert_eq!(parse_amount("1,5tr").unwrap(), 1_500_000);
        assert_eq!(parse_amount("1.5 triệu").unwrap(), 1_500_000);
        assert_eq!(parse_amount("2tr5").unwrap(), 2_500_000);
        assert_eq!(parse_amount("2tr05").unwrap(), 2_050_000);
        assert_eq!(parse_amount("1.2 tỷ").unwrap(), 1_200_000_000);
        assert_eq!(parse_amount("3M").unwrap(), 3_000_000);
    }

    #[test]
    fn rejects_bad_input() {
        for bad in [
            "",
            "abc",
            "-5",
            "1.2.3tr",
            "tr",
            "1,5xyz",
            "99999999999999999999",
        ] {
            assert!(parse_amount(bad).is_err(), "{bad:?} lẽ ra phải lỗi");
        }
    }

    #[test]
    fn signed_amount_accepts_minus() {
        assert_eq!(parse_signed_amount("-1,5tr").unwrap(), -1_500_000);
        assert_eq!(parse_signed_amount("−50k").unwrap(), -50_000);
        assert_eq!(parse_signed_amount("200k").unwrap(), 200_000);
        assert!(parse_signed_amount("--5").is_err());
        assert!(parse_signed_amount("-").is_err());
    }

    #[test]
    fn rejects_over_max() {
        assert!(parse_amount("1.000.000 tỷ").is_err());
    }

    #[test]
    fn sum_detects_overflow() {
        assert_eq!(checked_sum([1, 2, 3]).unwrap(), 6);
        assert!(checked_sum([i64::MAX, 1]).is_err());
    }
}
