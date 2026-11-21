//! Tìm các giao dịch lặp hằng tháng.

use std::collections::{BTreeMap, HashSet};

use rusqlite::{Connection, params};

use super::model::RecurringSuggestion;
use crate::core::{
    calendar::{Date, local_date, local_start_ms},
    error::AppResult,
    flow::Flow,
};

/// Chỉ xét lịch sử gần đây.
const LOOKBACK_DAYS: i64 = 400;

/// Cần ít nhất ngần này lần để coi là lặp.
const MIN_OCCURRENCES: usize = 3;

/// Khoảng cách giữa hai lần liên tiếp phải gần một tháng.
const MIN_GAP_DAYS: i64 = 25;
const MAX_GAP_DAYS: i64 = 36;

/// Số tiền các lần được lệch tối đa so với số trung vị (phần trăm).
const AMOUNT_TOLERANCE_PERCENT: i64 = 15;

/// Số gợi ý tối đa.
pub const MAX_SUGGESTIONS: usize = 10;

struct Row {
    title: String,
    title_key: String,
    flow: Flow,
    account_id: i64,
    category_id: Option<i64>,
    amount: i64,
    date: Date,
}

fn load(conn: &Connection, since_ms: i64) -> AppResult<Vec<Row>> {
    let mut stmt = conn.prepare(
        "SELECT title, title_key, kind, account_id, category_id, amount, occurred_at
         FROM transactions
         WHERE title <> '' AND is_adjustment = 0 AND occurred_at >= ?1
         ORDER BY occurred_at",
    )?;
    let rows = stmt.query_map(params![since_ms], |r| {
        Ok(Row {
            title: r.get(0)?,
            title_key: r.get(1)?,
            flow: r.get(2)?,
            account_id: r.get(3)?,
            category_id: r.get(4)?,
            amount: r.get(5)?,
            date: local_date(r.get(6)?),
        })
    })?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

/// Khoá tiêu đề của các lịch đã có, để không gợi ý lại.
fn scheduled_title_keys(conn: &Connection) -> AppResult<HashSet<String>> {
    let mut stmt = conn.prepare("SELECT title_key FROM schedules WHERE title_key <> ''")?;
    let keys = stmt
        .query_map([], |r| r.get::<_, String>(0))?
        .collect::<Result<HashSet<_>, _>>()?;
    Ok(keys)
}

fn median(values: &mut [i64]) -> i64 {
    values.sort_unstable();
    values[values.len() / 2]
}

/// Gợi ý các khoản lặp hằng tháng: cùng tiêu đề, loại, ví; ≥ 3 lần cách nhau gần một tháng;
/// số tiền xấp xỉ nhau. Lần nhiều nhất và gần nhất xếp trước.
pub fn detect(conn: &Connection, today: Date) -> AppResult<Vec<RecurringSuggestion>> {
    let since = local_start_ms(today.add_days(-LOOKBACK_DAYS));
    let existing = scheduled_title_keys(conn)?;

    let mut groups: BTreeMap<(String, &'static str, i64), Vec<Row>> = BTreeMap::new();
    for row in load(conn, since)? {
        if existing.contains(&row.title_key) {
            continue;
        }
        groups
            .entry((row.title_key.clone(), row.flow.as_str(), row.account_id))
            .or_default()
            .push(row);
    }

    let mut out = Vec::new();
    for rows in groups.values() {
        if rows.len() < MIN_OCCURRENCES {
            continue;
        }
        let gaps_ok = rows.windows(2).all(|w| {
            let gap = w[1].date.to_epoch_days() - w[0].date.to_epoch_days();
            (MIN_GAP_DAYS..=MAX_GAP_DAYS).contains(&gap)
        });
        if !gaps_ok {
            continue;
        }
        let mut amounts: Vec<i64> = rows.iter().map(|r| r.amount).collect();
        let mid = median(&mut amounts);
        let tolerance = mid * AMOUNT_TOLERANCE_PERCENT / 100;
        if rows.iter().any(|r| (r.amount - mid).abs() > tolerance) {
            continue;
        }
        let Some(last) = rows.last() else { continue };
        out.push(RecurringSuggestion {
            title: last.title.clone(),
            flow: last.flow,
            amount: last.amount,
            account_id: last.account_id,
            category_id: last.category_id,
            day_of_month: last.date.day,
            occurrences: u32::try_from(rows.len()).unwrap_or(u32::MAX),
            last_date: last.date.to_iso(),
        });
    }
    out.sort_by(|a, b| (b.occurrences, &b.last_date).cmp(&(a.occurrences, &a.last_date)));
    out.truncate(MAX_SUGGESTIONS);
    Ok(out)
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::{
        core::{db::open_in_memory, weekend::WeekendRule},
        features::{
            recurrence::model::{EndType, Frequency},
            schedules::{logic::clean, model::ScheduleInput, repo as schedules},
            transactions::{logic as tx_logic, model::TransactionInput, repo as transactions},
        },
    };

    fn d(y: i32, m: u32, day: u32) -> Date {
        Date {
            year: y,
            month: m,
            day,
        }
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

    fn add(conn: &Connection, title: &str, flow: Flow, amount: i64, account: i64, date: Date) {
        let input = TransactionInput {
            account_id: account,
            category_id: None,
            kind: flow,
            amount,
            title: title.into(),
            note: None,
            occurred_at: local_start_ms(date) + 3_600_000 * 9,
        };
        let clean = tx_logic::clean(&input).unwrap();
        transactions::insert(conn, &input, &clean, 1).unwrap();
    }

    fn monthly(
        conn: &Connection,
        title: &str,
        flow: Flow,
        amounts: &[i64],
        day: u32,
        account: i64,
    ) {
        for (i, amount) in amounts.iter().enumerate() {
            let month = 6 + u32::try_from(i).unwrap();
            add(conn, title, flow, *amount, account, d(2026, month, day));
        }
    }

    const TODAY: Date = Date {
        year: 2026,
        month: 11,
        day: 20,
    };

    #[test]
    fn detects_monthly_pattern_with_similar_amounts() {
        let conn = setup();
        monthly(
            &conn,
            "Netflix",
            Flow::Expense,
            &[260_000, 260_000, 265_000, 260_000],
            7,
            1,
        );
        let got = detect(&conn, TODAY).unwrap();
        assert_eq!(got.len(), 1);
        assert_eq!(
            (
                got[0].title.as_str(),
                got[0].occurrences,
                got[0].day_of_month
            ),
            ("Netflix", 4, 7)
        );
        assert_eq!(got[0].amount, 260_000);
        assert_eq!(got[0].last_date, "2026-09-07");
    }

    #[test]
    fn needs_three_occurrences_regular_gaps_and_stable_amounts() {
        let conn = setup();
        monthly(&conn, "Hai lần", Flow::Expense, &[100, 100], 5, 1);
        // cách nhau ~2 tuần
        add(&conn, "Nửa tháng", Flow::Expense, 100, 1, d(2026, 8, 1));
        add(&conn, "Nửa tháng", Flow::Expense, 100, 1, d(2026, 8, 15));
        add(&conn, "Nửa tháng", Flow::Expense, 100, 1, d(2026, 9, 1));
        // số tiền khác xa nhau
        monthly(
            &conn,
            "Điện",
            Flow::Expense,
            &[200_000, 900_000, 250_000],
            10,
            1,
        );
        assert!(detect(&conn, TODAY).unwrap().is_empty());
    }

    #[test]
    fn separates_by_wallet_kind_and_ignores_untitled_and_adjustments() {
        let conn = setup();
        monthly(
            &conn,
            "Lương",
            Flow::Income,
            &[15_000_000, 15_000_000, 15_000_000],
            25,
            1,
        );
        monthly(&conn, "Lương", Flow::Expense, &[1, 1], 25, 1); // ít lần, khác chiều
        monthly(&conn, "Tập gym", Flow::Expense, &[500_000, 500_000], 3, 1);
        monthly(&conn, "Tập gym", Flow::Expense, &[500_000], 3, 2); // ví khác: không gộp
        let got = detect(&conn, TODAY).unwrap();
        assert_eq!(got.len(), 1);
        assert_eq!(got[0].flow, Flow::Income);
    }

    #[test]
    fn skips_titles_that_already_have_a_schedule() {
        let conn = setup();
        monthly(
            &conn,
            "Tiền nhà",
            Flow::Expense,
            &[5_000_000, 5_000_000, 5_000_000],
            5,
            1,
        );
        assert_eq!(detect(&conn, TODAY).unwrap().len(), 1);
        let input = ScheduleInput {
            flow: Flow::Expense,
            amount: 5_000_000,
            is_estimate: false,
            account_id: 1,
            category_id: None,
            title: "TIEN NHA".into(), // khác dấu / hoa thường vẫn coi là cùng
            note: None,
            start_date: "2026-12-05".into(),
            frequency: Frequency::Monthly,
            interval: 1,
            weekdays: vec![],
            month_day: None,
            weekend_rule: WeekendRule::None,
            end_type: EndType::Never,
            end_date: None,
            end_count: None,
            auto_post: false,
            remind_days_before: 1,
            remind_time: "09:00".into(),
            active: true,
        };
        let (c, time) = clean(&input).unwrap();
        schedules::insert(&conn, &input, &c, &time, 1).unwrap();
        assert!(detect(&conn, TODAY).unwrap().is_empty());
    }

    #[test]
    fn ignores_history_older_than_lookback() {
        let conn = setup();
        for (i, month) in [1u32, 2, 3].iter().enumerate() {
            add(
                &conn,
                "Cũ",
                Flow::Expense,
                100,
                1,
                d(2025, *month, 5 + u32::try_from(i).unwrap()),
            );
        }
        assert!(detect(&conn, TODAY).unwrap().is_empty());
    }
}
