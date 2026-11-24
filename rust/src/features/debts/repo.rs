//! Truy vấn SQL cho sổ nợ.

use rusqlite::{Connection, OptionalExtension, Row, params};

use super::{
    logic::{CleanDebt, CleanRecord, Totals, creation_flow, wallet_flow},
    model::{
        Debt, DebtDetail, DebtDirection, DebtInput, DebtRecord, DebtRecordInput, DebtRecordType,
        DebtStatusFilter, DebtSummary, DebtView, Person,
    },
};
use crate::{
    core::{
        calendar::Date,
        error::{AppError, AppResult},
        flow::Flow,
    },
    features::transactions::{
        logic as transaction_logic, model::TransactionInput, repo as transactions,
    },
};

// ---- Người ----

pub fn list_people(conn: &Connection) -> AppResult<Vec<Person>> {
    let mut stmt = conn.prepare("SELECT id, name, phone, note FROM people ORDER BY name_key")?;
    let rows = stmt.query_map([], |r| {
        Ok(Person {
            id: r.get(0)?,
            name: r.get(1)?,
            phone: r.get(2)?,
            note: r.get(3)?,
        })
    })?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

/// Tìm người theo tên (không phân biệt dấu / hoa thường), chưa có thì tạo.
pub(crate) fn find_or_create_person(conn: &Connection, clean: &CleanDebt, now_ms: i64) -> AppResult<i64> {
    let found: Option<i64> = conn
        .query_row(
            "SELECT id FROM people WHERE name_key = ?1",
            params![clean.person_key],
            |r| r.get(0),
        )
        .optional()?;
    if let Some(id) = found {
        return Ok(id);
    }
    conn.execute(
        "INSERT INTO people (name, name_key, created_at, updated_at) VALUES (?1, ?2, ?3, ?3)",
        params![clean.person_name, clean.person_key, now_ms],
    )?;
    Ok(conn.last_insert_rowid())
}

// ---- Giao dịch ví ----

/// Ví phải tồn tại và chưa lưu trữ.
fn check_account(conn: &Connection, account_id: i64) -> AppResult<()> {
    let archived: Option<bool> = conn
        .query_row(
            "SELECT archived FROM accounts WHERE id = ?1",
            params![account_id],
            |r| r.get(0),
        )
        .optional()?;
    match archived {
        None => Err(AppError::NotFound(format!("account {account_id}"))),
        Some(true) => Err(AppError::InvalidInput("account archived".into())),
        Some(false) => Ok(()),
    }
}

/// Ghi giao dịch ví cho một lần cho vay / trả nợ. Đánh dấu `is_adjustment` để không tính vào thống kê.
#[allow(clippy::too_many_arguments)] // mỗi tham số là một cột của giao dịch ví
fn wallet_tx(
    conn: &Connection,
    account_id: i64,
    flow: Flow,
    amount: i64,
    title: &str,
    note: Option<&str>,
    occurred_at: i64,
    now_ms: i64,
) -> AppResult<i64> {
    let input = TransactionInput {
        account_id,
        category_id: None,
        kind: flow,
        amount,
        title: title.to_owned(),
        note: note.map(str::to_owned),
        occurred_at,
    };
    let clean = transaction_logic::clean(&input)?;
    let created = transactions::insert(conn, &input, &clean, now_ms)?;
    conn.execute(
        "UPDATE transactions SET is_adjustment = 1 WHERE id = ?1",
        params![created.id],
    )?;
    Ok(created.id)
}

fn delete_tx_quietly(conn: &Connection, id: i64) {
    // Giao dịch có thể đã bị người dùng xoá trước đó
    let _ = transactions::delete(conn, id);
}

// ---- Khoản nợ ----

const SELECT: &str = "
    SELECT d.id, d.person_id, p.name, d.direction, d.amount, d.title, d.occurred_at,
           d.due_date, d.note, d.account_id, d.closed_at
    FROM debts d JOIN people p ON p.id = d.person_id";

fn map_debt(row: &Row<'_>) -> rusqlite::Result<Debt> {
    Ok(Debt {
        id: row.get(0)?,
        person_id: row.get(1)?,
        person_name: row.get(2)?,
        direction: row.get(3)?,
        amount: row.get(4)?,
        title: row.get(5)?,
        occurred_at: row.get(6)?,
        due_date: row.get(7)?,
        note: row.get(8)?,
        account_id: row.get(9)?,
        closed_at: row.get(10)?,
    })
}

pub(crate) fn get_debt(conn: &Connection, id: i64) -> AppResult<Debt> {
    let sql = format!("{SELECT} WHERE d.id = ?1");
    conn.query_row(&sql, params![id], map_debt)
        .optional()?
        .ok_or_else(|| AppError::NotFound(format!("debt {id}")))
}

pub(crate) fn totals_of(conn: &Connection, debt_id: i64) -> AppResult<Totals> {
    let mut stmt = conn.prepare(
        "SELECT type, COALESCE(SUM(amount), 0) FROM debt_records WHERE debt_id = ?1 GROUP BY type",
    )?;
    let rows = stmt.query_map(params![debt_id], |r| {
        Ok((r.get::<_, DebtRecordType>(0)?, r.get::<_, i64>(1)?))
    })?;
    let mut totals = Totals::default();
    for row in rows {
        let (kind, sum) = row?;
        totals.add(kind, sum);
    }
    Ok(totals)
}

fn to_view(debt: Debt, totals: Totals, today: Date) -> DebtView {
    let outstanding = totals.outstanding(debt.amount);
    let overdue = debt.closed_at.is_none()
        && outstanding > 0
        && debt
            .due_date
            .as_deref()
            .and_then(Date::parse_iso)
            .is_some_and(|due| due < today);
    DebtView {
        debt,
        repaid: totals.repaid,
        increased: totals.increased,
        interest: totals.interest,
        outstanding,
        overdue,
    }
}

pub fn view(conn: &Connection, id: i64, today: Date) -> AppResult<DebtView> {
    let debt = get_debt(conn, id)?;
    let totals = totals_of(conn, id)?;
    Ok(to_view(debt, totals, today))
}

pub fn detail(conn: &Connection, id: i64, today: Date) -> AppResult<DebtDetail> {
    let mut stmt = conn.prepare(
        "SELECT id, debt_id, type, amount, occurred_at, note, account_id
         FROM debt_records WHERE debt_id = ?1 ORDER BY occurred_at, id",
    )?;
    let records = stmt
        .query_map(params![id], |r| {
            Ok(DebtRecord {
                id: r.get(0)?,
                debt_id: r.get(1)?,
                kind: r.get(2)?,
                amount: r.get(3)?,
                occurred_at: r.get(4)?,
                note: r.get(5)?,
                account_id: r.get(6)?,
            })
        })?
        .collect::<Result<Vec<_>, _>>()?;
    Ok(DebtDetail {
        view: view(conn, id, today)?,
        records,
    })
}

/// Danh sách khoản nợ: còn nợ trước (quá hạn lên đầu, rồi theo hạn trả), đã tất toán sau.
pub fn list(conn: &Connection, filter: DebtStatusFilter, today: Date) -> AppResult<Vec<DebtView>> {
    let sql = format!(
        "{SELECT} ORDER BY d.closed_at IS NOT NULL, d.due_date IS NULL, d.due_date, d.occurred_at DESC, d.id DESC"
    );
    let mut stmt = conn.prepare(&sql)?;
    let debts = stmt
        .query_map([], map_debt)?
        .collect::<Result<Vec<_>, _>>()?;
    let mut out = Vec::new();
    for debt in debts {
        let closed = debt.closed_at.is_some();
        let keep = match filter {
            DebtStatusFilter::Open => !closed,
            DebtStatusFilter::Closed => closed,
            DebtStatusFilter::All => true,
        };
        if !keep {
            continue;
        }
        let totals = totals_of(conn, debt.id)?;
        out.push(to_view(debt, totals, today));
    }
    // Quá hạn lên đầu trong nhóm còn nợ (sắp xếp ổn định giữ thứ tự theo hạn)
    out.sort_by_key(|v| (v.debt.closed_at.is_some(), !v.overdue));
    Ok(out)
}

/// Ghi khoản nợ mới (và giao dịch ví nếu có chọn ví).
pub fn create(
    conn: &Connection,
    input: &DebtInput,
    clean: &CleanDebt,
    now_ms: i64,
    today: Date,
) -> AppResult<DebtView> {
    if let Some(account_id) = input.account_id {
        check_account(conn, account_id)?;
    }
    let tx = conn.unchecked_transaction()?;
    let person_id = find_or_create_person(&tx, clean, now_ms)?;
    let transaction_id = match input.account_id {
        Some(account_id) => Some(wallet_tx(
            &tx,
            account_id,
            creation_flow(input.direction),
            input.amount,
            &clean.person_name,
            Some(&clean.title)
                .filter(|t| !t.is_empty())
                .map(String::as_str),
            input.occurred_at,
            now_ms,
        )?),
        None => None,
    };
    tx.execute(
        "INSERT INTO debts
            (person_id, direction, amount, title, occurred_at, due_date, note, account_id,
             transaction_id, created_at, updated_at)
         VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?10)",
        params![
            person_id,
            input.direction,
            input.amount,
            clean.title,
            input.occurred_at,
            clean.due_date.map(Date::to_iso),
            clean.note,
            input.account_id,
            transaction_id,
            now_ms
        ],
    )?;
    let id = tx.last_insert_rowid();
    tx.commit()?;
    view(conn, id, today)
}

