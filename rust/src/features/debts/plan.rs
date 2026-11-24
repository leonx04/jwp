//! Trả góp: chia một khoản nợ thành nhiều kỳ theo tháng và theo dõi kỳ nào đã trả, sắp đến, quá hạn.
//! Phần tính thuần ở đầu file; phần SQL ở cuối.

use rusqlite::{Connection, OptionalExtension, params};

use super::{
    model::{DebtPlan, DebtPlanInput, DueInstallment, Installment, InstallmentState},
    repo::{get_debt, totals_of},
};
use crate::core::{
    calendar::Date,
    error::{AppError, AppResult},
    money::MAX_AMOUNT,
};

/// Số kỳ tối đa của một kế hoạch.
pub const MAX_INSTALLMENTS: u32 = 360;

fn invalid(what: &str) -> AppError {
    AppError::InvalidInput(what.to_owned())
}

/// Dựng danh sách kỳ. `total` là tổng phải trả (đã trả + còn nợ); mỗi kỳ trả `amount_each`, kỳ cuối
/// gom phần còn lại (hoặc dừng sớm nếu đã đủ). Kỳ nào đã được trả đủ theo số tiền luỹ kế thì là `Paid`.
pub fn build_rows(
    total: i64,
    repaid: i64,
    installments: u32,
    first_due: Date,
    amount_each: i64,
    today: Date,
) -> Vec<Installment> {
    let mut rows = Vec::new();
    let (mut remaining, mut cumulative) = (total.max(0), 0_i64);
    for number in 1..=installments {
        let amount = if number == installments {
            remaining
        } else {
            amount_each.min(remaining)
        };
        if amount <= 0 {
            break;
        }
        remaining -= amount;
        cumulative += amount;
        let months = i32::try_from(number - 1).unwrap_or(0);
        let due = first_due.add_months(months);
        let state = if repaid >= cumulative {
            InstallmentState::Paid
        } else if due < today {
            InstallmentState::Overdue
        } else {
            InstallmentState::Pending
        };
        rows.push(Installment {
            number,
            due_date: due.to_iso(),
            amount,
            state,
        });
    }
    rows
}

/// Tóm tắt kế hoạch từ các kỳ đã dựng.
pub fn summarize(
    debt_id: i64,
    installments: u32,
    first_due: String,
    amount_each: i64,
    rows: Vec<Installment>,
) -> DebtPlan {
    let paid_count = u32::try_from(rows.iter().filter(|r| r.state == InstallmentState::Paid).count()).unwrap_or(0);
    let overdue_count = u32::try_from(rows.iter().filter(|r| r.state == InstallmentState::Overdue).count()).unwrap_or(0);
    let next = rows.iter().find(|r| r.state != InstallmentState::Paid);
    DebtPlan {
        debt_id,
        installments,
        first_due,
        amount_each,
        paid_count,
        overdue_count,
        next_due: next.map(|r| r.due_date.clone()),
        next_amount: next.map(|r| r.amount),
        rows,
    }
}

fn check_input(input: &DebtPlanInput) -> AppResult<Date> {
    if !(1..=MAX_INSTALLMENTS).contains(&input.installments) {
        return Err(invalid("installments"));
    }
    if !(1..=MAX_AMOUNT).contains(&input.amount_each) {
        return Err(invalid("amount each"));
    }
    Date::parse_iso(&input.first_due).ok_or_else(|| invalid("first due"))
}

