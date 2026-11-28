//! Lưu các món theo khoản chi và tổng hợp những thứ đã mua.

use std::collections::HashMap;

use rusqlite::{Connection, params};

use super::model::{ItemPurchase, ItemSort, LineItem, PurchasedItem};
use crate::core::{
    error::{AppError, AppResult},
    money::MAX_AMOUNT,
    text::normalize_for_search,
    validate::clean_name,
};

pub const MAX_ITEMS_PER_TRANSACTION: usize = 100;
const MAX_NAME_LEN: usize = 80;
const MAX_QUANTITY_MILLI: i64 = 999_999_000;
/// Số dòng tối đa của danh sách tổng hợp.
const MAX_SUMMARY: u32 = 200;

/// Đơn giá = thành tiền / số lượng, làm tròn.
fn unit_price(amount: i64, quantity_milli: i64) -> i64 {
    let quantity = i128::from(quantity_milli.max(1));
    i64::try_from((i128::from(amount) * 1000 + quantity / 2) / quantity).unwrap_or(i64::MAX)
}

pub fn list(conn: &Connection, transaction_id: i64) -> AppResult<Vec<LineItem>> {
    let mut stmt = conn.prepare(
        "SELECT name, quantity_milli, amount FROM transaction_items WHERE transaction_id = ?1 ORDER BY position, id",
    )?;
    let rows = stmt.query_map(params![transaction_id], |r| {
        Ok(LineItem { name: r.get(0)?, quantity_milli: r.get(1)?, amount: r.get(2)? })
    })?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

/// Thay toàn bộ danh sách món của một khoản (danh sách rỗng = xoá hết). Lỗi ở bất kỳ món nào thì không đổi gì.
pub fn set(conn: &Connection, transaction_id: i64, items: &[LineItem]) -> AppResult<()> {
    if items.len() > MAX_ITEMS_PER_TRANSACTION {
        return Err(AppError::InvalidInput("too many items".into()));
    }
    let exists: bool = conn.query_row("SELECT EXISTS(SELECT 1 FROM transactions WHERE id = ?1)", params![transaction_id], |r| r.get(0))?;
    if !exists {
        return Err(AppError::NotFound(format!("transaction {transaction_id}")));
    }
    let tx = conn.unchecked_transaction()?;
    tx.execute("DELETE FROM transaction_items WHERE transaction_id = ?1", params![transaction_id])?;
    for (position, item) in items.iter().enumerate() {
        let name = clean_name(&item.name, MAX_NAME_LEN)?;
        if !(0..=MAX_AMOUNT).contains(&item.amount) || !(1..=MAX_QUANTITY_MILLI).contains(&item.quantity_milli) {
            return Err(AppError::InvalidInput("item amount or quantity".into()));
        }
        tx.execute(
            "INSERT INTO transaction_items (transaction_id, name, name_key, quantity_milli, amount, position)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6)",
            params![
                transaction_id,
                name,
                normalize_for_search(&name),
                item.quantity_milli,
                item.amount,
                i64::try_from(position).unwrap_or(i64::MAX)
            ],
        )?;
    }
    tx.commit()?;
    Ok(())
}

/// Mọi lần mua trong `[from, to)`, mới nhất trước; `name_key` rỗng nghĩa là mọi món.
fn purchases(conn: &Connection, from: i64, to: i64, name_key: Option<&str>) -> AppResult<Vec<(String, ItemPurchase)>> {
    let mut stmt = conn.prepare(
        "SELECT i.name_key, t.id, t.occurred_at, t.title, i.name, i.quantity_milli, i.amount, t.kind
         FROM transaction_items i JOIN transactions t ON t.id = i.transaction_id
         WHERE t.kind = 'expense' AND t.occurred_at >= ?1 AND t.occurred_at < ?2 AND (?3 IS NULL OR i.name_key = ?3)
         ORDER BY t.occurred_at DESC, t.id DESC, i.position",
    )?;
    let rows = stmt.query_map(params![from, to, name_key], |r| {
        let quantity_milli: i64 = r.get(5)?;
        let amount: i64 = r.get(6)?;
        Ok((
            r.get::<_, String>(0)?,
            ItemPurchase {
                transaction_id: r.get(1)?,
                occurred_at: r.get(2)?,
                store: r.get(3)?,
                name: r.get(4)?,
                quantity_milli,
                amount,
                unit_price: unit_price(amount, quantity_milli),
                kind: r.get(7)?,
            },
        ))
    })?;
    Ok(rows.collect::<Result<Vec<_>, _>>()?)
}

/// Những thứ đã mua trong `[from, to)`, gộp theo tên. `search` lọc theo tên không dấu.
pub fn summary(conn: &Connection, from: i64, to: i64, sort: ItemSort, search: &str, limit: u32) -> AppResult<Vec<PurchasedItem>> {
    let needle = normalize_for_search(search);
    let mut out: Vec<PurchasedItem> = Vec::new();
    let mut index: HashMap<String, usize> = HashMap::new();
    let mut last_transaction: Vec<i64> = Vec::new();
    for (key, purchase) in purchases(conn, from, to, None)? {
        if !needle.is_empty() && !key.contains(&needle) {
            continue;
        }
        let at = *index.entry(key.clone()).or_insert_with(|| {
            // Dòng đầu tiên gặp là lần mua gần nhất
            out.push(PurchasedItem {
                name: purchase.name.clone(),
                name_key: key,
                times: 0,
                quantity_milli: 0,
                total: 0,
                last_at: purchase.occurred_at,
                last_unit_price: purchase.unit_price,
            });
            last_transaction.push(0);
            out.len() - 1
        });
        // Một hoá đơn ghi cùng món hai dòng vẫn tính là một lần mua
        if last_transaction[at] != purchase.transaction_id {
            last_transaction[at] = purchase.transaction_id;
            out[at].times += 1;
        }
        out[at].quantity_milli = out[at].quantity_milli.saturating_add(purchase.quantity_milli);
        out[at].total = out[at].total.saturating_add(purchase.amount);
    }
    match sort {
        ItemSort::Times => out.sort_by_key(|p| std::cmp::Reverse((p.times, p.total, p.last_at))),
        ItemSort::Money => out.sort_by_key(|p| std::cmp::Reverse((p.total, p.times, p.last_at))),
    }
    out.truncate(limit.min(MAX_SUMMARY) as usize);
    Ok(out)
}

/// Lịch sử mua một món, mới nhất trước.
pub fn history(conn: &Connection, name_key: &str) -> AppResult<Vec<ItemPurchase>> {
    Ok(purchases(conn, i64::MIN, i64::MAX, Some(name_key))?.into_iter().map(|(_, p)| p).collect())
}

/// Đổi tên mọi dòng của một món. Đổi thành tên đã có thì hai nhóm được gộp. Trả về số dòng đã đổi.
pub fn rename(conn: &Connection, name_key: &str, new_name: &str) -> AppResult<u32> {
    let name = clean_name(new_name, MAX_NAME_LEN)?;
    let changed = conn.execute(
        "UPDATE transaction_items SET name = ?2, name_key = ?3 WHERE name_key = ?1",
        params![name_key, name, normalize_for_search(&name)],
    )?;
    Ok(u32::try_from(changed).unwrap_or(u32::MAX))
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::{
        core::{db::open_in_memory, flow::Flow},
        features::transactions::{logic::clean, model::TransactionInput, repo as transactions},
    };

    fn setup() -> Connection {
        let conn = open_in_memory().unwrap();
        conn.execute("INSERT INTO accounts (name, kind, created_at, updated_at) VALUES ('A', 'cash', 1, 1)", []).unwrap();
        conn
    }

    fn bill(conn: &Connection, store: &str, at: i64) -> i64 {
        let input = TransactionInput {
            account_id: 1,
            category_id: None,
            kind: Flow::Expense,
            amount: 100_000,
            title: store.into(),
            note: None,
            occurred_at: at,
        };
        let c = clean(&input).unwrap();
        transactions::insert(conn, &input, &c, at).unwrap().id
    }

    fn line(name: &str, quantity_milli: i64, amount: i64) -> LineItem {
        LineItem { name: name.into(), quantity_milli, amount }
    }

    fn names(conn: &Connection, sort: ItemSort, search: &str) -> Vec<(String, u32, i64)> {
        summary(conn, 0, i64::MAX, sort, search, 50).unwrap().into_iter().map(|p| (p.name, p.times, p.total)).collect()
    }

    #[test]
    fn replaces_lines_and_rolls_back_on_a_bad_one() {
        let conn = setup();
        let id = bill(&conn, "Winmart", 10);
        set(&conn, id, &[line("Sữa", 2000, 64_000), line("Mì", 1000, 4_500)]).unwrap();
        assert_eq!(list(&conn, id).unwrap().len(), 2);
        assert!(set(&conn, id, &[line("Kem", 1000, 1), line(" ", 1000, 1)]).is_err());
        assert_eq!(list(&conn, id).unwrap()[0].name, "Sữa");
        set(&conn, id, &[]).unwrap();
        assert!(list(&conn, id).unwrap().is_empty());
        assert!(set(&conn, 999, &[]).is_err());
        assert!(set(&conn, id, &[line("x y", 0, 1)]).is_err());
    }

    #[test]
    fn summarises_by_name_counting_each_bill_once() {
        let conn = setup();
        let first = bill(&conn, "Winmart", 10);
        let second = bill(&conn, "Co.op", 20);
        set(&conn, first, &[line("Sữa TH", 1000, 30_000), line("sữa th", 1000, 30_000), line("Gạo", 1000, 180_000)]).unwrap();
        set(&conn, second, &[line("SỮA TH", 2000, 66_000)]).unwrap();

        assert_eq!(names(&conn, ItemSort::Times, ""), vec![("SỮA TH".into(), 2, 126_000), ("Gạo".into(), 1, 180_000)]);
        assert_eq!(names(&conn, ItemSort::Money, "")[0].0, "Gạo");
        assert_eq!(names(&conn, ItemSort::Times, "gao").len(), 1);
        let top = &summary(&conn, 0, i64::MAX, ItemSort::Times, "", 1).unwrap()[0];
        assert_eq!((top.last_unit_price, top.quantity_milli, top.last_at), (33_000, 4000, 20));
        assert!(summary(&conn, 15, 20, ItemSort::Times, "", 50).unwrap().is_empty());

        let past = history(&conn, "sua th").unwrap();
        assert_eq!(past.iter().map(|p| (p.store.as_str(), p.unit_price)).collect::<Vec<_>>(), [("Co.op", 33_000), ("Winmart", 30_000), ("Winmart", 30_000)]);
    }

    #[test]
    fn transaction_search_also_looks_inside_bills() {
        use crate::features::transactions::model::TransactionFilter;
        let conn = setup();
        let first = bill(&conn, "Winmart", 10);
        bill(&conn, "Quán phở", 20);
        set(&conn, first, &[line("Sữa TH 1L", 1000, 30_000)]).unwrap();
        let find = |text: &str| {
            let filter = TransactionFilter { search: Some(text.to_owned()), ..Default::default() };
            transactions::list(&conn, &filter).unwrap().into_iter().map(|t| t.title).collect::<Vec<_>>()
        };
        assert_eq!(find("sua th"), ["Winmart"]);
        assert_eq!(find("pho"), ["Quán phở"]); // vẫn tìm theo tiêu đề
        assert!(find("%").is_empty()); // ký tự đại diện được coi là chữ thường
        assert!(find("khong co").is_empty());
    }

    #[test]
    fn renaming_merges_misread_names_and_deleting_a_bill_removes_its_lines() {
        let conn = setup();
        let first = bill(&conn, "A", 10);
        set(&conn, first, &[line("Mì Hảo Hảo", 1000, 4_500), line("Mi Hao Ha0", 1000, 4_500)]).unwrap();
        assert_eq!(rename(&conn, "mi hao ha0", "Mì Hảo Hảo").unwrap(), 1);
        assert_eq!(names(&conn, ItemSort::Times, "").len(), 1);
        assert!(rename(&conn, "mi hao hao", "  ").is_err());
        transactions::delete(&conn, first).unwrap();
        assert!(history(&conn, "mi hao hao").unwrap().is_empty());
    }
}
