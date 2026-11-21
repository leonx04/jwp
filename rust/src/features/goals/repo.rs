//! Truy vấn SQL cho mục tiêu tiết kiệm.

use rusqlite::{Connection, OptionalExtension, Row, params};

use super::{
    logic::{CleanGoal, progress},
    model::{Goal, GoalInput, GoalView},
};
use crate::{
    core::{
        calendar::Date,
        error::{AppError, AppResult},
        money::MAX_AMOUNT,
    },
    features::accounts::repo as accounts,
};

const SELECT: &str = "
    SELECT id, name, target_amount, account_id, saved_amount, deadline, icon, color, note
    FROM goals";

fn map_row(row: &Row<'_>) -> rusqlite::Result<Goal> {
    Ok(Goal {
        id: row.get(0)?,
        name: row.get(1)?,
        target_amount: row.get(2)?,
        account_id: row.get(3)?,
        saved_amount: row.get(4)?,
        deadline: row.get(5)?,
        icon: row.get(6)?,
        color: row.get(7)?,
        note: row.get(8)?,
    })
}

pub fn get(conn: &Connection, id: i64) -> AppResult<Goal> {
    let sql = format!("{SELECT} WHERE id = ?1");
    conn.query_row(&sql, params![id], map_row)
        .optional()?
        .ok_or_else(|| AppError::NotFound(format!("goal {id}")))
}

/// Số đã có của mục tiêu: số dư ví (không âm) nếu gắn ví, không thì số đã góp tay.
fn saved_of(conn: &Connection, goal: &Goal) -> AppResult<i64> {
    match goal.account_id {
        Some(account_id) => Ok(accounts::get(conn, account_id)?.balance.max(0)),
        None => Ok(goal.saved_amount),
    }
}

fn view(conn: &Connection, goal: Goal, today: Date) -> AppResult<GoalView> {
    let saved = saved_of(conn, &goal)?;
    let deadline = goal.deadline.as_deref().and_then(Date::parse_iso);
    let p = progress(goal.target_amount, saved, deadline, today);
    Ok(GoalView { goal, progress: p })
}

/// Mọi mục tiêu theo thứ tự tạo, kèm tiến độ.
pub fn list(conn: &Connection, today: Date) -> AppResult<Vec<GoalView>> {
    let sql = format!("{SELECT} ORDER BY sort_order, id");
    let mut stmt = conn.prepare(&sql)?;
    let goals = stmt
        .query_map([], map_row)?
        .collect::<Result<Vec<_>, _>>()?;
    goals.into_iter().map(|g| view(conn, g, today)).collect()
}

pub fn get_view(conn: &Connection, id: i64, today: Date) -> AppResult<GoalView> {
    view(conn, get(conn, id)?, today)
}

/// Ví làm quỹ (nếu có) phải tồn tại.
fn check_account(conn: &Connection, account_id: Option<i64>) -> AppResult<()> {
    if let Some(id) = account_id {
        accounts::get(conn, id)?;
    }
    Ok(())
}

pub fn insert(
    conn: &Connection,
    input: &GoalInput,
    clean: &CleanGoal,
    now_ms: i64,
) -> AppResult<Goal> {
    check_account(conn, input.account_id)?;
    let order: i64 = conn.query_row(
        "SELECT COALESCE(MAX(sort_order), 0) + 1 FROM goals",
        [],
        |r| r.get(0),
    )?;
    conn.execute(
        "INSERT INTO goals
            (name, target_amount, account_id, saved_amount, deadline, icon, color, note,
             sort_order, created_at, updated_at)
         VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?10)",
        params![
            clean.name,
            input.target_amount,
            input.account_id,
            input.saved_amount,
            clean.deadline.map(Date::to_iso),
            clean.icon,
            clean.color,
            clean.note,
            order,
            now_ms
        ],
    )?;
    get(conn, conn.last_insert_rowid())
}

pub fn update(
    conn: &Connection,
    id: i64,
    input: &GoalInput,
    clean: &CleanGoal,
    now_ms: i64,
) -> AppResult<Goal> {
    get(conn, id)?; // báo not_found sớm
    check_account(conn, input.account_id)?;
    conn.execute(
        "UPDATE goals SET name = ?2, target_amount = ?3, account_id = ?4, saved_amount = ?5,
                deadline = ?6, icon = ?7, color = ?8, note = ?9, updated_at = ?10
         WHERE id = ?1",
        params![
            id,
            clean.name,
            input.target_amount,
            input.account_id,
            input.saved_amount,
            clean.deadline.map(Date::to_iso),
            clean.icon,
            clean.color,
            clean.note,
            now_ms
        ],
    )?;
    get(conn, id)
}

pub fn delete(conn: &Connection, id: i64) -> AppResult<()> {
    let changed = conn.execute("DELETE FROM goals WHERE id = ?1", params![id])?;
    if changed == 0 {
        return Err(AppError::NotFound(format!("goal {id}")));
    }
    Ok(())
}

