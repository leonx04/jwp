//! Các phép kiểm tra thuần trên danh sách giao dịch.

use std::collections::{BTreeMap, HashSet};

use super::model::{DataIssue, IssueKind};
use crate::core::{
    calendar::{Date, local_start_ms},
    flow::Flow,
};

/// Hai giao dịch giống hệt cách nhau không quá ngần này thì nghi nhập trùng.
pub const DUPLICATE_WINDOW_MS: i64 = 10 * 60 * 1000;

/// Ngày sớm nhất hợp lý.
pub const EARLIEST: Date = Date {
    year: 2015,
    month: 1,
    day: 1,
};

/// Cho phép lệch tương lai (múi giờ, nhập trước một ngày).
const FUTURE_SLACK_MS: i64 = 36 * 60 * 60 * 1000;

/// Số tiền lệch quá ngần này lần so với trung vị thì coi là bất thường.
const OUTLIER_RATIO: i64 = 6;

/// Cần ít nhất ngần này lần cùng tiêu đề mới so sánh được.
const MIN_SAMPLES: usize = 4;

/// Một giao dịch để kiểm tra.
#[derive(Debug, Clone)]
pub struct CheckTx {
    pub id: i64,
    pub account_id: i64,
    pub kind: Flow,
    pub amount: i64,
    pub occurred_at: i64,
    pub title_key: String,
    pub category_id: Option<i64>,
}

fn median(values: &mut [i64]) -> i64 {
    values.sort_unstable();
    let mid = values.len() / 2;
    if values.len() % 2 == 1 {
        values[mid]
    } else {
        (values[mid - 1] + values[mid]) / 2
    }
}

