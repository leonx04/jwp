//! Chọn danh mục cho một tiêu đề từ lịch sử. Thuần, không đụng DB.
//!
//! Ba mức, từ chắc nhất: (1) đúng tiêu đề đã từng được xếp; (2) tiêu đề chứa tên một danh mục;
//! (3) các từ trong tiêu đề thường đi với một danh mục. Không đủ chắc thì không đoán.

use std::collections::HashMap;

use super::model::{CategoryBasis, CategorySuggestion};

/// Một dòng lịch sử đã gom: tiêu đề này đã được xếp vào danh mục kia bao nhiêu lần.
#[derive(Debug, Clone)]
pub struct HistoryRow {
    pub title_key: String,
    pub category_id: i64,
    pub uses: u32,
    /// Lần dùng gần nhất, UTC ms: hoà số lần thì thói quen mới hơn thắng.
    pub last_at: i64,
}

/// Từ quá chung, không nói lên loại chi tiêu.
const STOP_WORDS: &[&str] = &["mua", "tien", "cho", "va", "di", "la", "tra", "gui", "cua", "them", "moi", "thang", "ngay", "lan"];

/// Một từ phải xuất hiện ít nhất từng này lần mới được quyền bỏ phiếu.
const MIN_WORD_USES: u32 = 2;
/// Từ chỉ bỏ phiếu khi phần lớn lần dùng của nó rơi vào một danh mục (phần trăm).
const MIN_WORD_SHARE: u32 = 60;
/// Danh mục thắng phải chiếm ít nhất từng này phần trăm tổng phiếu.
const MIN_WINNER_SHARE: u32 = 60;

fn words(key: &str) -> impl Iterator<Item = &str> {
    key.split(|c: char| !c.is_alphanumeric())
        .filter(|w| w.chars().count() >= 2 && !w.chars().all(|c| c.is_ascii_digit()) && !STOP_WORDS.contains(w))
}

/// Danh mục có tổng phiếu cao nhất: `(mã, phiếu, tổng phiếu)`. Hoà thì lần dùng gần hơn thắng, rồi mã nhỏ hơn.
fn winner(votes: &HashMap<i64, (u32, i64)>) -> Option<(i64, u32, u32)> {
    let total: u32 = votes.values().map(|v| v.0).sum();
    votes
        .iter()
        .max_by(|a, b| a.1.0.cmp(&b.1.0).then(a.1.1.cmp(&b.1.1)).then(b.0.cmp(a.0)))
        .map(|(id, v)| (*id, v.0, total))
}

fn same_title(history: &[HistoryRow], key: &str) -> Option<i64> {
    let mut votes: HashMap<i64, (u32, i64)> = HashMap::new();
    for row in history.iter().filter(|r| r.title_key == key) {
        let entry = votes.entry(row.category_id).or_default();
        entry.0 += row.uses;
        entry.1 = entry.1.max(row.last_at);
    }
    // Tiêu đề chia đều nhiều danh mục: chỉ đề xuất khi một danh mục chiếm ít nhất một nửa
    winner(&votes).filter(|(_, got, total)| got * 2 >= *total).map(|(id, _, _)| id)
}

/// Tên danh mục (đã bỏ dấu) xuất hiện nguyên cụm trong tiêu đề; tên dài nhất thắng.
fn by_category_name(key: &str, categories: &[(i64, String)]) -> Option<i64> {
    let padded = format!(" {key} ");
    categories
        .iter()
        .filter(|(_, name)| name.chars().count() >= 3 && padded.contains(&format!(" {name} ")))
        .max_by_key(|(id, name)| (name.chars().count(), std::cmp::Reverse(*id)))
        .map(|(id, _)| *id)
}