/// Cập nhật thời điểm tất toán theo số còn nợ.
pub(crate) fn refresh_closed(conn: &Connection, debt_id: i64, at: i64, now_ms: i64) -> AppResult<()> {
    let debt = get_debt(conn, debt_id)?;
    let outstanding = totals_of(conn, debt_id)?.outstanding(debt.amount);
    let closed = (outstanding <= 0).then_some(at);
    conn.execute(
        "UPDATE debts SET closed_at = ?2, updated_at = ?3 WHERE id = ?1",
        params![debt_id, closed, now_ms],
    )?;
    Ok(())
}

/// Ghi một lần trả bớt / vay thêm / tiền lãi.
pub fn add_record(
    conn: &Connection,
    input: &DebtRecordInput,
    clean: &CleanRecord,
    now_ms: i64,
    today: Date,
) -> AppResult<DebtView> {
    let debt = get_debt(conn, input.debt_id)?;
    let totals = totals_of(conn, debt.id)?;
    if input.kind == DebtRecordType::Repay && input.amount > totals.outstanding(debt.amount) {
        return Err(AppError::InvalidInput("repay exceeds outstanding".into()));
    }
    let flow = wallet_flow(debt.direction, input.kind);
    // Lãi không động vào ví nên bỏ qua ví được chọn
    let account_id = if flow.is_some() {
        input.account_id
    } else {
        None
    };
    if let Some(account_id) = account_id {
        check_account(conn, account_id)?;
    }
    let tx = conn.unchecked_transaction()?;
    let transaction_id = match (account_id, flow) {
        (Some(account_id), Some(flow)) => Some(wallet_tx(
            &tx,
            account_id,
            flow,
            input.amount,
            &debt.person_name,
            clean.note.as_deref(),
            input.occurred_at,
            now_ms,
        )?),
        _ => None,
    };
    tx.execute(
        "INSERT INTO debt_records
            (debt_id, type, amount, occurred_at, note, account_id, transaction_id, created_at, updated_at)
         VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?8)",
        params![
            debt.id,
            input.kind,
            input.amount,
            input.occurred_at,
            clean.note,
            account_id,
            transaction_id,
            now_ms
        ],
    )?;
    refresh_closed(&tx, debt.id, input.occurred_at, now_ms)?;
    tx.commit()?;
    view(conn, debt.id, today)
}