/// Tìm mọi vấn đề. `unused_tags` là mã các nhãn chưa dùng.
pub fn find_issues(txs: &[CheckTx], unused_tags: &[i64], now_ms: i64) -> Vec<DataIssue> {
    let mut issues = Vec::new();
    let earliest = local_start_ms(EARLIEST);

    // Ngày sai
    let bad: Vec<i64> = txs
        .iter()
        .filter(|t| t.occurred_at < earliest || t.occurred_at > now_ms + FUTURE_SLACK_MS)
        .map(|t| t.id)
        .collect();
    if !bad.is_empty() {
        issues.push(DataIssue {
            kind: IssueKind::BadDate,
            ids: bad.clone(),
        });
    }
    let bad_ids: HashSet<i64> = bad.into_iter().collect();

    // Trùng: cùng ví + loại + số tiền + tiêu đề, các lần liền nhau trong vòng 10 phút
    let mut groups: BTreeMap<(i64, &'static str, i64, &str), Vec<&CheckTx>> = BTreeMap::new();
    for t in txs.iter().filter(|t| !bad_ids.contains(&t.id)) {
        groups
            .entry((
                t.account_id,
                t.kind.as_str(),
                t.amount,
                t.title_key.as_str(),
            ))
            .or_default()
            .push(t);
    }
    for list in groups.values_mut() {
        if list.len() < 2 {
            continue;
        }
        list.sort_by_key(|t| (t.occurred_at, t.id));
        let mut cluster = vec![list[0]];
        let mut flush = |cluster: &Vec<&CheckTx>| {
            if cluster.len() >= 2 {
                issues.push(DataIssue {
                    kind: IssueKind::Duplicate,
                    ids: cluster.iter().map(|t| t.id).collect(),
                });
            }
        };
        for t in &list[1..] {
            let last = cluster[cluster.len() - 1];
            if t.occurred_at - last.occurred_at <= DUPLICATE_WINDOW_MS {
                cluster.push(t);
            } else {
                flush(&cluster);
                cluster = vec![t];
            }
        }
        flush(&cluster);
    }

    // Số tiền bất thường so với các lần cùng tiêu đề
    let mut by_title: BTreeMap<(&'static str, &str), Vec<&CheckTx>> = BTreeMap::new();
    for t in txs
        .iter()
        .filter(|t| !t.title_key.is_empty() && !bad_ids.contains(&t.id))
    {
        by_title
            .entry((t.kind.as_str(), t.title_key.as_str()))
            .or_default()
            .push(t);
    }
    for list in by_title.values() {
        if list.len() < MIN_SAMPLES {
            continue;
        }
        let mut amounts: Vec<i64> = list.iter().map(|t| t.amount).collect();
        let m = median(&mut amounts);
        if m <= 0 {
            continue;
        }
        let odd: Vec<i64> = list
            .iter()
            .filter(|t| t.amount > m * OUTLIER_RATIO || t.amount < m / OUTLIER_RATIO)
            .map(|t| t.id)
            .collect();
        // Chỉ khi số lệch là thiểu số, nếu không thì "bình thường" mới là cái lệch
        if !odd.is_empty() && odd.len() <= list.len() / 2 {
            issues.push(DataIssue {
                kind: IssueKind::Outlier,
                ids: odd,
            });
        }
    }

    // Chưa phân loại
    let uncategorized: Vec<i64> = txs
        .iter()
        .filter(|t| t.category_id.is_none())
        .map(|t| t.id)
        .collect();
    if !uncategorized.is_empty() {
        issues.push(DataIssue {
            kind: IssueKind::Uncategorized,
            ids: uncategorized,
        });
    }

    if !unused_tags.is_empty() {
        issues.push(DataIssue {
            kind: IssueKind::UnusedTag,
            ids: unused_tags.to_vec(),
        });
    }
    issues
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;

    const NOW: i64 = 1_790_000_000_000; // cuối 2026
    const MIN: i64 = 60_000;

    fn tx(id: i64, amount: i64, at: i64, title: &str, category: Option<i64>) -> CheckTx {
        CheckTx {
            id,
            account_id: 1,
            kind: Flow::Expense,
            amount,
            occurred_at: at,
            title_key: title.into(),
            category_id: category,
        }
    }

    fn kinds(issues: &[DataIssue]) -> Vec<IssueKind> {
        issues.iter().map(|i| i.kind).collect()
    }

    #[test]
    fn clean_data_has_no_issues() {
        let txs = vec![
            tx(1, 100, NOW - 1000 * MIN, "pho", Some(1)),
            tx(2, 120, NOW - 500 * MIN, "pho", Some(1)),
        ];
        assert!(find_issues(&txs, &[], NOW).is_empty());
    }

    #[test]
    fn flags_dates_too_old_or_in_the_future() {
        let old = local_start_ms(Date {
            year: 2010,
            month: 1,
            day: 1,
        });
        let txs = vec![
            tx(1, 100, old, "a", Some(1)),
            tx(2, 100, NOW + 5 * 24 * 3600 * 1000, "b", Some(1)),
            tx(3, 100, NOW - MIN, "c", Some(1)),
        ];
        let issues = find_issues(&txs, &[], NOW);
        assert_eq!(issues[0].kind, IssueKind::BadDate);
        assert_eq!(issues[0].ids, vec![1, 2]);
    }

    #[test]
    fn flags_near_identical_entries_as_duplicates() {
        let base = NOW - 10_000 * MIN;
        let txs = vec![
            tx(1, 50_000, base, "ca phe", Some(1)),
            tx(2, 50_000, base + 5 * MIN, "ca phe", Some(1)),
            tx(3, 50_000, base + 12 * MIN, "ca phe", Some(1)), // cách tx 2 là 7 phút: cùng cụm
            tx(4, 50_000, base + 3 * 24 * 60 * MIN, "ca phe", Some(1)), // hôm sau: không phải trùng
        ];
        let issues = find_issues(&txs, &[], NOW);
        let dup: Vec<_> = issues
            .iter()
            .filter(|i| i.kind == IssueKind::Duplicate)
            .collect();
        assert_eq!(dup.len(), 1);
        assert_eq!(dup[0].ids, vec![1, 2, 3]);
    }

    #[test]
    fn different_wallet_or_amount_is_not_duplicate() {
        let base = NOW - 10_000 * MIN;
        let mut other = tx(2, 50_000, base + MIN, "ca phe", Some(1));
        other.account_id = 2;
        let txs = vec![
            tx(1, 50_000, base, "ca phe", Some(1)),
            other,
            tx(3, 60_000, base + MIN, "ca phe", Some(1)),
        ];
        assert!(!kinds(&find_issues(&txs, &[], NOW)).contains(&IssueKind::Duplicate));
    }

    #[test]
    fn flags_outlier_amounts_only_with_enough_samples() {
        let base = NOW - 100_000 * MIN;
        let mut txs: Vec<CheckTx> = (1..=5)
            .map(|i| tx(i, 50_000, base + i * 1000 * MIN, "pho", Some(1)))
            .collect();
        txs.push(tx(6, 5_000_000, base + 9000 * MIN, "pho", Some(1)));
        let issues = find_issues(&txs, &[], NOW);
        let odd = issues
            .iter()
            .find(|i| i.kind == IssueKind::Outlier)
            .unwrap();
        assert_eq!(odd.ids, vec![6]);

        // chỉ 3 mẫu: không đủ để kết luận
        let few = vec![
            tx(1, 50_000, base, "x", Some(1)),
            tx(2, 50_000, base + 1000 * MIN, "x", Some(1)),
            tx(3, 5_000_000, base + 2000 * MIN, "x", Some(1)),
        ];
        assert!(!kinds(&find_issues(&few, &[], NOW)).contains(&IssueKind::Outlier));
    }

    #[test]
    fn outlier_needs_to_be_the_minority() {
        let base = NOW - 100_000 * MIN;
        let txs = vec![
            tx(1, 10, base, "x", Some(1)),
            tx(2, 10, base + 1000 * MIN, "x", Some(1)),
            tx(3, 1_000_000, base + 2000 * MIN, "x", Some(1)),
            tx(4, 1_000_000, base + 3000 * MIN, "x", Some(1)),
            tx(5, 1_000_000, base + 4000 * MIN, "x", Some(1)),
        ];
        // trung vị 1.000.000: chỉ 2 khoản 10 đồng lệch (thiểu số) → báo
        let issues = find_issues(&txs, &[], NOW);
        let odd = issues
            .iter()
            .find(|i| i.kind == IssueKind::Outlier)
            .unwrap();
        assert_eq!(odd.ids, vec![1, 2]);
    }

    #[test]
    fn flags_uncategorized_and_unused_tags() {
        let txs = vec![
            tx(1, 100, NOW - MIN, "a", None),
            tx(2, 100, NOW - 2 * MIN, "b", Some(1)),
        ];
        let issues = find_issues(&txs, &[7, 9], NOW);
        assert_eq!(
            kinds(&issues),
            vec![IssueKind::Uncategorized, IssueKind::UnusedTag]
        );
        assert_eq!(issues[0].ids, vec![1]);
        assert_eq!(issues[1].ids, vec![7, 9]);
    }
}
