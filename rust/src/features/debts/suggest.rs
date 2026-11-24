//! Gợi ý khoản nợ từ lịch sử: các giao dịch có tiêu đề kiểu "cho Hùng mượn", "vay mẹ" mà chưa gắn
//! vào sổ nợ. Chấp nhận thì giao dịch đó trở thành khoản đầu của một khoản nợ (và không tính vào thống kê
//! thu chi nữa), số dư ví giữ nguyên.

use rusqlite::{Connection, OptionalExtension, params};

use super::{
    logic::{CleanDebt, clean_debt},
    model::{DebtDirection, DebtInput, DebtSuggestion, DebtView},
    repo::{find_or_create_person, view},
};
use crate::core::{
    calendar::Date,
    error::{AppError, AppResult},
    text::normalize_for_search,
};

/// Chỉ xét giao dịch trong khoảng này (mili-giây): khoảng 13 tháng.
const LOOKBACK_MS: i64 = 400 * 86_400_000;

/// Số gợi ý tối đa.
pub const MAX_SUGGESTIONS: usize = 10;

/// Số từ tối đa của tên người.
const MAX_PERSON_WORDS: usize = 4;

/// Khoá lưu danh sách giao dịch đã từ chối gợi ý.
const DISMISSED_KEY: &str = "debt_suggest_dismissed";

/// Giữ tối đa ngần này mã giao dịch đã từ chối (khoá cài đặt có giới hạn độ dài).
const MAX_DISMISSED: usize = 300;

/// Từ báo "đi vay" / "cho vay" (đã bỏ dấu). Cặp đầu là chiều, các từ khoá còn lại kèm sau.
const LEND_VERBS: [&str; 2] = ["vay", "muon"];
const FILLER: [&str; 4] = ["tien", "cua", "tu", "di"];

/// Đoán một tiêu đề có phải là cho vay / đi vay không, và tên người. `None` nếu không giống.
///
/// - Cho vay (tiền đi ra): "cho vay X", "cho mượn X", "cho X vay", "cho X mượn".
/// - Đi vay (tiền vào): "vay X", "mượn X", "đi vay X", "vay của X", "mượn từ X".
pub fn classify(title: &str) -> Option<(DebtDirection, String)> {
    let original: Vec<&str> = title.split_whitespace().collect();
    let norm: Vec<String> = original.iter().map(|t| normalize_for_search(t)).collect();
    let first = norm.first()?.as_str();

    let (direction, person): (DebtDirection, Vec<&str>) = if first == "cho" {
        let rest = &norm[1..];
        if rest.first().is_some_and(|w| LEND_VERBS.contains(&w.as_str())) {
            (DebtDirection::Lent, original[2..].to_vec())
        } else {
            // "cho Hùng mượn": tên nằm giữa "cho" và động từ; sau động từ không còn gì
            let pos = rest.iter().position(|w| LEND_VERBS.contains(&w.as_str()))?;
            if pos + 1 != rest.len() {
                return None;
            }
            (DebtDirection::Lent, original[1..=pos].to_vec())
        }
    } else if first == "di" && norm.get(1).is_some_and(|w| w == "vay") {
        (DebtDirection::Borrowed, original[2..].to_vec())
    } else if LEND_VERBS.contains(&first) {
        (DebtDirection::Borrowed, original[1..].to_vec())
    } else {
        return None;
    };

    // Bỏ các từ đệm đứng đầu ("tiền", "của", "từ")
    let skip = person
        .iter()
        .take_while(|w| FILLER.contains(&normalize_for_search(w).as_str()))
        .count();
    let person = &person[skip..];
    let valid = !person.is_empty()
        && person.len() <= MAX_PERSON_WORDS
        && person.iter().all(|w| w.chars().all(char::is_alphabetic));
    valid.then(|| (direction, person.join(" ")))
}

