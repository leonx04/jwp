//! Cảnh báo ngân sách ngay sau khi lưu một khoản chi: chỉ báo khi khoản đó làm ngân sách
//! **vượt qua** một mức (từ dưới 80% lên "sắp hết", hoặc từ chưa vượt lên "đã vượt").

use rusqlite::Connection;

use super::{
    model::{Budget, BudgetAlert, BudgetState},
    repo::progress_all,
};
use crate::{
    core::{error::AppResult, flow::Flow},
    features::transactions::{model::Transaction, repo as transactions},
};

/// Mức dùng của ngân sách theo số đã chi. Khớp quy tắc của tiến độ: từ 80% là sắp hết, quá hạn mức là vượt.
pub fn state_for(spent: i64, amount: i64) -> BudgetState {
    if spent > amount {
        BudgetState::Over
    } else if amount > 0 && i128::from(spent) * 5 >= i128::from(amount) * 4 {
        BudgetState::Warning
    } else {
        BudgetState::Ok
    }
}

fn rank(state: BudgetState) -> u8 {
    match state {
        BudgetState::Ok => 0,
        BudgetState::Warning => 1,
        BudgetState::Over => 2,
    }
}

/// Ngân sách có tính khoản chi này không (không lọc = tính hết).
fn applies(budget: &Budget, tx: &Transaction) -> bool {
    let category_ok = budget.category_ids.is_empty()
        || tx.category_id.is_some_and(|c| budget.category_ids.contains(&c));
    let account_ok = budget.account_ids.is_empty() || budget.account_ids.contains(&tx.account_id);
    category_ok && account_ok
}

/// Các ngân sách mà khoản chi `transaction_id` vừa đẩy qua mức mới, nặng nhất trước.
/// Thu nhập, khoản điều chỉnh số dư và khoản ngoài kỳ hiện tại thì không có cảnh báo.
pub fn alerts_for_transaction(
    conn: &Connection,
    transaction_id: i64,
    now_ms: i64,
    default_start_day: u32,
) -> AppResult<Vec<BudgetAlert>> {
    let tx = transactions::get(conn, transaction_id)?;
    if tx.kind != Flow::Expense || tx.is_adjustment {
        return Ok(Vec::new());
    }
    let mut alerts: Vec<BudgetAlert> = progress_all(conn, now_ms, default_start_day)?
        .into_iter()
        .filter(|p| applies(&p.budget, &tx))
        .filter(|p| (p.period_start..p.period_end).contains(&tx.occurred_at))
        .filter_map(|p| {
            let before = state_for(p.spent - tx.amount, p.budget.amount);
            let now = state_for(p.spent, p.budget.amount);
            (rank(now) > rank(before)).then(|| BudgetAlert {
                budget_id: p.budget.id,
                name: p.budget.name.clone(),
                state: now,
                spent: p.spent,
                amount: p.budget.amount,
                remaining: p.remaining,
            })
        })
        .collect();
    alerts.sort_by_key(|a| std::cmp::Reverse(rank(a.state)));
    Ok(alerts)
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use rusqlite::params;

    use super::*;
    use crate::{
        core::db::open_in_memory,
        features::budgets::{logic::clean, model::BudgetInput, repo::insert},
    };

    const NOW: i64 = 1_800_000_000_000; // 2027-01-15

    fn day(offset_days: i64) -> i64 {
        NOW - offset_days * 86_400_000
    }

    fn setup(limit: i64, categories: Vec<i64>) -> Connection {
        let conn = open_in_memory().unwrap();
        conn.execute("INSERT INTO accounts (name, kind, created_at, updated_at) VALUES ('A', 'cash', 1, 1)", [])
            .unwrap();
        conn.execute("INSERT INTO accounts (name, kind, created_at, updated_at) VALUES ('B', 'cash', 1, 1)", [])
            .unwrap();
        let input = BudgetInput {
            name: "Ăn uống".into(),
            amount: limit,
            start_day: Some(1),
            weekend_rule: crate::core::weekend::WeekendRule::None,
            category_ids: categories,
            account_ids: vec![],
        };
        insert(&conn, &clean(&input).unwrap(), 1).unwrap();
        conn
    }

    fn add(conn: &Connection, account: i64, cat: Option<i64>, kind: &str, amount: i64, at: i64) -> i64 {
        conn.execute(
            "INSERT INTO transactions (account_id, category_id, kind, amount, occurred_at, created_at, updated_at)
             VALUES (?1, ?2, ?3, ?4, ?5, 1, 1)",
            params![account, cat, kind, amount, at],
        )
        .unwrap();
        conn.last_insert_rowid()
    }

    #[test]
    fn state_thresholds() {
        assert_eq!(state_for(0, 100), BudgetState::Ok);
        assert_eq!(state_for(79, 100), BudgetState::Ok);
        assert_eq!(state_for(80, 100), BudgetState::Warning);
        assert_eq!(state_for(100, 100), BudgetState::Warning);
        assert_eq!(state_for(101, 100), BudgetState::Over);
        assert_eq!(state_for(1, 0), BudgetState::Over);
        assert_eq!(state_for(0, 0), BudgetState::Ok);
    }

    #[test]
    fn warns_only_when_crossing_a_level() {
        let conn = setup(1_000, vec![]);
        let first = add(&conn, 1, None, "expense", 500, day(3));
        assert!(alerts_for_transaction(&conn, first, NOW, 1).unwrap().is_empty());

        let second = add(&conn, 1, None, "expense", 350, day(2)); // 850 = 85%
        let a = alerts_for_transaction(&conn, second, NOW, 1).unwrap();
        assert_eq!(a.len(), 1);
        assert_eq!((a[0].state, a[0].spent, a[0].remaining), (BudgetState::Warning, 850, 150));

        let third = add(&conn, 1, None, "expense", 10, day(1)); // 860: vẫn sắp hết, không báo lại
        assert!(alerts_for_transaction(&conn, third, NOW, 1).unwrap().is_empty());

        let fourth = add(&conn, 1, None, "expense", 200, day(1)); // 1060: vượt
        let a = alerts_for_transaction(&conn, fourth, NOW, 1).unwrap();
        assert_eq!(a[0].state, BudgetState::Over);
    }

    #[test]
    fn jumping_straight_to_over_reports_over() {
        let conn = setup(1_000, vec![]);
        let big = add(&conn, 1, None, "expense", 2_000, day(1));
        assert_eq!(alerts_for_transaction(&conn, big, NOW, 1).unwrap()[0].state, BudgetState::Over);
    }

    #[test]
    fn ignores_income_other_categories_and_old_periods() {
        let conn = setup(1_000, vec![7]);
        let income = add(&conn, 1, Some(7), "income", 5_000, day(1));
        assert!(alerts_for_transaction(&conn, income, NOW, 1).unwrap().is_empty());
        let other_category = add(&conn, 1, Some(8), "expense", 5_000, day(1));
        assert!(alerts_for_transaction(&conn, other_category, NOW, 1).unwrap().is_empty());
        let old = add(&conn, 1, Some(7), "expense", 5_000, day(120)); // kỳ cũ
        assert!(alerts_for_transaction(&conn, old, NOW, 1).unwrap().is_empty());
        let matching = add(&conn, 1, Some(7), "expense", 5_000, day(1));
        assert_eq!(alerts_for_transaction(&conn, matching, NOW, 1).unwrap().len(), 1);
    }

    #[test]
    fn missing_transaction_is_not_found() {
        let conn = setup(1_000, vec![]);
        assert!(alerts_for_transaction(&conn, 999, NOW, 1).is_err());
    }
}
