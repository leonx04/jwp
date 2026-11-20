//! Truy vấn SQL cho ngân sách và tính số đã chi trong kỳ.

use rusqlite::{Connection, OptionalExtension, params};

use super::{
    logic::{CleanBudget, compute, cycle_containing, period_ms},
    model::{Budget, BudgetProgress, WeekendRule},
};
use crate::core::{
    calendar::local_date,
    error::{AppError, AppResult},
};

fn ids(conn: &Connection, sql: &str, budget_id: i64) -> AppResult<Vec<i64>> {
    let mut stmt = conn.prepare(sql)?;
    let rows = stmt.query_map(params![budget_id], |r| r.get(0))?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

fn load(conn: &Connection, id: i64) -> AppResult<Budget> {
    let (name, amount, start_day, weekend_rule): (String, i64, Option<u32>, WeekendRule) = conn
        .query_row(
            "SELECT name, amount, start_day, weekend_rule FROM budgets WHERE id = ?1",
            params![id],
            |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?, r.get(3)?)),
        )
        .optional()?
        .ok_or_else(|| AppError::NotFound(format!("budget {id}")))?;
    Ok(Budget {
        id,
        name,
        amount,
        start_day,
        weekend_rule,
        category_ids: ids(
            conn,
            "SELECT category_id FROM budget_categories WHERE budget_id = ?1 ORDER BY category_id",
            id,
        )?,
        account_ids: ids(
            conn,
            "SELECT account_id FROM budget_accounts WHERE budget_id = ?1 ORDER BY account_id",
            id,
        )?,
    })
}

pub fn list(conn: &Connection) -> AppResult<Vec<Budget>> {
    let mut stmt = conn.prepare("SELECT id FROM budgets ORDER BY id")?;
    let all: Vec<i64> = stmt
        .query_map([], |r| r.get(0))?
        .collect::<Result<Vec<_>, _>>()?;
    all.into_iter().map(|id| load(conn, id)).collect()
}

fn check_exists(conn: &Connection, table: &str, id: i64) -> AppResult<()> {
    // `table` chỉ nhận giá trị cố định trong file này, không bao giờ từ người dùng.
    let sql = format!("SELECT EXISTS(SELECT 1 FROM {table} WHERE id = ?1)");
    let found: bool = conn.query_row(&sql, params![id], |r| r.get(0))?;
    if found {
        Ok(())
    } else {
        Err(AppError::NotFound(format!("{table} {id}")))
    }
}

fn write_links(conn: &Connection, budget_id: i64, data: &CleanBudget) -> AppResult<()> {
    for id in &data.category_ids {
        check_exists(conn, "categories", *id)?;
    }
    for id in &data.account_ids {
        check_exists(conn, "accounts", *id)?;
    }
    conn.execute(
        "DELETE FROM budget_categories WHERE budget_id = ?1",
        params![budget_id],
    )?;
    conn.execute(
        "DELETE FROM budget_accounts WHERE budget_id = ?1",
        params![budget_id],
    )?;
    for id in &data.category_ids {
        conn.execute(
            "INSERT INTO budget_categories (budget_id, category_id) VALUES (?1, ?2)",
            params![budget_id, id],
        )?;
    }
    for id in &data.account_ids {
        conn.execute(
            "INSERT INTO budget_accounts (budget_id, account_id) VALUES (?1, ?2)",
            params![budget_id, id],
        )?;
    }
    Ok(())
}

pub fn insert(conn: &Connection, data: &CleanBudget, now_ms: i64) -> AppResult<Budget> {
    let tx = conn.unchecked_transaction()?;
    tx.execute(
        "INSERT INTO budgets (name, amount, start_day, weekend_rule, created_at, updated_at)
         VALUES (?1, ?2, ?3, ?4, ?5, ?5)",
        params![
            data.name,
            data.amount,
            data.start_day,
            data.weekend_rule,
            now_ms
        ],
    )?;
    let id = tx.last_insert_rowid();
    write_links(&tx, id, data)?;
    tx.commit()?;
    load(conn, id)
}

pub fn update(conn: &Connection, id: i64, data: &CleanBudget, now_ms: i64) -> AppResult<Budget> {
    load(conn, id)?; // báo not_found sớm
    let tx = conn.unchecked_transaction()?;
    tx.execute(
        "UPDATE budgets SET name = ?2, amount = ?3, start_day = ?4, weekend_rule = ?5, updated_at = ?6
         WHERE id = ?1",
        params![id, data.name, data.amount, data.start_day, data.weekend_rule, now_ms],
    )?;
    write_links(&tx, id, data)?;
    tx.commit()?;
    load(conn, id)
}