fn by_words(history: &[HistoryRow], key: &str) -> Option<i64> {
    let mut votes: HashMap<i64, (u32, i64)> = HashMap::new();
    let mut seen: Vec<&str> = Vec::new();
    for word in words(key) {
        if seen.contains(&word) {
            continue;
        }
        seen.push(word);
        let mut per_category: HashMap<i64, (u32, i64)> = HashMap::new();
        for row in history.iter().filter(|r| words(&r.title_key).any(|w| w == word)) {
            let entry = per_category.entry(row.category_id).or_default();
            entry.0 += row.uses;
            entry.1 = entry.1.max(row.last_at);
        }
        if let Some((id, got, total)) = winner(&per_category)
            && total >= MIN_WORD_USES
            && got * 100 >= total * MIN_WORD_SHARE
        {
            let entry = votes.entry(id).or_default();
            entry.0 += got;
            entry.1 = entry.1.max(per_category[&id].1);
        }
    }
    winner(&votes).filter(|(_, got, total)| got * 100 >= total * MIN_WINNER_SHARE).map(|(id, _, _)| id)
}

/// `key` và tên trong `categories` đã bỏ dấu, viết thường. `history` chỉ gồm danh mục còn dùng, cùng loại thu/chi.
pub fn suggest(history: &[HistoryRow], categories: &[(i64, String)], key: &str) -> Option<CategorySuggestion> {
    if key.is_empty() {
        return None;
    }
    let found = |category_id, basis| Some(CategorySuggestion { category_id, basis });
    if let Some(id) = same_title(history, key) {
        return found(id, CategoryBasis::SameTitle);
    }
    if let Some(id) = by_category_name(key, categories) {
        return found(id, CategoryBasis::CategoryName);
    }
    by_words(history, key).and_then(|id| found(id, CategoryBasis::SimilarWords))
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;

    const FOOD: i64 = 1;
    const BILL: i64 = 2;
    const FUEL: i64 = 3;

    fn row(title_key: &str, category_id: i64, uses: u32, last_at: i64) -> HistoryRow {
        HistoryRow { title_key: title_key.into(), category_id, uses, last_at }
    }

    fn names() -> Vec<(i64, String)> {
        vec![(FOOD, "an uong".into()), (BILL, "hoa don".into()), (FUEL, "do xang".into())]
    }

    fn pick(history: &[HistoryRow], key: &str) -> Option<(i64, CategoryBasis)> {
        suggest(history, &names(), key).map(|s| (s.category_id, s.basis))
    }

    #[test]
    fn same_title_wins_by_majority() {
        let h = [row("an sang", BILL, 3, 10), row("an sang", FOOD, 9, 5)];
        assert_eq!(pick(&h, "an sang"), Some((FOOD, CategoryBasis::SameTitle)));
    }

    #[test]
    fn same_title_tie_goes_to_the_newer_habit() {
        let h = [row("ca phe", FOOD, 2, 100), row("ca phe", BILL, 2, 50)];
        assert_eq!(pick(&h, "ca phe"), Some((FOOD, CategoryBasis::SameTitle)));
    }

    #[test]
    fn scattered_title_is_not_guessed_from_itself() {
        let h = [row("linh tinh", 1, 1, 1), row("linh tinh", 2, 1, 2), row("linh tinh", 3, 1, 3)];
        assert_eq!(pick(&h, "linh tinh"), None);
    }

    #[test]
    fn category_name_inside_title_works_without_history() {
        assert_eq!(pick(&[], "do xang xe thue"), Some((FUEL, CategoryBasis::CategoryName)));
        // "xang" đứng một mình không phải cả cụm tên danh mục
        assert_eq!(pick(&[], "gia xang"), None);
    }

    #[test]
    fn similar_words_vote() {
        let h = [row("an sang", FOOD, 10, 1), row("an trua", FOOD, 3, 2), row("an bun", FOOD, 2, 3)];
        assert_eq!(pick(&h, "an toi"), Some((FOOD, CategoryBasis::SimilarWords)));
    }

    #[test]
    fn weak_or_generic_words_do_not_vote() {
        // "mua" là từ chung; "ao" mới xuất hiện một lần
        let h = [row("mua ao", FOOD, 1, 1), row("mua nuoc", BILL, 9, 2)];
        assert_eq!(pick(&h, "mua ao khoac"), None);
        // từ chia đôi hai danh mục thì không được bỏ phiếu
        let split = [row("ve xe", BILL, 2, 1), row("sua xe", FUEL, 2, 2)];
        assert_eq!(pick(&split, "rua xe"), None);
    }

    #[test]
    fn empty_title_gives_nothing() {
        assert_eq!(pick(&[row("a", 1, 5, 1)], ""), None);
    }
}