/// Xoá một lần ghi (và giao dịch ví của nó), tính lại trạng thái tất toán.
pub fn delete_record(
    conn: &Connection,
    record_id: i64,
    now_ms: i64,
    today: Date,
) -> AppResult<DebtView> {
    let (debt_id, transaction_id): (i64, Option<i64>) = conn
        .query_row(
            "SELECT debt_id, transaction_id FROM debt_records WHERE id = ?1",
            params![record_id],
            |r| Ok((r.get(0)?, r.get(1)?)),
        )
        .optional()?
        .ok_or_else(|| AppError::NotFound(format!("debt record {record_id}")))?;
    let tx = conn.unchecked_transaction()?;
    if let Some(id) = transaction_id {
        delete_tx_quietly(&tx, id);
    }
    tx.execute("DELETE FROM debt_records WHERE id = ?1", params![record_id])?;
    refresh_closed(&tx, debt_id, now_ms, now_ms)?;
    tx.commit()?;
    view(conn, debt_id, today)
}

/// Xoá khoản nợ cùng mọi lần ghi và giao dịch ví liên quan.
pub fn delete_debt(conn: &Connection, id: i64) -> AppResult<()> {
    get_debt(conn, id)?;
    let tx = conn.unchecked_transaction()?;
    let mut ids: Vec<i64> = {
        let mut stmt = tx.prepare(
            "SELECT transaction_id FROM debt_records WHERE debt_id = ?1 AND transaction_id IS NOT NULL",
        )?;
        let rows = stmt.query_map(params![id], |r| r.get(0))?;
        rows.collect::<Result<Vec<_>, _>>()?
    };
    if let Some(main) = tx.query_row(
        "SELECT transaction_id FROM debts WHERE id = ?1",
        params![id],
        |r| r.get::<_, Option<i64>>(0),
    )? {
        ids.push(main);
    }
    for tx_id in ids {
        delete_tx_quietly(&tx, tx_id);
    }
    tx.execute("DELETE FROM debts WHERE id = ?1", params![id])?;
    tx.commit()?;
    Ok(())
}