pub fn delete(conn: &Connection, id: i64) -> AppResult<()> {
    let changed = conn.execute("DELETE FROM budgets WHERE id = ?1", params![id])?;
    if changed == 0 {
        return Err(AppError::NotFound(format!("budget {id}")));
    }
    Ok(())
}

/// Tổng chi của ngân sách trong `[from, to)`. Bỏ qua khoản điều chỉnh số dư.
fn spent(conn: &Connection, budget_id: i64, from: i64, to: i64) -> AppResult<i64> {
    Ok(conn.query_row(
        "SELECT COALESCE(SUM(t.amount), 0)
         FROM transactions t
         WHERE t.kind = 'expense' AND t.is_adjustment = 0
           AND t.occurred_at >= ?2 AND t.occurred_at < ?3
           AND (NOT EXISTS (SELECT 1 FROM budget_categories WHERE budget_id = ?1)
                OR t.category_id IN (SELECT category_id FROM budget_categories WHERE budget_id = ?1))
           AND (NOT EXISTS (SELECT 1 FROM budget_accounts WHERE budget_id = ?1)
                OR t.account_id IN (SELECT account_id FROM budget_accounts WHERE budget_id = ?1))",
        params![budget_id, from, to],
        |r| r.get(0),
    )?)
}

/// Tiến độ của một ngân sách tại thời điểm `now_ms`.
pub fn progress_of(
    conn: &Connection,
    budget: Budget,
    now_ms: i64,
    default_start_day: u32,
) -> AppResult<BudgetProgress> {
    let today = local_date(now_ms);
    let start_day = budget.start_day.unwrap_or(default_start_day);
    let (start, end) = cycle_containing(today, start_day, budget.weekend_rule);
    let (from, to) = period_ms(start, end);
    let used = spent(conn, budget.id, from, to)?;
    let c = compute(budget.amount, used, today, start, end);
    Ok(BudgetProgress {
        budget,
        period_start: from,
        period_end: to,
        spent: used,
        remaining: c.remaining,
        ratio: c.ratio,
        state: c.state,
        days_left: c.days_left,
        per_day: c.per_day,
        projected: c.projected,
        will_exceed: c.will_exceed,
    })
}

