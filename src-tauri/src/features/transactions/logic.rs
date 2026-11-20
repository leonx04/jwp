//! Nghiệp vụ thuần của giao dịch: kiểm tra đầu vào, chuẩn hoá bộ lọc.

use super::model::{TransactionFilter, TransactionInput};
use crate::core::{
    error::{AppError, AppResult},
    flow::Flow,
    money::MAX_AMOUNT,
    validate::clean_optional_text,
};

pub const MAX_NOTE_LEN: usize = 500;
pub const DEFAULT_LIMIT: u32 = 100;
pub const MAX_LIMIT: u32 = 500;

/// Dữ liệu giao dịch đã làm sạch.
#[derive(Debug, PartialEq, Eq)]
pub struct CleanTransaction {
    pub note: Option<String>,
}

pub fn clean(input: &TransactionInput) -> AppResult<CleanTransaction> {
    if !(1..=MAX_AMOUNT).contains(&input.amount) {
        return Err(AppError::InvalidInput("amount range".into()));
    }
    if input.occurred_at <= 0 {
        return Err(AppError::InvalidInput("occurred_at".into()));
    }
    Ok(CleanTransaction {
        note: clean_optional_text(input.note.as_deref(), MAX_NOTE_LEN)?,
    })
}

/// Giao dịch cần tạo để đưa số dư từ `current` về `target`.
/// Trả `None` nếu đã khớp. Thiếu tiền thì ghi thu, thừa tiền thì ghi chi.
pub fn adjustment(current: i64, target: i64) -> AppResult<Option<(Flow, i64)>> {
    if target.unsigned_abs() > MAX_AMOUNT.unsigned_abs() {
        return Err(AppError::InvalidInput("target balance".into()));
    }
    let diff = target
        .checked_sub(current)
        .ok_or_else(|| AppError::InvalidInput("balance overflow".into()))?;
    if diff == 0 {
        return Ok(None);
    }
    let flow = if diff > 0 {
        Flow::Income
    } else {
        Flow::Expense
    };
    Ok(Some((flow, diff.abs())))
}

/// Bộ lọc đã chuẩn hoá để đưa vào SQL.
#[derive(Debug, PartialEq, Eq)]
pub struct CleanFilter {
    /// Mẫu `LIKE` đã escape, ví dụ `%ăn%`.
    pub search_pattern: Option<String>,
    pub limit: u32,
    pub offset: u32,
}

/// Ký tự escape dùng trong `LIKE ... ESCAPE '\'`.
pub const LIKE_ESCAPE: char = '\\';

pub fn clean_filter(filter: &TransactionFilter) -> CleanFilter {
    let search_pattern = filter
        .search
        .as_deref()
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(|s| {
            let mut escaped = String::with_capacity(s.len() + 2);
            escaped.push('%');
            for c in s.chars() {
                if matches!(c, '%' | '_' | LIKE_ESCAPE) {
                    escaped.push(LIKE_ESCAPE);
                }
                escaped.push(c);
            }
            escaped.push('%');
            escaped
        });
    CleanFilter {
        search_pattern,
        limit: filter.limit.unwrap_or(DEFAULT_LIMIT).clamp(1, MAX_LIMIT),
        offset: filter.offset.unwrap_or(0),
    }
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::core::flow::Flow;

    fn input(amount: i64, note: Option<&str>) -> TransactionInput {
        TransactionInput {
            account_id: 1,
            category_id: None,
            kind: Flow::Expense,
            amount,
            note: note.map(str::to_owned),
            occurred_at: 1_700_000_000_000,
        }
    }

    #[test]
    fn amount_must_be_positive_and_bounded() {
        assert!(clean(&input(0, None)).is_err());
        assert!(clean(&input(-5, None)).is_err());
        assert!(clean(&input(MAX_AMOUNT + 1, None)).is_err());
        assert!(clean(&input(1, None)).is_ok());
        assert!(clean(&input(MAX_AMOUNT, None)).is_ok());
    }

    #[test]
    fn note_is_trimmed_and_empty_is_none() {
        assert_eq!(
            clean(&input(1, Some("  ăn trưa ")))
                .unwrap()
                .note
                .as_deref(),
            Some("ăn trưa")
        );
        assert_eq!(clean(&input(1, Some("   "))).unwrap().note, None);
        assert!(clean(&input(1, Some(&"a".repeat(MAX_NOTE_LEN + 1)))).is_err());
    }

    #[test]
    fn adjustment_direction_and_size() {
        assert_eq!(adjustment(100, 100).unwrap(), None);
        assert_eq!(adjustment(100, 350).unwrap(), Some((Flow::Income, 250)));
        assert_eq!(adjustment(100, 40).unwrap(), Some((Flow::Expense, 60)));
        assert_eq!(adjustment(-50, 25).unwrap(), Some((Flow::Income, 75)));
        assert!(adjustment(0, MAX_AMOUNT + 1).is_err());
        assert!(adjustment(i64::MIN, MAX_AMOUNT).is_err());
    }

    #[test]
    fn rejects_non_positive_time() {
        let mut bad = input(1, None);
        bad.occurred_at = 0;
        assert!(clean(&bad).is_err());
    }

    #[test]
    fn filter_escapes_like_wildcards() {
        let f = TransactionFilter {
            search: Some(" 50%_a\\b ".into()),
            ..Default::default()
        };
        assert_eq!(
            clean_filter(&f).search_pattern.as_deref(),
            Some("%50\\%\\_a\\\\b%")
        );
    }

    #[test]
    fn filter_clamps_limit() {
        let mut f = TransactionFilter::default();
        assert_eq!(clean_filter(&f).limit, DEFAULT_LIMIT);
        f.limit = Some(0);
        assert_eq!(clean_filter(&f).limit, 1);
        f.limit = Some(100_000);
        assert_eq!(clean_filter(&f).limit, MAX_LIMIT);
        f.search = Some("  ".into());
        assert_eq!(clean_filter(&f).search_pattern, None);
    }
}