fn dismissed_ids(conn: &Connection) -> AppResult<Vec<i64>> {
    let raw: Option<String> = conn
        .query_row("SELECT value FROM app_settings WHERE key = ?1", params![DISMISSED_KEY], |r| r.get(0))
        .optional()?;
    Ok(raw
        .unwrap_or_default()
        .split(',')
        .filter_map(|s| s.trim().parse().ok())
        .collect())
}

/// Các gợi ý khoản nợ, mới nhất trước. Giao dịch đã gắn vào sổ nợ, đã từ chối hoặc là khoản điều chỉnh thì bỏ qua.
pub fn suggestions(conn: &Connection, now_ms: i64) -> AppResult<Vec<DebtSuggestion>> {
    let dismissed = dismissed_ids(conn)?;
    let mut stmt = conn.prepare(
        "SELECT t.id, t.kind, t.amount, t.title, t.occurred_at, t.account_id
         FROM transactions t
         WHERE t.is_adjustment = 0 AND t.title <> '' AND t.occurred_at >= ?1
           AND t.id NOT IN (SELECT transaction_id FROM debts WHERE transaction_id IS NOT NULL)
           AND t.id NOT IN (SELECT transaction_id FROM debt_records WHERE transaction_id IS NOT NULL)
         ORDER BY t.occurred_at DESC, t.id DESC",
    )?;
    let rows = stmt.query_map(params![now_ms - LOOKBACK_MS], |r| {
        Ok((
            r.get::<_, i64>(0)?,
            r.get::<_, String>(1)?,
            r.get::<_, i64>(2)?,
            r.get::<_, String>(3)?,
            r.get::<_, i64>(4)?,
            r.get::<_, i64>(5)?,
        ))
    })?;
    let mut out = Vec::new();
    for row in rows {
        let (id, kind, amount, title, occurred_at, account_id) = row?;
        if dismissed.contains(&id) {
            continue;
        }
        let Some((direction, person_name)) = classify(&title) else {
            continue;
        };
        // Chiều tiền phải khớp: cho vay là chi ra, đi vay là thu vào
        let matches_flow = matches!((direction, kind.as_str()), (DebtDirection::Lent, "expense") | (DebtDirection::Borrowed, "income"));
        if !matches_flow {
            continue;
        }
        out.push(DebtSuggestion {
            transaction_id: id,
            person_name,
            direction,
            amount,
            title,
            occurred_at,
            account_id,
        });
        if out.len() >= MAX_SUGGESTIONS {
            break;
        }
    }
    Ok(out)
}

/// Từ chối gợi ý: không đề xuất lại giao dịch này.
pub fn dismiss(conn: &Connection, transaction_id: i64, now_ms: i64) -> AppResult<()> {
    let mut ids = dismissed_ids(conn)?;
    if !ids.contains(&transaction_id) {
        ids.push(transaction_id);
    }
    if ids.len() > MAX_DISMISSED {
        ids.drain(..ids.len() - MAX_DISMISSED);
    }
    let value = ids.iter().map(i64::to_string).collect::<Vec<_>>().join(",");
    crate::features::settings::repo::set(conn, DISMISSED_KEY, &value, now_ms)
}

