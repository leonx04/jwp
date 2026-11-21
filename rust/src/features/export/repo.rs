//! Xuất giao dịch và chuyển tiền trong một khoảng thời gian.

use std::collections::HashMap;

use rusqlite::{Connection, params};

use super::logic::{HEADER, line, local_datetime};
use crate::core::error::AppResult;

/// Tên hiển thị của danh mục: tự tạo thì dùng tên, mặc định thì tra `labels` theo khoá (không có thì dùng khoá).
fn category_label(
    name: Option<String>,
    key: Option<String>,
    labels: &HashMap<String, String>,
) -> String {
    match (name, key) {
        (Some(n), _) => n,
        (None, Some(k)) => labels.get(&k).cloned().unwrap_or(k),
        (None, None) => String::new(),
    }
}

/// CSV của giao dịch và chuyển tiền có thời điểm trong `[from, to)`, cũ nhất trước.
/// Dòng chuyển tiền có loại `transfer` và cột ví là `nguồn → đích`.
pub fn transactions_csv(
    conn: &Connection,
    from: i64,
    to: i64,
    category_labels: &HashMap<String, String>,
) -> AppResult<String> {
    // (thời điểm, mã để sắp ổn định, các ô)
    let mut rows: Vec<(i64, i64, Vec<String>)> = Vec::new();

    let mut stmt = conn.prepare(
        "SELECT t.id, t.occurred_at, t.kind, t.amount, a.name, c.name, c.key, t.title, t.note,
                (SELECT group_concat(g.name, ';') FROM transaction_tags tt
                 JOIN tags g ON g.id = tt.tag_id WHERE tt.transaction_id = t.id)
         FROM transactions t
         JOIN accounts a ON a.id = t.account_id
         LEFT JOIN categories c ON c.id = t.category_id
         WHERE t.occurred_at >= ?1 AND t.occurred_at < ?2",
    )?;
    let txs = stmt.query_map(params![from, to], |r| {
        let at: i64 = r.get(1)?;
        let kind: String = r.get(2)?;
        Ok((
            at,
            r.get::<_, i64>(0)?,
            vec![
                local_datetime(at),
                kind,
                r.get::<_, i64>(3)?.to_string(),
                r.get::<_, String>(4)?,
                category_label(r.get(5)?, r.get(6)?, category_labels),
                r.get::<_, String>(7)?,
                r.get::<_, Option<String>>(8)?.unwrap_or_default(),
                r.get::<_, Option<String>>(9)?.unwrap_or_default(),
            ],
        ))
    })?;
    for row in txs {
        rows.push(row?);
    }

    let mut stmt = conn.prepare(
        "SELECT f.id, f.occurred_at, f.amount, f.fee, a.name, b.name, f.title, f.note
         FROM transfers f
         JOIN accounts a ON a.id = f.from_account_id
         JOIN accounts b ON b.id = f.to_account_id
         WHERE f.occurred_at >= ?1 AND f.occurred_at < ?2",
    )?;
    let transfers = stmt.query_map(params![from, to], |r| {
        let at: i64 = r.get(1)?;
        let fee: i64 = r.get(3)?;
        let note: String = r.get::<_, Option<String>>(7)?.unwrap_or_default();
        let note = if fee > 0 {
            format!("{note} (fee {fee})").trim().to_owned()
        } else {
            note
        };
        Ok((
            at,
            // Mã chuyển tiền lệch xa để không trùng khoá sắp xếp với giao dịch cùng thời điểm
            i64::MAX / 2 + r.get::<_, i64>(0)?,
            vec![
                local_datetime(at),
                "transfer".to_owned(),
                r.get::<_, i64>(2)?.to_string(),
                format!("{} → {}", r.get::<_, String>(4)?, r.get::<_, String>(5)?),
                String::new(),
                r.get::<_, Option<String>>(6)?.unwrap_or_default(),
                note,
                String::new(),
            ],
        ))
    })?;
    for row in transfers {
        rows.push(row?);
    }

    rows.sort_by_key(|(at, id, _)| (*at, *id));
    let mut out = String::new();
    out.push_str(&HEADER.join(","));
    out.push('\n');
    for (_, _, cells) in rows {
        out.push_str(&line(&cells));
        out.push('\n');
    }
    Ok(out)
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::core::db::open_in_memory;

    fn setup() -> Connection {
        let conn = open_in_memory().unwrap();
        let run = |sql: &str| conn.execute(sql, []).unwrap();
        run(
            "INSERT INTO accounts (name, kind, created_at, updated_at) VALUES ('Ví', 'cash', 1, 1), ('Bank', 'bank', 1, 1)",
        );
        run(
            "INSERT INTO tags (name, name_key, created_at, updated_at) VALUES ('A', 'a', 1, 1), ('B', 'b', 1, 1)",
        );
        run(
            "INSERT INTO transactions (account_id, category_id, kind, amount, occurred_at, title, note, created_at, updated_at) VALUES (1, (SELECT id FROM categories WHERE key = 'food'), 'expense', 50000, 3600000, 'Phở, bò', 'có \"nước\"', 1, 1)",
        );
        run(
            "INSERT INTO transactions (account_id, kind, amount, occurred_at, title, created_at, updated_at) VALUES (1, 'income', 9, 7200000, '=HYPERLINK(\"x\")', 1, 1)",
        );
        run("INSERT INTO transaction_tags (transaction_id, tag_id) VALUES (1, 1), (1, 2)");
        run(
            "INSERT INTO transfers (from_account_id, to_account_id, amount, fee, occurred_at, created_at, updated_at) VALUES (1, 2, 300000, 1000, 5400000, 1, 1)",
        );
        conn
    }

    #[test]
    fn csv_has_header_sorted_rows_escaping_and_translated_categories() {
        let conn = setup();
        let labels = HashMap::from([("food".to_owned(), "Ăn uống".to_owned())]);
        let csv = transactions_csv(&conn, 0, 10_000_000, &labels).unwrap();
        let lines: Vec<&str> = csv.lines().collect();
        assert_eq!(
            lines[0],
            "date,type,amount,account,category,title,note,tags"
        );
        assert_eq!(lines.len(), 4);
        // sắp theo thời gian: 1h, 1h30 (chuyển tiền), 2h
        assert_eq!(
            lines[1],
            "1970-01-01 08:00,expense,50000,Ví,Ăn uống,\"Phở, bò\",\"có \"\"nước\"\"\",A;B"
        );
        assert!(lines[2].starts_with("1970-01-01 08:30,transfer,300000,Ví → Bank,,"));
        assert!(lines[2].contains("(fee 1000)"));
        // ô giống công thức được vô hiệu hoá
        assert!(lines[3].contains("\"'=HYPERLINK(\"\"x\"\")\""));
    }

    #[test]
    fn missing_label_falls_back_to_key_and_range_filters() {
        let conn = setup();
        let csv = transactions_csv(&conn, 0, 10_000_000, &HashMap::new()).unwrap();
        assert!(csv.contains(",food,"));
        // khoảng chỉ có giao dịch thứ hai (không gồm cận trên)
        let only = transactions_csv(&conn, 7_000_000, 7_200_001, &HashMap::new()).unwrap();
        assert_eq!(only.lines().count(), 2);
        let none = transactions_csv(&conn, 99_000_000, 100_000_000, &HashMap::new()).unwrap();
        assert_eq!(none.lines().count(), 1); // chỉ có tiêu đề
    }
}
