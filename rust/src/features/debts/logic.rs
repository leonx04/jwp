//! Nghiệp vụ thuần của sổ nợ.

use super::model::{DebtDirection, DebtInput, DebtRecordInput, DebtRecordType};
use crate::core::{
    calendar::Date,
    error::{AppError, AppResult},
    flow::Flow,
    money::MAX_AMOUNT,
    text::normalize_for_search,
    validate::{clean_name, clean_optional_text},
};

pub const MAX_NAME_LEN: usize = 60;
pub const MAX_TITLE_LEN: usize = 80;
pub const MAX_NOTE_LEN: usize = 500;

fn invalid(what: &str) -> AppError {
    AppError::InvalidInput(what.to_owned())
}

/// Khoản nợ đã làm sạch.
#[derive(Debug, PartialEq, Eq)]
pub struct CleanDebt {
    pub person_name: String,
    pub person_key: String,
    pub title: String,
    pub note: Option<String>,
    pub due_date: Option<Date>,
}

pub fn clean_debt(input: &DebtInput) -> AppResult<CleanDebt> {
    if !(1..=MAX_AMOUNT).contains(&input.amount) {
        return Err(invalid("debt amount"));
    }
    if input.occurred_at <= 0 {
        return Err(invalid("occurred_at"));
    }
    let person_name = clean_name(&input.person_name, MAX_NAME_LEN)?;
    let title = if input.title.trim().is_empty() {
        String::new()
    } else {
        clean_name(&input.title, MAX_TITLE_LEN)?
    };
    let due_date = input
        .due_date
        .as_deref()
        .filter(|t| !t.trim().is_empty())
        .map(|t| Date::parse_iso(t).ok_or_else(|| invalid("due date")))
        .transpose()?;
    Ok(CleanDebt {
        person_key: normalize_for_search(&person_name),
        person_name,
        title,
        note: clean_optional_text(input.note.as_deref(), MAX_NOTE_LEN)?,
        due_date,
    })
}

/// Lần ghi đã làm sạch.
#[derive(Debug, PartialEq, Eq)]
pub struct CleanRecord {
    pub note: Option<String>,
}

pub fn clean_record(input: &DebtRecordInput) -> AppResult<CleanRecord> {
    if !(1..=MAX_AMOUNT).contains(&input.amount) {
        return Err(invalid("record amount"));
    }
    if input.occurred_at <= 0 {
        return Err(invalid("occurred_at"));
    }
    Ok(CleanRecord {
        note: clean_optional_text(input.note.as_deref(), MAX_NOTE_LEN)?,
    })
}

/// Các tổng của một khoản nợ.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default)]
pub struct Totals {
    pub repaid: i64,
    pub increased: i64,
    pub interest: i64,
}

impl Totals {
    pub fn add(&mut self, kind: DebtRecordType, amount: i64) {
        match kind {
            DebtRecordType::Repay => self.repaid = self.repaid.saturating_add(amount),
            DebtRecordType::Increase => self.increased = self.increased.saturating_add(amount),
            DebtRecordType::Interest => self.interest = self.interest.saturating_add(amount),
        }
    }

    /// Còn nợ = gốc + thêm + lãi − đã trả.
    pub fn outstanding(&self, principal: i64) -> i64 {
        principal
            .saturating_add(self.increased)
            .saturating_add(self.interest)
            .saturating_sub(self.repaid)
    }
}

/// Chiều của giao dịch ví khi ghi một lần: cho vay đi ra, đi vay vào; trả bớt thì ngược lại.
/// Tiền lãi không động vào ví (`None`).
pub fn wallet_flow(direction: DebtDirection, kind: DebtRecordType) -> Option<Flow> {
    let outgoing_when_creating = direction == DebtDirection::Lent;
    match kind {
        DebtRecordType::Interest => None,
        // Cho vay / vay thêm: cùng chiều với lúc tạo khoản nợ
        DebtRecordType::Increase => Some(if outgoing_when_creating {
            Flow::Expense
        } else {
            Flow::Income
        }),
        // Trả bớt: ngược chiều
        DebtRecordType::Repay => Some(if outgoing_when_creating {
            Flow::Income
        } else {
            Flow::Expense
        }),
    }
}