/// Đặt (hoặc thay) kế hoạch trả góp cho một khoản nợ còn mở.
pub fn set(conn: &Connection, input: &DebtPlanInput, now_ms: i64, today: Date) -> AppResult<DebtPlan> {
    let first_due = check_input(input)?;
    let debt = get_debt(conn, input.debt_id)?;
    if debt.closed_at.is_some() {
        return Err(invalid("debt closed"));
    }
    conn.execute(
        "INSERT INTO debt_plans (debt_id, installments, first_due, amount_each, created_at, updated_at)
         VALUES (?1, ?2, ?3, ?4, ?5, ?5)
         ON CONFLICT(debt_id) DO UPDATE SET installments = excluded.installments,
             first_due = excluded.first_due, amount_each = excluded.amount_each,
             updated_at = excluded.updated_at",
        params![input.debt_id, input.installments, first_due.to_iso(), input.amount_each, now_ms],
    )?;
    get(conn, input.debt_id, today)?.ok_or_else(|| AppError::Internal("plan missing after save".into()))
}

pub fn clear(conn: &Connection, debt_id: i64) -> AppResult<()> {
    conn.execute("DELETE FROM debt_plans WHERE debt_id = ?1", params![debt_id])?;
    Ok(())
}

struct StoredPlan {
    installments: u32,
    first_due: String,
    amount_each: i64,
}

fn load(conn: &Connection, debt_id: i64) -> AppResult<Option<StoredPlan>> {
    Ok(conn
        .query_row(
            "SELECT installments, first_due, amount_each FROM debt_plans WHERE debt_id = ?1",
            params![debt_id],
            |r| {
                Ok(StoredPlan {
                    installments: r.get(0)?,
                    first_due: r.get(1)?,
                    amount_each: r.get(2)?,
                })
            },
        )
        .optional()?)
}

/// Kế hoạch trả góp của khoản nợ (nếu có), kèm trạng thái từng kỳ tính theo số đã trả đến hôm nay.
pub fn get(conn: &Connection, debt_id: i64, today: Date) -> AppResult<Option<DebtPlan>> {
    let Some(stored) = load(conn, debt_id)? else {
        return Ok(None);
    };
    let debt = get_debt(conn, debt_id)?;
    let totals = totals_of(conn, debt_id)?;
    let total = totals.outstanding(debt.amount).saturating_add(totals.repaid);
    let first = Date::parse_iso(&stored.first_due).ok_or_else(|| AppError::Internal("bad first_due".into()))?;
    let rows = build_rows(total, totals.repaid, stored.installments, first, stored.amount_each, today);
    Ok(Some(summarize(debt_id, stored.installments, stored.first_due, stored.amount_each, rows)))
}