/// Tổng hợp các khoản còn nợ.
pub fn summary(conn: &Connection, today: Date) -> AppResult<DebtSummary> {
    let mut s = DebtSummary {
        lent_outstanding: 0,
        borrowed_outstanding: 0,
        open_count: 0,
        overdue_count: 0,
    };
    for v in list(conn, DebtStatusFilter::Open, today)? {
        match v.debt.direction {
            DebtDirection::Lent => {
                s.lent_outstanding = s.lent_outstanding.saturating_add(v.outstanding)
            }
            DebtDirection::Borrowed => {
                s.borrowed_outstanding = s.borrowed_outstanding.saturating_add(v.outstanding)
            }
        }
        s.open_count += 1;
        if v.overdue {
            s.overdue_count += 1;
        }
    }
    Ok(s)
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::{
        core::{calendar::local_start_ms, db::open_in_memory},
        features::debts::logic::{clean_debt, clean_record},
    };

    const TODAY: Date = Date {
        year: 2026,
        month: 11,
        day: 21,
    };
    const T: i64 = 1_700_000_000_000;

    fn setup() -> Connection {
        let conn = open_in_memory().unwrap();
        conn.execute(
            "INSERT INTO accounts (name, kind, initial_balance, created_at, updated_at) VALUES ('A', 'cash', 1000000, 1, 1)",
            [],
        )
        .unwrap();
        conn
    }

    fn input(
        person: &str,
        direction: DebtDirection,
        amount: i64,
        account: Option<i64>,
    ) -> DebtInput {
        DebtInput {
            person_name: person.into(),
            direction,
            amount,
            title: "".into(),
            occurred_at: T,
            due_date: None,
            note: None,
            account_id: account,
        }
    }

    fn make(conn: &Connection, i: &DebtInput) -> DebtView {
        create(conn, i, &clean_debt(i).unwrap(), 1, TODAY).unwrap()
    }

    fn record(
        conn: &Connection,
        debt: i64,
        kind: DebtRecordType,
        amount: i64,
        account: Option<i64>,
    ) -> AppResult<DebtView> {
        let i = DebtRecordInput {
            debt_id: debt,
            kind,
            amount,
            occurred_at: T + 1,
            note: None,
            account_id: account,
        };
        add_record(conn, &i, &clean_record(&i).unwrap(), 2, TODAY)
    }

    fn balance(conn: &Connection) -> i64 {
        accounts_balance(conn)
    }

    fn accounts_balance(conn: &Connection) -> i64 {
        crate::features::accounts::repo::get(conn, 1)
            .unwrap()
            .balance
    }

    #[test]
    fn same_person_is_reused_ignoring_accents_and_case() {
        let conn = setup();
        make(
            &conn,
            &input("Nguyễn Văn A", DebtDirection::Lent, 100, None),
        );
        make(
            &conn,
            &input("nguyen van a", DebtDirection::Borrowed, 50, None),
        );
        assert_eq!(list_people(&conn).unwrap().len(), 1);
    }

    #[test]
    fn lending_with_wallet_reduces_balance_and_is_excluded_from_stats() {
        let conn = setup();
        let v = make(&conn, &input("An", DebtDirection::Lent, 300_000, Some(1)));
        assert_eq!(balance(&conn), 700_000);
        assert_eq!(v.outstanding, 300_000);
        // không tính vào thống kê chi
        let spent: i64 = conn
            .query_row(
                "SELECT COALESCE(SUM(amount),0) FROM transactions WHERE is_adjustment = 0",
                [],
                |r| r.get(0),
            )
            .unwrap();
        assert_eq!(spent, 0);
    }

    #[test]
    fn borrowing_with_wallet_increases_balance() {
        let conn = setup();
        make(
            &conn,
            &input("Bình", DebtDirection::Borrowed, 200_000, Some(1)),
        );
        assert_eq!(balance(&conn), 1_200_000);
    }

    #[test]
    fn debt_without_wallet_does_not_touch_balances() {
        let conn = setup();
        make(&conn, &input("An", DebtDirection::Lent, 300_000, None));
        assert_eq!(balance(&conn), 1_000_000);
    }

    #[test]
    fn repaying_reduces_outstanding_and_closes_at_zero() {
        let conn = setup();
        let v = make(&conn, &input("An", DebtDirection::Lent, 300_000, Some(1)));
        let id = v.debt.id;
        let v = record(&conn, id, DebtRecordType::Repay, 100_000, Some(1)).unwrap();
        assert_eq!(
            (v.outstanding, v.repaid, v.debt.closed_at),
            (200_000, 100_000, None)
        );
        assert_eq!(balance(&conn), 800_000); // thu về 100k
        let v = record(&conn, id, DebtRecordType::Repay, 200_000, Some(1)).unwrap();
        assert_eq!(v.outstanding, 0);
        assert!(v.debt.closed_at.is_some());
        assert_eq!(balance(&conn), 1_000_000);
    }

    #[test]
    fn cannot_repay_more_than_outstanding() {
        let conn = setup();
        let v = make(&conn, &input("An", DebtDirection::Lent, 100, None));
        assert_eq!(
            record(&conn, v.debt.id, DebtRecordType::Repay, 101, None)
                .unwrap_err()
                .code(),
            "invalid_input"
        );
    }

    #[test]
    fn increase_and_interest_raise_outstanding_and_reopen_closed_debt() {
        let conn = setup();
        let v = make(&conn, &input("An", DebtDirection::Lent, 100, None));
        let id = v.debt.id;
        record(&conn, id, DebtRecordType::Repay, 100, None).unwrap();
        assert!(view(&conn, id, TODAY).unwrap().debt.closed_at.is_some());
        let v = record(&conn, id, DebtRecordType::Interest, 10, Some(1)).unwrap();
        assert_eq!(v.outstanding, 10);
        assert!(v.debt.closed_at.is_none()); // mở lại
        assert_eq!(balance(&conn), 1_000_000); // lãi không động vào ví
        let v = record(&conn, id, DebtRecordType::Increase, 40, None).unwrap();
        assert_eq!((v.outstanding, v.increased, v.interest), (50, 40, 10));
    }

    #[test]
    fn deleting_a_record_restores_state_and_wallet() {
        let conn = setup();
        let v = make(&conn, &input("An", DebtDirection::Lent, 300_000, Some(1)));
        let id = v.debt.id;
        record(&conn, id, DebtRecordType::Repay, 300_000, Some(1)).unwrap();
        assert!(view(&conn, id, TODAY).unwrap().debt.closed_at.is_some());
        let rec_id = detail(&conn, id, TODAY).unwrap().records[0].id;
        let v = delete_record(&conn, rec_id, 9, TODAY).unwrap();
        assert_eq!(v.outstanding, 300_000);
        assert!(v.debt.closed_at.is_none());
        assert_eq!(balance(&conn), 700_000);
        assert_eq!(
            delete_record(&conn, rec_id, 9, TODAY).unwrap_err().code(),
            "not_found"
        );
    }

    #[test]
    fn deleting_a_debt_removes_its_wallet_transactions() {
        let conn = setup();
        let v = make(&conn, &input("An", DebtDirection::Lent, 300_000, Some(1)));
        record(&conn, v.debt.id, DebtRecordType::Repay, 100_000, Some(1)).unwrap();
        delete_debt(&conn, v.debt.id).unwrap();
        assert_eq!(balance(&conn), 1_000_000);
        let left: i64 = conn
            .query_row("SELECT COUNT(*) FROM transactions", [], |r| r.get(0))
            .unwrap();
        assert_eq!(left, 0);
        assert_eq!(
            delete_debt(&conn, v.debt.id).unwrap_err().code(),
            "not_found"
        );
    }

    #[test]
    fn overdue_is_computed_from_due_date_and_open_state() {
        let conn = setup();
        let mut i = input("An", DebtDirection::Lent, 100, None);
        i.due_date = Some("2026-11-20".into());
        let v = make(&conn, &i);
        assert!(v.overdue);
        let mut ok = input("Bình", DebtDirection::Lent, 100, None);
        ok.due_date = Some("2026-11-21".into()); // đúng hôm nay: chưa quá hạn
        assert!(!make(&conn, &ok).overdue);
        // trả hết thì hết quá hạn
        let v = record(&conn, v.debt.id, DebtRecordType::Repay, 100, None).unwrap();
        assert!(!v.overdue);
    }

    #[test]
    fn list_orders_overdue_first_and_filters_by_status() {
        let conn = setup();
        let mut late = input("Trễ", DebtDirection::Lent, 100, None);
        late.due_date = Some("2026-11-01".into());
        let late = make(&conn, &late);
        let mut soon = input("Sắp", DebtDirection::Lent, 100, None);
        soon.due_date = Some("2026-12-01".into());
        make(&conn, &soon);
        let done = make(&conn, &input("Xong", DebtDirection::Borrowed, 50, None));
        record(&conn, done.debt.id, DebtRecordType::Repay, 50, None).unwrap();

        let open = list(&conn, DebtStatusFilter::Open, TODAY).unwrap();
        assert_eq!(
            open.iter()
                .map(|v| v.debt.person_name.as_str())
                .collect::<Vec<_>>(),
            ["Trễ", "Sắp"]
        );
        assert_eq!(open[0].debt.id, late.debt.id);
        assert_eq!(
            list(&conn, DebtStatusFilter::Closed, TODAY).unwrap().len(),
            1
        );
        assert_eq!(list(&conn, DebtStatusFilter::All, TODAY).unwrap().len(), 3);
    }

    #[test]
    fn summary_totals_open_debts_by_direction() {
        let conn = setup();
        let a = make(&conn, &input("An", DebtDirection::Lent, 500, None));
        make(&conn, &input("Bình", DebtDirection::Borrowed, 200, None));
        record(&conn, a.debt.id, DebtRecordType::Repay, 100, None).unwrap();
        let s = summary(&conn, TODAY).unwrap();
        assert_eq!(
            (s.lent_outstanding, s.borrowed_outstanding, s.open_count),
            (400, 200, 2)
        );
    }

    #[test]
    fn rejects_unknown_or_archived_wallet_and_leaves_no_partial_data() {
        let conn = setup();
        let i = input("An", DebtDirection::Lent, 100, Some(99));
        assert_eq!(
            create(&conn, &i, &clean_debt(&i).unwrap(), 1, TODAY)
                .unwrap_err()
                .code(),
            "not_found"
        );
        assert!(list_people(&conn).unwrap().is_empty());
        conn.execute("UPDATE accounts SET archived = 1", [])
            .unwrap();
        let i = input("An", DebtDirection::Lent, 100, Some(1));
        assert_eq!(
            create(&conn, &i, &clean_debt(&i).unwrap(), 1, TODAY)
                .unwrap_err()
                .code(),
            "invalid_input"
        );
        let _ = local_start_ms(TODAY);
    }
}
