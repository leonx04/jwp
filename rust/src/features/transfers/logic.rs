//! Nghiệp vụ thuần của chuyển tiền: kiểm tra đầu vào.

use super::model::TransferInput;
use crate::core::{
    error::{AppError, AppResult},
    money::MAX_AMOUNT,
    validate::clean_optional_text,
};

pub const MAX_NOTE_LEN: usize = 500;
pub const MAX_TITLE_LEN: usize = 120;
pub const DEFAULT_LIMIT: u32 = 100;
pub const MAX_LIMIT: u32 = 500;

#[derive(Debug, PartialEq, Eq)]
pub struct CleanTransfer {
    pub title: String,
    pub note: Option<String>,
}

pub fn clean(input: &TransferInput) -> AppResult<CleanTransfer> {
    if input.from_account_id == input.to_account_id {
        return Err(AppError::InvalidInput("same account".into()));
    }
    if !(1..=MAX_AMOUNT).contains(&input.amount) {
        return Err(AppError::InvalidInput("amount range".into()));
    }
    if !(0..=MAX_AMOUNT).contains(&input.fee) {
        return Err(AppError::InvalidInput("fee range".into()));
    }
    if input.occurred_at <= 0 {
        return Err(AppError::InvalidInput("occurred_at".into()));
    }
    Ok(CleanTransfer {
        title: clean_optional_text(Some(&input.title), MAX_TITLE_LEN)?.unwrap_or_default(),
        note: clean_optional_text(input.note.as_deref(), MAX_NOTE_LEN)?,
    })
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;

    fn input(from: i64, to: i64, amount: i64, fee: i64) -> TransferInput {
        TransferInput {
            from_account_id: from,
            to_account_id: to,
            amount,
            fee,
            title: String::new(),
            note: None,
            occurred_at: 1_700_000_000_000,
        }
    }

    #[test]
    fn title_is_trimmed_and_bounded() {
        let mut data = input(1, 2, 100, 0);
        data.title = "  Gửi mẹ ".into();
        assert_eq!(clean(&data).unwrap().title, "Gửi mẹ");
        data.title = "a".repeat(MAX_TITLE_LEN + 1);
        assert!(clean(&data).is_err());
    }

    #[test]
    fn rejects_same_account() {
        assert!(clean(&input(1, 1, 100, 0)).is_err());
        assert!(clean(&input(1, 2, 100, 0)).is_ok());
    }

    #[test]
    fn amount_positive_fee_non_negative() {
        assert!(clean(&input(1, 2, 0, 0)).is_err());
        assert!(clean(&input(1, 2, -1, 0)).is_err());
        assert!(clean(&input(1, 2, 100, -1)).is_err());
        assert!(clean(&input(1, 2, 100, MAX_AMOUNT + 1)).is_err());
        assert!(clean(&input(1, 2, 100, 0)).is_ok());
    }

    #[test]
    fn note_is_cleaned() {
        let mut data = input(1, 2, 100, 0);
        data.note = Some("  rút  ".into());
        assert_eq!(clean(&data).unwrap().note.as_deref(), Some("rút"));
        data.note = Some("a".repeat(MAX_NOTE_LEN + 1));
        assert!(clean(&data).is_err());
    }
}
