//! Chọn các khoản hay dùng từ lịch sử. Thuần, không đụng DB.

use std::collections::{HashMap, HashSet};

use super::model::FrequentEntry;
use crate::core::calendar::{VN_OFFSET_MS, local_date};

/// Chỉ xét lịch sử trong khoảng này: thói quen cũ hơn không còn đúng.
pub const LOOKBACK_MS: i64 = 120 * DAY_MS;
const DAY_MS: i64 = 86_400_000;
const HOUR_MS: i64 = 3_600_000;
/// Lặp ít nhất từng này lần mới coi là hay dùng.
const MIN_USES: usize = 3;
/// Số tiền, ví, danh mục lấy theo từng này lần gần nhất.
const RECENT: usize = 10;
/// Khoản lớn hơn mức này không ghi bằng một chạm (dễ bấm nhầm, nên soát trong form).
const MAX_QUICK_AMOUNT: i64 = 500_000;
/// "Cùng khung giờ": giờ thường ghi cách giờ hiện tại không quá từng này giờ.
const NEAR_HOURS: i64 = 2;

/// Một lần chi có tiêu đề, đưa vào xét. Danh sách đầu vào phải xếp **mới nhất trước**.
#[derive(Debug, Clone)]
pub struct Spend {
    pub title_key: String,
    pub title: String,
    pub amount: i64,
    pub account_id: i64,
    pub category_id: Option<i64>,
    pub occurred_at: i64,
}

/// Giá trị xuất hiện nhiều nhất; hoà thì lấy giá trị dùng gần hơn (đứng trước trong danh sách).
fn most_common<T: Copy + Eq + std::hash::Hash>(values: impl Iterator<Item = T>) -> Option<T> {
    let mut counts: HashMap<T, (usize, usize)> = HashMap::new();
    for (position, value) in values.enumerate() {
        let entry = counts.entry(value).or_insert((0, position));
        entry.0 += 1;
    }
    counts.into_iter().max_by(|a, b| a.1.0.cmp(&b.1.0).then(b.1.1.cmp(&a.1.1))).map(|(value, _)| value)
}

fn hour_of_day(ms: i64) -> i64 {
    (ms + VN_OFFSET_MS).rem_euclid(DAY_MS) / HOUR_MS
}

/// Khoảng cách giữa hai giờ trên mặt đồng hồ 24 giờ.
fn hour_distance(a: i64, b: i64) -> i64 {
    let diff = (a - b).abs();
    diff.min(24 - diff)
}