/// Góp thêm (`delta > 0`) hoặc rút bớt (`delta < 0`) số đã góp tay. Mục tiêu gắn ví thì không góp tay được
/// (tiến độ đã là số dư ví). Số đã góp không xuống dưới 0 và không vượt giới hạn.
pub fn contribute(
    conn: &Connection,
    id: i64,
    delta: i64,
    now_ms: i64,
    today: Date,
) -> AppResult<GoalView> {
    let goal = get(conn, id)?;
    if goal.account_id.is_some() || delta == 0 {
        return Err(AppError::InvalidInput("manual contribution".into()));
    }
    let saved = goal.saved_amount.saturating_add(delta);
    if !(0..=MAX_AMOUNT).contains(&saved) {
        return Err(AppError::InvalidInput("saved amount".into()));
    }
    conn.execute(
        "UPDATE goals SET saved_amount = ?2, updated_at = ?3 WHERE id = ?1",
        params![id, saved, now_ms],
    )?;
    get_view(conn, id, today)
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::{core::db::open_in_memory, features::goals::logic::clean};

    const TODAY: Date = Date {
        year: 2026,
        month: 11,
        day: 21,
    };

    fn input(name: &str, target: i64) -> GoalInput {
        GoalInput {
            name: name.into(),
            target_amount: target,
            account_id: None,
            saved_amount: 0,
            deadline: Some("2027-03-01".into()),
            icon: None,
            color: None,
            note: None,
        }
    }

    fn make(conn: &Connection, i: &GoalInput) -> Goal {
        insert(conn, i, &clean(i).unwrap(), 1).unwrap()
    }

    fn account(conn: &Connection, initial: i64) -> i64 {
        conn.execute(
            "INSERT INTO accounts (name, kind, initial_balance, created_at, updated_at) VALUES ('Quỹ', 'bank', ?1, 1, 1)",
            params![initial],
        )
        .unwrap();
        conn.last_insert_rowid()
    }

    #[test]
    fn crud_roundtrip_and_order() {
        let conn = open_in_memory().unwrap();
        let a = make(&conn, &input("A", 100));
        let b = make(&conn, &input("B", 200));
        let names: Vec<_> = list(&conn, TODAY)
            .unwrap()
            .into_iter()
            .map(|v| v.goal.name)
            .collect();
        assert_eq!(names, ["A", "B"]);

        let mut edit = input("A2", 150);
        edit.saved_amount = 20;
        let updated = update(&conn, a.id, &edit, &clean(&edit).unwrap(), 2).unwrap();
        assert_eq!(
            (
                updated.name.as_str(),
                updated.target_amount,
                updated.saved_amount
            ),
            ("A2", 150, 20)
        );

        delete(&conn, b.id).unwrap();
        assert_eq!(list(&conn, TODAY).unwrap().len(), 1);
        assert_eq!(delete(&conn, b.id).unwrap_err().code(), "not_found");
        assert_eq!(get(&conn, 99).unwrap_err().code(), "not_found");
    }

    #[test]
    fn manual_goal_progress_uses_saved_amount() {
        let conn = open_in_memory().unwrap();
        let mut i = input("Laptop", 30_000_000);
        i.saved_amount = 6_000_000;
        let g = make(&conn, &i);
        let v = get_view(&conn, g.id, TODAY).unwrap();
        assert_eq!(
            (v.progress.saved, v.progress.percent, v.progress.remaining),
            (6_000_000, 20, 24_000_000)
        );
    }

    #[test]
    fn account_linked_goal_follows_wallet_balance_and_never_goes_negative() {
        let conn = open_in_memory().unwrap();
        let acc = account(&conn, 5_000_000);
        let mut i = input("Quỹ khẩn cấp", 10_000_000);
        i.account_id = Some(acc);
        let g = make(&conn, &i);
        assert_eq!(get_view(&conn, g.id, TODAY).unwrap().progress.percent, 50);
        conn.execute("UPDATE accounts SET initial_balance = -3000", [])
            .unwrap();
        assert_eq!(get_view(&conn, g.id, TODAY).unwrap().progress.saved, 0);
    }

    #[test]
    fn contribute_adds_withdraws_and_guards_bounds() {
        let conn = open_in_memory().unwrap();
        let g = make(&conn, &input("Du lịch", 1_000));
        let v = contribute(&conn, g.id, 300, 2, TODAY).unwrap();
        assert_eq!(v.progress.saved, 300);
        assert_eq!(
            contribute(&conn, g.id, -100, 3, TODAY)
                .unwrap()
                .progress
                .saved,
            200
        );
        assert_eq!(
            contribute(&conn, g.id, -500, 4, TODAY).unwrap_err().code(),
            "invalid_input"
        ); // không âm
        assert_eq!(
            contribute(&conn, g.id, 0, 4, TODAY).unwrap_err().code(),
            "invalid_input"
        );
        assert_eq!(
            contribute(&conn, g.id, MAX_AMOUNT, 4, TODAY)
                .unwrap_err()
                .code(),
            "invalid_input"
        );
        assert_eq!(
            contribute(&conn, 99, 5, 4, TODAY).unwrap_err().code(),
            "not_found"
        );
    }

    #[test]
    fn cannot_contribute_to_wallet_goal_and_unknown_wallet_is_rejected() {
        let conn = open_in_memory().unwrap();
        let acc = account(&conn, 0);
        let mut i = input("Quỹ", 100);
        i.account_id = Some(acc);
        let g = make(&conn, &i);
        assert_eq!(
            contribute(&conn, g.id, 10, 2, TODAY).unwrap_err().code(),
            "invalid_input"
        );
        let mut bad = input("X", 100);
        bad.account_id = Some(999);
        assert_eq!(
            insert(&conn, &bad, &clean(&bad).unwrap(), 1)
                .unwrap_err()
                .code(),
            "not_found"
        );
    }

    #[test]
    fn deleting_the_wallet_turns_the_goal_into_a_manual_one() {
        let conn = open_in_memory().unwrap();
        let acc = account(&conn, 0);
        let mut i = input("Quỹ", 100);
        i.account_id = Some(acc);
        let g = make(&conn, &i);
        conn.execute("DELETE FROM accounts WHERE id = ?1", params![acc])
            .unwrap();
        assert_eq!(get(&conn, g.id).unwrap().account_id, None);
    }
}