/// Các kỳ chưa trả có hạn không muộn hơn `until` của mọi khoản nợ còn mở, hạn sớm nhất trước.
/// Cho thẻ "cần chi đến kỳ lương" và nhắc nhở.
pub fn due_until(conn: &Connection, until: Date, today: Date) -> AppResult<Vec<DueInstallment>> {
    let mut stmt = conn.prepare(
        "SELECT p.debt_id FROM debt_plans p JOIN debts d ON d.id = p.debt_id WHERE d.closed_at IS NULL",
    )?;
    let ids = stmt.query_map([], |r| r.get::<_, i64>(0))?.collect::<Result<Vec<_>, _>>()?;
    let mut out = Vec::new();
    for id in ids {
        let Some(plan) = get(conn, id, today)? else { continue };
        let debt = get_debt(conn, id)?;
        let person: String = conn.query_row("SELECT name FROM people WHERE id = ?1", params![debt.person_id], |r| r.get(0))?;
        for row in plan.rows.iter().filter(|r| r.state != InstallmentState::Paid) {
            if Date::parse_iso(&row.due_date).is_some_and(|d| d <= until) {
                out.push(DueInstallment {
                    debt_id: id,
                    person_name: person.clone(),
                    direction: debt.direction,
                    number: row.number,
                    due_date: row.due_date.clone(),
                    amount: row.amount,
                    overdue: row.state == InstallmentState::Overdue,
                });
            }
        }
    }
    out.sort_by(|a, b| a.due_date.cmp(&b.due_date).then(a.debt_id.cmp(&b.debt_id)));
    Ok(out)
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::{
        core::db::open_in_memory,
        features::debts::{
            logic::{clean_debt, clean_record},
            model::{DebtDirection, DebtInput, DebtRecordInput, DebtRecordType},
            repo::{add_record, create},
        },
    };

    fn d(y: i32, m: u32, day: u32) -> Date {
        Date { year: y, month: m, day }
    }

    fn states(rows: &[Installment]) -> Vec<InstallmentState> {
        rows.iter().map(|r| r.state).collect()
    }

    #[test]
    fn rows_split_total_with_remainder_in_last() {
        let rows = build_rows(1_000, 0, 3, d(2026, 12, 5), 400, d(2026, 11, 21));
        let view: Vec<_> = rows.iter().map(|r| (r.number, r.due_date.as_str(), r.amount)).collect();
        assert_eq!(view, [(1, "2026-12-05", 400), (2, "2027-01-05", 400), (3, "2027-02-05", 200)]);
    }

    #[test]
    fn rows_stop_early_when_total_is_covered() {
        // 10 kỳ x 500 nhưng chỉ nợ 900 → 2 kỳ (500 + 400)
        let rows = build_rows(900, 0, 10, d(2026, 12, 1), 500, d(2026, 11, 21));
        assert_eq!(rows.iter().map(|r| r.amount).collect::<Vec<_>>(), [500, 400]);
        assert!(build_rows(0, 0, 5, d(2026, 12, 1), 500, d(2026, 11, 21)).is_empty());
    }

    #[test]
    fn last_installment_absorbs_extra_when_plan_is_too_short() {
        let rows = build_rows(1_000, 0, 2, d(2026, 12, 1), 300, d(2026, 11, 21));
        assert_eq!(rows.iter().map(|r| r.amount).collect::<Vec<_>>(), [300, 700]);
    }

    #[test]
    fn states_follow_cumulative_repayment_and_dates() {
        let today = d(2026, 12, 10);
        // đã trả 500: kỳ 1 (400) xong; kỳ 2 (đến 400 → 800) chưa đủ; hạn 5/1 chưa tới
        let rows = build_rows(1_200, 500, 3, d(2026, 12, 5), 400, today);
        assert_eq!(states(&rows), [InstallmentState::Paid, InstallmentState::Pending, InstallmentState::Pending]);
        // hôm nay 10/2: kỳ 2 (5/1) và 3 (5/2) đã quá hạn
        let rows = build_rows(1_200, 500, 3, d(2026, 12, 5), 400, d(2027, 2, 10));
        assert_eq!(states(&rows), [InstallmentState::Paid, InstallmentState::Overdue, InstallmentState::Overdue]);
    }

    #[test]
    fn month_end_due_dates_clamp_but_return_to_original_day() {
        let rows = build_rows(300, 0, 3, d(2027, 1, 31), 100, d(2027, 1, 1));
        let dues: Vec<_> = rows.iter().map(|r| r.due_date.as_str()).collect();
        assert_eq!(dues, ["2027-01-31", "2027-02-28", "2027-03-31"]);
    }

    #[test]
    fn summary_reports_next_due() {
        let rows = build_rows(900, 300, 3, d(2026, 12, 1), 300, d(2026, 12, 20));
        let plan = summarize(1, 3, "2026-12-01".into(), 300, rows);
        assert_eq!((plan.paid_count, plan.overdue_count), (1, 0));
        assert_eq!((plan.next_due.as_deref(), plan.next_amount), (Some("2027-01-01"), Some(300)));
    }

    fn debt(conn: &Connection, direction: DebtDirection, amount: i64) -> i64 {
        let input = DebtInput {
            person_name: "Phương".into(),
            direction,
            amount,
            title: String::new(),
            occurred_at: 1_700_000_000_000,
            due_date: None,
            note: None,
            account_id: None,
        };
        let clean = clean_debt(&input).unwrap();
        create(conn, &input, &clean, 1, d(2026, 11, 21)).unwrap().debt.id
    }

    fn repay(conn: &Connection, id: i64, amount: i64) {
        let input = DebtRecordInput {
            debt_id: id,
            kind: DebtRecordType::Repay,
            amount,
            occurred_at: 1_700_000_100_000,
            note: None,
            account_id: None,
        };
        add_record(conn, &input, &clean_record(&input).unwrap(), 2, d(2026, 11, 21)).unwrap();
    }

    fn plan_input(id: i64) -> DebtPlanInput {
        DebtPlanInput { debt_id: id, installments: 4, first_due: "2026-12-05".into(), amount_each: 250 }
    }

    #[test]
    fn set_get_update_and_clear() {
        let conn = open_in_memory().unwrap();
        let id = debt(&conn, DebtDirection::Borrowed, 1_000);
        assert!(get(&conn, id, d(2026, 11, 21)).unwrap().is_none());
        let plan = set(&conn, &plan_input(id), 3, d(2026, 11, 21)).unwrap();
        assert_eq!((plan.rows.len(), plan.next_amount), (4, Some(250)));
        // đổi sang 2 kỳ
        let mut changed = plan_input(id);
        changed.installments = 2;
        assert_eq!(set(&conn, &changed, 4, d(2026, 11, 21)).unwrap().rows.len(), 2);
        clear(&conn, id).unwrap();
        assert!(get(&conn, id, d(2026, 11, 21)).unwrap().is_none());
    }

    #[test]
    fn repayment_marks_installments_paid() {
        let conn = open_in_memory().unwrap();
        let id = debt(&conn, DebtDirection::Borrowed, 1_000);
        set(&conn, &plan_input(id), 3, d(2026, 11, 21)).unwrap();
        repay(&conn, id, 600); // 2 kỳ đầu (500) đã đủ, kỳ 3 chưa (750)
        let plan = get(&conn, id, d(2026, 11, 21)).unwrap().unwrap();
        assert_eq!(plan.paid_count, 2);
        assert_eq!(plan.next_due.as_deref(), Some("2027-02-05"));
    }

    #[test]
    fn validates_input_and_closed_debts() {
        let conn = open_in_memory().unwrap();
        let id = debt(&conn, DebtDirection::Lent, 1_000);
        let today = d(2026, 11, 21);
        let mut bad = plan_input(id);
        bad.installments = 0;
        assert!(set(&conn, &bad, 1, today).is_err());
        bad.installments = MAX_INSTALLMENTS + 1;
        assert!(set(&conn, &bad, 1, today).is_err());
        let mut bad = plan_input(id);
        bad.amount_each = 0;
        assert!(set(&conn, &bad, 1, today).is_err());
        let mut bad = plan_input(id);
        bad.first_due = "5/12/2026".into();
        assert!(set(&conn, &bad, 1, today).is_err());
        assert!(set(&conn, &plan_input(999), 1, today).is_err());
        repay(&conn, id, 1_000); // tất toán
        assert!(set(&conn, &plan_input(id), 1, today).is_err());
    }

    #[test]
    fn due_until_lists_unpaid_installments_of_open_debts() {
        let conn = open_in_memory().unwrap();
        let a = debt(&conn, DebtDirection::Borrowed, 1_000);
        set(&conn, &plan_input(a), 3, d(2026, 11, 21)).unwrap();
        let due = due_until(&conn, d(2027, 1, 10), d(2026, 11, 21)).unwrap();
        let dates: Vec<_> = due.iter().map(|x| x.due_date.as_str()).collect();
        assert_eq!(dates, ["2026-12-05", "2027-01-05"]);
        assert!(due.iter().all(|x| x.direction == DebtDirection::Borrowed && !x.overdue));
        // Sau khi trả đủ 2 kỳ thì chỉ còn kỳ 3 trở đi
        repay(&conn, a, 500);
        let due = due_until(&conn, d(2027, 3, 10), d(2026, 11, 21)).unwrap();
        assert_eq!(due.first().map(|x| x.number), Some(3));
    }
}