/// `excluded`: tiêu đề (đã bỏ dấu) đã có lịch định kỳ nên không cần ghi tay.
/// Thứ tự: khoản hay ghi vào khung giờ hiện tại trước, rồi nhiều lần hơn, rồi mới hơn.
pub fn pick(spends: &[Spend], excluded: &HashSet<String>, now_ms: i64, limit: usize) -> Vec<FrequentEntry> {
    let mut order: Vec<&str> = Vec::new();
    let mut groups: HashMap<&str, Vec<&Spend>> = HashMap::new();
    for spend in spends.iter().filter(|s| s.occurred_at >= now_ms - LOOKBACK_MS && s.occurred_at <= now_ms + DAY_MS) {
        groups
            .entry(spend.title_key.as_str())
            .or_insert_with(|| {
                order.push(spend.title_key.as_str());
                Vec::new()
            })
            .push(spend);
    }
    let today = local_date(now_ms);
    let now_hour = hour_of_day(now_ms);

    let mut found: Vec<(bool, i64, FrequentEntry)> = order
        .into_iter()
        .filter(|key| !key.is_empty() && !excluded.contains(*key))
        .filter_map(|key| {
            let all = &groups[key];
            if all.len() < MIN_USES {
                return None;
            }
            let recent = &all[..all.len().min(RECENT)];
            let latest = recent.first()?;
            let amount = most_common(recent.iter().map(|s| s.amount))?;
            if amount > MAX_QUICK_AMOUNT {
                return None;
            }
            let usual_hour = most_common(recent.iter().map(|s| hour_of_day(s.occurred_at)))?;
            let entry = FrequentEntry {
                title: latest.title.clone(),
                amount,
                account_id: most_common(recent.iter().map(|s| s.account_id))?,
                category_id: most_common(recent.iter().map(|s| s.category_id))?,
                uses: u32::try_from(all.len()).unwrap_or(u32::MAX),
                done_today: local_date(latest.occurred_at) == today,
            };
            Some((hour_distance(usual_hour, now_hour) <= NEAR_HOURS, latest.occurred_at, entry))
        })
        .collect();

    found.sort_by(|a, b| {
        // Khoản đã ghi hôm nay xuống sau: ít khả năng ghi lần nữa
        a.2.done_today
            .cmp(&b.2.done_today)
            .then(b.0.cmp(&a.0))
            .then(b.2.uses.cmp(&a.2.uses))
            .then(b.1.cmp(&a.1))
    });
    found.into_iter().take(limit).map(|(_, _, entry)| entry).collect()
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::core::calendar::{Date, local_start_ms};

    /// Giờ `hour` ngày `day`/11/2026 theo giờ Việt Nam.
    fn at(day: u32, hour: i64) -> i64 {
        local_start_ms(Date { year: 2026, month: 11, day }) + hour * HOUR_MS
    }

    fn spend(key: &str, amount: i64, account: i64, category: i64, when: i64) -> Spend {
        Spend { title_key: key.into(), title: key.to_uppercase(), amount, account_id: account, category_id: Some(category), occurred_at: when }
    }

    fn sorted(mut list: Vec<Spend>) -> Vec<Spend> {
        list.sort_by_key(|s| std::cmp::Reverse(s.occurred_at));
        list
    }

    fn titles(list: &[Spend], now: i64) -> Vec<String> {
        pick(list, &HashSet::new(), now, 6).into_iter().map(|e| e.title).collect()
    }

    #[test]
    fn needs_three_uses_and_takes_usual_values() {
        let list = sorted(vec![
            spend("an sang", 30_000, 1, 5, at(1, 8)),
            spend("an sang", 30_000, 2, 5, at(2, 8)),
            spend("an sang", 35_000, 2, 6, at(3, 8)),
            spend("hiem", 10_000, 1, 5, at(3, 9)),
            spend("hiem", 10_000, 1, 5, at(4, 9)),
        ]);
        let got = pick(&list, &HashSet::new(), at(10, 8), 6);
        assert_eq!(got.len(), 1);
        let e = &got[0];
        assert_eq!((e.amount, e.account_id, e.category_id, e.uses, e.done_today), (30_000, 2, Some(5), 3, false));
    }

    #[test]
    fn current_time_of_day_comes_first_even_with_fewer_uses() {
        let mut list: Vec<Spend> = (1..=6).map(|d| spend("an sang", 30_000, 1, 5, at(d, 7))).collect();
        list.extend((1..=3).map(|d| spend("an toi", 40_000, 1, 5, at(d, 19))));
        let list = sorted(list);
        assert_eq!(titles(&list, at(20, 19)), ["AN TOI", "AN SANG"]);
        assert_eq!(titles(&list, at(20, 7)), ["AN SANG", "AN TOI"]);
    }

    #[test]
    fn done_today_moves_to_the_end_and_is_flagged() {
        let mut list: Vec<Spend> = [1, 2, 10].iter().map(|d| spend("ca phe", 35_000, 1, 5, at(*d, 8))).collect();
        list.extend((1..=3).map(|d| spend("nuoc", 20_000, 1, 5, at(d, 15))));
        let got = pick(&sorted(list), &HashSet::new(), at(10, 9), 6);
        assert_eq!(got[0].title, "NUOC");
        assert!(got[1].done_today);
    }

    #[test]
    fn skips_scheduled_large_and_old_ones() {
        let mut list: Vec<Spend> = (1..=3).map(|d| spend("claude", 100_000, 1, 5, at(d, 8))).collect();
        list.extend((1..=3).map(|d| spend("gui me", 2_000_000, 1, 5, at(d, 8))));
        list.extend((1..=3).map(|d| spend("cu", 20_000, 1, 5, at(d, 8) - LOOKBACK_MS)));
        let excluded: HashSet<String> = ["claude".to_owned()].into();
        assert!(pick(&sorted(list), &excluded, at(10, 8), 6).is_empty());
    }

    #[test]
    fn hour_distance_wraps_around_midnight() {
        assert_eq!(hour_distance(23, 1), 2);
        assert_eq!(hour_distance(8, 20), 12);
    }
}
