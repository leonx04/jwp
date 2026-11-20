//! Nghiệp vụ thuần của ví: kiểm tra đầu vào và tính tổng.

use super::model::{Account, AccountInput};
use crate::core::{
    error::{AppError, AppResult},
    money::{MAX_AMOUNT, checked_sum},
    validate::{check_color, clean_name},
};

pub const MAX_NAME_LEN: usize = 60;

/// Dữ liệu ví đã làm sạch, sẵn sàng ghi DB.
#[derive(Debug, PartialEq, Eq)]
pub struct CleanAccount {
    pub name: String,
    pub color: Option<String>,
    pub initial_balance: i64,
}

pub fn clean(input: &AccountInput) -> AppResult<CleanAccount> {
    // Ví tín dụng có thể bắt đầu âm, nên cho phép số dư ban đầu âm.
    if input.initial_balance.unsigned_abs() > MAX_AMOUNT.unsigned_abs() {
        return Err(AppError::InvalidInput("initial balance".into()));
    }
    Ok(CleanAccount {
        name: clean_name(&input.name, MAX_NAME_LEN)?,
        color: check_color(input.color.as_deref())?,
        initial_balance: input.initial_balance,
    })
}

/// Tổng số dư các ví được tính vào tổng và chưa lưu trữ.
pub fn total_balance(accounts: &[Account]) -> AppResult<i64> {
    checked_sum(
        accounts
            .iter()
            .filter(|a| a.include_in_total && !a.archived)
            .map(|a| a.balance),
    )
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::features::accounts::model::AccountKind;

    fn input(name: &str, balance: i64) -> AccountInput {
        AccountInput {
            name: name.into(),
            kind: AccountKind::Cash,
            initial_balance: balance,
            color: None,
            include_in_total: true,
        }
    }

    fn account(balance: i64, include: bool, archived: bool) -> Account {
        Account {
            id: 1,
            name: "x".into(),
            kind: AccountKind::Cash,
            initial_balance: 0,
            balance,
            color: None,
            include_in_total: include,
            archived,
        }
    }

    #[test]
    fn clean_trims_and_validates() {
        assert_eq!(clean(&input("  Ví  ", 5)).unwrap().name, "Ví");
        assert!(clean(&input("", 0)).is_err());
        assert!(clean(&input("ok", MAX_AMOUNT + 1)).is_err());
        assert!(clean(&input("ok", -MAX_AMOUNT)).is_ok());
    }

    #[test]
    fn total_skips_excluded_and_archived() {
        let list = [
            account(100, true, false),
            account(50, false, false),
            account(70, true, true),
            account(-30, true, false),
        ];
        assert_eq!(total_balance(&list).unwrap(), 70);
    }
}