/// Chiều của giao dịch ví lúc tạo khoản nợ.
pub fn creation_flow(direction: DebtDirection) -> Flow {
    wallet_flow(direction, DebtRecordType::Increase).unwrap_or(Flow::Expense)
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;

    fn input() -> DebtInput {
        DebtInput {
            person_name: "  Nguyễn Văn A ".into(),
            direction: DebtDirection::Lent,
            amount: 2_000_000,
            title: "".into(),
            occurred_at: 1_700_000_000_000,
            due_date: Some("2026-12-31".into()),
            note: None,
            account_id: None,
        }
    }

    #[test]
    fn debt_is_cleaned() {
        let c = clean_debt(&input()).unwrap();
        assert_eq!(c.person_name, "Nguyễn Văn A");
        assert_eq!(c.person_key, "nguyen van a");
        assert_eq!(
            c.due_date,
            Some(Date {
                year: 2026,
                month: 12,
                day: 31
            })
        );
    }

    #[test]
    fn debt_rejects_bad_input() {
        let mut i = input();
        i.amount = 0;
        assert!(clean_debt(&i).is_err());
        let mut i = input();
        i.person_name = "  ".into();
        assert!(clean_debt(&i).is_err());
        let mut i = input();
        i.due_date = Some("2026-02-30".into());
        assert!(clean_debt(&i).is_err());
        let mut i = input();
        i.due_date = Some("  ".into()); // rỗng = không có hạn
        assert_eq!(clean_debt(&i).unwrap().due_date, None);
    }

    #[test]
    fn record_amount_must_be_positive() {
        let rec = |amount| DebtRecordInput {
            debt_id: 1,
            kind: DebtRecordType::Repay,
            amount,
            occurred_at: 1,
            note: None,
            account_id: None,
        };
        assert!(clean_record(&rec(0)).is_err());
        assert!(clean_record(&rec(MAX_AMOUNT + 1)).is_err());
        assert!(clean_record(&rec(5)).is_ok());
    }

    #[test]
    fn outstanding_combines_principal_increase_interest_and_repayment() {
        let mut t = Totals::default();
        t.add(DebtRecordType::Repay, 300);
        t.add(DebtRecordType::Increase, 500);
        t.add(DebtRecordType::Interest, 50);
        assert_eq!(t.outstanding(1_000), 1_250);
        assert_eq!(Totals::default().outstanding(1_000), 1_000);
    }

    #[test]
    fn wallet_flow_depends_on_direction_and_kind() {
        use DebtDirection::*;
        use DebtRecordType::*;
        assert_eq!(wallet_flow(Lent, Increase), Some(Flow::Expense));
        assert_eq!(wallet_flow(Lent, Repay), Some(Flow::Income));
        assert_eq!(wallet_flow(Borrowed, Increase), Some(Flow::Income));
        assert_eq!(wallet_flow(Borrowed, Repay), Some(Flow::Expense));
        assert_eq!(wallet_flow(Lent, Interest), None);
        assert_eq!(creation_flow(Lent), Flow::Expense);
        assert_eq!(creation_flow(Borrowed), Flow::Income);
    }
}

/// Số người khác tối đa trong một hoá đơn chia.
pub const MAX_SPLIT_PEOPLE: usize = 20;

/// Phần của mình và của mỗi người khác khi chia đều `total` cho `people` người khác và chính mình.
/// Số dư khi chia không hết thuộc về mình (người trả hoá đơn), nên mỗi người khác luôn là số tròn dưới.
pub fn split_equal(total: i64, people: usize) -> AppResult<(i64, i64)> {
    if !(1..=MAX_SPLIT_PEOPLE).contains(&people) {
        return Err(invalid("split people"));
    }
    let parties = i64::try_from(people + 1).map_err(|_| invalid("split people"))?;
    if !(parties..=MAX_AMOUNT).contains(&total) {
        return Err(invalid("split total"));
    }
    let each = total / parties;
    Ok((total - each * (parties - 1), each))
}

/// Tên những người cùng chia: bỏ tên rỗng, không trùng nhau (không phân biệt dấu / hoa thường).
pub fn clean_split_people(names: &[String]) -> AppResult<Vec<String>> {
    let mut seen = std::collections::BTreeSet::new();
    let mut out = Vec::new();
    for raw in names.iter().filter(|n| !n.trim().is_empty()) {
        let name = clean_name(raw, MAX_NAME_LEN)?;
        if seen.insert(normalize_for_search(&name)) {
            out.push(name);
        }
    }
    Ok(out)
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod split_tests {
    use super::*;

    #[test]
    fn remainder_stays_with_the_payer() {
        assert_eq!(split_equal(100_000, 3).unwrap(), (25_000, 25_000));
        assert_eq!(split_equal(100_001, 3).unwrap(), (25_001, 25_000));
        assert_eq!(split_equal(10, 2).unwrap(), (4, 3));
    }

    #[test]
    fn split_rejects_bad_counts_and_tiny_totals() {
        assert!(split_equal(100_000, 0).is_err());
        assert!(split_equal(100_000, MAX_SPLIT_PEOPLE + 1).is_err());
        assert!(split_equal(2, 2).is_err());
        assert!(split_equal(3, 2).is_ok());
    }

    #[test]
    fn people_are_trimmed_and_deduplicated() {
        let names = ["  Lan ".to_owned(), "lan".to_owned(), String::new(), "Minh".to_owned()];
        assert_eq!(clean_split_people(&names).unwrap(), vec!["Lan".to_owned(), "Minh".to_owned()]);
    }
}
