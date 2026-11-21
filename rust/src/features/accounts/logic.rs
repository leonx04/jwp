//! Nghiệp vụ thuần của ví: kiểm tra đầu vào và tính tổng.

use super::model::{Account, AccountInput};
use crate::core::{
    error::{AppError, AppResult},
    money::{MAX_AMOUNT, checked_sum},
    validate::{check_color, check_icon, clean_name},
};

pub const MAX_NAME_LEN: usize = 60;

/// Dữ liệu ví đã làm sạch, sẵn sàng ghi DB.
#[derive(Debug, Default, PartialEq, Eq)]
pub struct CleanAccount {
    pub name: String,
    pub color: Option<String>,
    pub initial_balance: i64,
    pub credit_limit: Option<i64>,
    pub statement_day: Option<i64>,
    pub due_day: Option<i64>,
    pub payment_account_id: Option<i64>,
    pub icon: Option<String>,
}

/// Ngày trong tháng phải từ 1 đến 31.
fn check_day(day: Option<i64>) -> AppResult<Option<i64>> {
    match day {
        Some(d) if !(1..=31).contains(&d) => Err(AppError::InvalidInput("day of month".into())),
        other => Ok(other),
    }
}

pub fn clean(input: &AccountInput) -> AppResult<CleanAccount> {
    // Ví tín dụng có thể bắt đầu âm, nên cho phép số dư ban đầu âm.
    if input.initial_balance.unsigned_abs() > MAX_AMOUNT.unsigned_abs() {
        return Err(AppError::InvalidInput("initial balance".into()));
    }
    if input
        .credit_limit
        .is_some_and(|l| !(0..=MAX_AMOUNT).contains(&l))
    {
        return Err(AppError::InvalidInput("credit limit".into()));
    }
    Ok(CleanAccount {
        name: clean_name(&input.name, MAX_NAME_LEN)?,
        color: check_color(input.color.as_deref())?,
        initial_balance: input.initial_balance,
        credit_limit: input.credit_limit,
        statement_day: check_day(input.statement_day)?,
        due_day: check_day(input.due_day)?,
        payment_account_id: input.payment_account_id,
        icon: check_icon(input.icon.as_deref())?,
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
            credit_limit: None,
            statement_day: None,
            due_day: None,
            payment_account_id: None,
            icon: None,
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
            credit_limit: None,
            statement_day: None,
            due_day: None,
            payment_account_id: None,
            icon: None,
        }
    }

    #[test]
    fn credit_fields_are_validated() {
        let mut data = input("Thẻ", 0);
        data.credit_limit = Some(10_000_000);
        data.statement_day = Some(25);
        data.due_day = Some(15);
        let clean = clean(&data).unwrap();
        assert_eq!(
            (clean.credit_limit, clean.statement_day, clean.due_day),
            (Some(10_000_000), Some(25), Some(15))
        );

        for bad_day in [0, 32, -1] {
            let mut d = input("Thẻ", 0);
            d.due_day = Some(bad_day);
            assert!(super::clean(&d).is_err(), "ngày {bad_day}");
        }
        let mut negative_limit = input("Thẻ", 0);
        negative_limit.credit_limit = Some(-1);
        assert!(super::clean(&negative_limit).is_err());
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