/// Tiến độ mọi ngân sách.
pub fn progress_all(
    conn: &Connection,
    now_ms: i64,
    default_start_day: u32,
) -> AppResult<Vec<BudgetProgress>> {
    list(conn)?
        .into_iter()
        .map(|b| progress_of(conn, b, now_ms, default_start_day))
        .collect()
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::{
        core::{
            calendar::{Date, local_start_ms},
            db::open_in_memory,
        },
        features::budgets::{
            logic::clean,
            model::{BudgetInput, BudgetState},
        },
    };

    fn ms(y: i32, m: u32, d: u32, hour: i64) -> i64 {
        local_start_ms(Date {
            year: y,
            month: m,
            day: d,
        }) + hour * 3_600_000
    }

    fn setup() -> Connection {
        let conn = open_in_memory().unwrap();
        conn.execute(
            "INSERT INTO accounts (name, kind, created_at, updated_at) VALUES ('A', 'cash', 1, 1), ('B', 'cash', 1, 1)",
            [],
        )
        .unwrap();
        conn
    }

    fn expense(conn: &Connection, account: i64, category: Option<i64>, amount: i64, at: i64) {
        conn.execute(
            "INSERT INTO transactions (account_id, category_id, kind, amount, occurred_at, created_at, updated_at)
             VALUES (?1, ?2, 'expense', ?3, ?4, 1, 1)",
            params![account, category, amount, at],
        )
        .unwrap();
    }

    fn input(name: &str, amount: i64) -> BudgetInput {
        BudgetInput {
            name: name.into(),
            amount,
            start_day: None,
            weekend_rule: WeekendRule::None,
            category_ids: vec![],
            account_ids: vec![],
        }
    }

    fn make(conn: &Connection, data: &BudgetInput) -> Budget {
        insert(conn, &clean(data).unwrap(), 1).unwrap()
    }

    #[test]
    fn crud_roundtrip_with_links() {
        let conn = setup();
        let mut data = input("Ăn uống", 3_000_000);
        data.category_ids = vec![1, 2];
        data.account_ids = vec![1];
        let b = make(&conn, &data);
        assert_eq!(b.category_ids, vec![1, 2]);
        assert_eq!(b.account_ids, vec![1]);

        data.name = "Ăn ngoài".into();
        data.category_ids = vec![2];
        data.account_ids = vec![];
        let updated = update(&conn, b.id, &clean(&data).unwrap(), 2).unwrap();
        assert_eq!(updated.name, "Ăn ngoài");
        assert_eq!(updated.category_ids, vec![2]);
        assert!(updated.account_ids.is_empty());

        delete(&conn, b.id).unwrap();
        assert!(list(&conn).unwrap().is_empty());
        assert_eq!(delete(&conn, b.id).unwrap_err().code(), "not_found");
    }

    #[test]
    fn unknown_category_or_account_is_rejected_and_nothing_saved() {
        let conn = setup();
        let mut data = input("X", 1);
        data.category_ids = vec![9999];
        assert_eq!(
            insert(&conn, &clean(&data).unwrap(), 1).unwrap_err().code(),
            "not_found"
        );
        assert!(list(&conn).unwrap().is_empty()); // giao dịch DB đã hoàn tác
        data.category_ids = vec![];
        data.account_ids = vec![9999];
        assert!(insert(&conn, &clean(&data).unwrap(), 1).is_err());
    }

    #[test]
    fn progress_counts_only_matching_expenses_in_current_cycle() {
        let conn = setup();
        let mut data = input("Tháng", 1_000);
        data.category_ids = vec![1];
        let b = make(&conn, &data);
        let now = ms(2026, 11, 21, 12);

        expense(&conn, 1, Some(1), 100, ms(2026, 11, 5, 9)); // tính
        expense(&conn, 2, Some(1), 50, ms(2026, 11, 20, 9)); // tính (mọi ví)
        expense(&conn, 1, Some(2), 400, ms(2026, 11, 6, 9)); // khác danh mục
        expense(&conn, 1, Some(1), 300, ms(2026, 10, 31, 23)); // kỳ trước
        expense(&conn, 1, Some(1), 700, ms(2026, 12, 1, 0)); // kỳ sau (đúng ranh giới)
        conn.execute(
            "INSERT INTO transactions (account_id, category_id, kind, amount, occurred_at, is_adjustment, created_at, updated_at)
             VALUES (1, 1, 'expense', 900, ?1, 1, 1, 1)",
            params![ms(2026, 11, 7, 9)],
        )
        .unwrap(); // điều chỉnh số dư: bỏ qua

        let p = progress_of(&conn, b, now, 1).unwrap();
        assert_eq!(p.spent, 150);
        assert_eq!(p.remaining, 850);
        assert_eq!(p.state, BudgetState::Ok);
        assert_eq!(p.period_start, ms(2026, 11, 1, 0));
        assert_eq!(p.period_end, ms(2026, 12, 1, 0));
    }

    #[test]
    fn account_filter_and_over_state() {
        let conn = setup();
        let mut data = input("Ví A", 500);
        data.account_ids = vec![1];
        let b = make(&conn, &data);
        expense(&conn, 1, None, 600, ms(2026, 11, 3, 9));
        expense(&conn, 2, None, 9_999, ms(2026, 11, 3, 9)); // ví khác
        let p = progress_of(&conn, b, ms(2026, 11, 21, 12), 1).unwrap();
        assert_eq!((p.spent, p.state), (600, BudgetState::Over));
        assert_eq!(p.remaining, -100);
    }

    #[test]
    fn own_start_day_overrides_default() {
        let conn = setup();
        let mut data = input("Lương 15", 1_000);
        data.start_day = Some(15);
        let b = make(&conn, &data);
        expense(&conn, 1, None, 10, ms(2026, 11, 14, 9)); // kỳ trước
        expense(&conn, 1, None, 20, ms(2026, 11, 16, 9));
        let p = progress_of(&conn, b, ms(2026, 11, 21, 12), 1).unwrap();
        assert_eq!(p.spent, 20);
        assert_eq!(p.period_start, ms(2026, 11, 15, 0));
    }

    #[test]
    fn deleting_a_category_unlinks_it_from_budgets() {
        let conn = setup();
        conn.execute(
            "INSERT INTO categories (name, kind, created_at, updated_at) VALUES ('Tự tạo', 'expense', 1, 1)",
            [],
        )
        .unwrap();
        let cat = conn.last_insert_rowid();
        let mut data = input("X", 1);
        data.category_ids = vec![cat];
        let b = make(&conn, &data);
        conn.execute("DELETE FROM categories WHERE id = ?1", params![cat])
            .unwrap();
        assert!(load(&conn, b.id).unwrap().category_ids.is_empty());
    }
}