/// Biến một giao dịch có sẵn thành khoản đầu của một khoản nợ mới: chi → cho vay, thu → đi vay.
/// Giao dịch được đánh dấu điều chỉnh (không tính vào thống kê); số dư ví không đổi.
pub fn adopt(conn: &Connection, transaction_id: i64, person_name: &str, now_ms: i64, today: Date) -> AppResult<DebtView> {
    let (kind, amount, title, occurred_at, account_id, adjustment): (String, i64, String, i64, i64, bool) = conn
        .query_row(
            "SELECT kind, amount, title, occurred_at, account_id, is_adjustment FROM transactions WHERE id = ?1",
            params![transaction_id],
            |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?, r.get(3)?, r.get(4)?, r.get(5)?)),
        )
        .optional()?
        .ok_or_else(|| AppError::NotFound(format!("transaction {transaction_id}")))?;
    let linked: bool = conn.query_row(
        "SELECT EXISTS(SELECT 1 FROM debts WHERE transaction_id = ?1)
             OR EXISTS(SELECT 1 FROM debt_records WHERE transaction_id = ?1)",
        params![transaction_id],
        |r| r.get(0),
    )?;
    if adjustment || linked {
        return Err(AppError::InvalidInput("transaction already used".into()));
    }
    let direction = if kind == "expense" { DebtDirection::Lent } else { DebtDirection::Borrowed };
    let input = DebtInput {
        person_name: person_name.to_owned(),
        direction,
        amount,
        title,
        occurred_at,
        due_date: None,
        note: None,
        account_id: Some(account_id),
    };
    let clean: CleanDebt = clean_debt(&input)?;

    let tx = conn.unchecked_transaction()?;
    let person_id = find_or_create_person(&tx, &clean, now_ms)?;
    tx.execute(
        "INSERT INTO debts
            (person_id, direction, amount, title, occurred_at, account_id, transaction_id, created_at, updated_at)
         VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?8)",
        params![person_id, direction, amount, clean.title, occurred_at, account_id, transaction_id, now_ms],
    )?;
    let id = tx.last_insert_rowid();
    tx.execute(
        "UPDATE transactions SET is_adjustment = 1, updated_at = ?2 WHERE id = ?1",
        params![transaction_id, now_ms],
    )?;
    tx.commit()?;
    view(conn, id, today)
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::{core::db::open_in_memory, features::accounts::repo as accounts_repo};

    const NOW: i64 = 1_800_000_000_000;

    fn person(title: &str) -> Option<(DebtDirection, String)> {
        classify(title)
    }

    #[test]
    fn classifies_lending_titles() {
        assert_eq!(person("Cho vay Hùng"), Some((DebtDirection::Lent, "Hùng".into())));
        assert_eq!(person("cho mượn a Quý"), Some((DebtDirection::Lent, "a Quý".into())));
        assert_eq!(person("Cho Hùng mượn"), Some((DebtDirection::Lent, "Hùng".into())));
        assert_eq!(person("cho Anh Văn vay"), Some((DebtDirection::Lent, "Anh Văn".into())));
        assert_eq!(person("cho vay tiền Mẹ"), Some((DebtDirection::Lent, "Mẹ".into())));
    }

    #[test]
    fn classifies_borrowing_titles() {
        assert_eq!(person("Vay mẹ"), Some((DebtDirection::Borrowed, "mẹ".into())));
        assert_eq!(person("mượn của Hùng"), Some((DebtDirection::Borrowed, "Hùng".into())));
        assert_eq!(person("đi vay Phương"), Some((DebtDirection::Borrowed, "Phương".into())));
        assert_eq!(person("Vay từ chị Lan"), Some((DebtDirection::Borrowed, "chị Lan".into())));
    }

    #[test]
    fn rejects_unrelated_or_ambiguous_titles() {
        assert_eq!(person("Phở bò"), None);
        assert_eq!(person("Cho mẹ tiền"), None); // không có "vay / mượn"
        assert_eq!(person("vay"), None); // thiếu tên
        assert_eq!(person("cho vay"), None);
        assert_eq!(person("vay 500k mua xe"), None); // có số
        assert_eq!(person("vay mua nhà trả góp ngân hàng"), None); // quá nhiều từ
        assert_eq!(person("cho Hùng mượn xe máy"), None); // sau "mượn" còn chữ
        assert_eq!(person("Cho mượn"), None);
        assert_eq!(person(""), None);
    }

    fn setup() -> Connection {
        let conn = open_in_memory().unwrap();
        conn.execute("INSERT INTO accounts (name, kind, created_at, updated_at) VALUES ('A', 'cash', 1, 1)", []).unwrap();
        conn
    }

    fn add(conn: &Connection, kind: &str, amount: i64, title: &str, at: i64) -> i64 {
        conn.execute(
            "INSERT INTO transactions (account_id, kind, amount, occurred_at, title, title_key, created_at, updated_at)
             VALUES (1, ?1, ?2, ?3, ?4, '', 1, 1)",
            params![kind, amount, at, title],
        )
        .unwrap();
        conn.last_insert_rowid()
    }

    #[test]
    fn suggestions_require_matching_money_direction() {
        let conn = setup();
        add(&conn, "expense", 500, "Cho vay Hùng", NOW - 1_000);
        add(&conn, "income", 300, "Cho vay Hùng", NOW - 2_000); // chiều tiền sai
        add(&conn, "income", 900, "Vay mẹ", NOW - 3_000);
        add(&conn, "expense", 10, "Phở", NOW - 4_000);
        let list = suggestions(&conn, NOW).unwrap();
        let view: Vec<_> = list.iter().map(|s| (s.person_name.as_str(), s.direction, s.amount)).collect();
        assert_eq!(view, [("Hùng", DebtDirection::Lent, 500), ("mẹ", DebtDirection::Borrowed, 900)]);
    }

    #[test]
    fn old_transactions_are_not_suggested() {
        let conn = setup();
        add(&conn, "expense", 500, "Cho vay Hùng", NOW - LOOKBACK_MS - 1);
        assert!(suggestions(&conn, NOW).unwrap().is_empty());
    }

    #[test]
    fn dismissed_suggestions_stay_hidden() {
        let conn = setup();
        let id = add(&conn, "expense", 500, "Cho vay Hùng", NOW - 1_000);
        dismiss(&conn, id, 1).unwrap();
        dismiss(&conn, id, 1).unwrap(); // lặp lại không nhân đôi
        assert!(suggestions(&conn, NOW).unwrap().is_empty());
        assert_eq!(dismissed_ids(&conn).unwrap(), [id]);
    }

    #[test]
    fn adopting_links_transaction_keeps_balance_and_hides_it_from_stats() {
        let conn = setup();
        let id = add(&conn, "expense", 500, "Cho vay Hùng", NOW - 1_000);
        let before = accounts_repo::get(&conn, 1).unwrap().balance;
        let today = Date { year: 2027, month: 1, day: 15 };
        let debt = adopt(&conn, id, "Hùng", 5, today).unwrap();
        assert_eq!((debt.debt.direction, debt.outstanding), (DebtDirection::Lent, 500));
        let linked: Option<i64> = conn
            .query_row("SELECT transaction_id FROM debts WHERE id = ?1", params![debt.debt.id], |r| r.get(0))
            .unwrap();
        assert_eq!(linked, Some(id));
        assert_eq!(accounts_repo::get(&conn, 1).unwrap().balance, before); // số dư không đổi
        let adjustment: bool = conn.query_row("SELECT is_adjustment FROM transactions WHERE id = ?1", params![id], |r| r.get(0)).unwrap();
        assert!(adjustment);
        assert!(suggestions(&conn, NOW).unwrap().is_empty()); // không gợi ý lại
        // dùng lại giao dịch đó thì lỗi
        assert!(adopt(&conn, id, "Hùng", 6, today).is_err());
    }

    #[test]
    fn adopt_checks_transaction_and_name() {
        let conn = setup();
        let today = Date { year: 2027, month: 1, day: 15 };
        assert!(adopt(&conn, 999, "Hùng", 1, today).is_err());
        let id = add(&conn, "income", 500, "Vay mẹ", NOW);
        assert!(adopt(&conn, id, "   ", 1, today).is_err());
        let debt = adopt(&conn, id, "Mẹ", 1, today).unwrap();
        assert_eq!(debt.debt.direction, DebtDirection::Borrowed);
    }
}
