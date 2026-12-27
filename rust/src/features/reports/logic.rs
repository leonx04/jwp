//! Phép tính thuần của báo cáo: không đụng DB nên test được bằng số dựng tay.

use std::collections::BTreeSet;

use super::model::{DayAmount, HealthSnapshot, Sankey, SankeyLink, SankeyNode, SankeyNodeKind, WeekdayAmount};
use crate::{
    core::calendar::Date,
    features::stats::model::{CategoryTotal, MonthTotal},
};

/// Số nguồn thu tối đa trên biểu đồ (phần còn lại gom thành một nút).
pub const MAX_INCOME_NODES: usize = 4;

/// Số nơi tiêu tối đa trên biểu đồ.
pub const MAX_EXPENSE_NODES: usize = 6;

/// Chi một ngày.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct DailySpend {
    /// Số ngày kể từ 1970-01-01 (giờ Việt Nam).
    pub day: i64,
    pub expense: i64,
}

/// Phần trăm thay đổi từ `previous` sang `current`, làm tròn; `None` khi `previous` không dương.
pub fn percent_change(previous: i64, current: i64) -> Option<i64> {
    if previous <= 0 {
        return None;
    }
    let delta = i128::from(current - previous) * 100;
    let half = i128::from(previous) / 2;
    let rounded = if delta >= 0 {
        (delta + half) / i128::from(previous)
    } else {
        (delta - half) / i128::from(previous)
    };
    i64::try_from(rounded).ok()
}

/// Tỉ lệ tiết kiệm (%) giới hạn −100…100; `None` khi không có thu nhập.
pub fn savings_rate(income: i64, expense: i64) -> Option<i64> {
    if income <= 0 {
        return None;
    }
    let rate = i128::from(income - expense) * 100 / i128::from(income);
    Some(i64::try_from(rate).unwrap_or(0).clamp(-100, 100))
}

/// Số tháng đã trọn vẹn dùng để đánh giá sức khoẻ tài chính.
pub const HEALTH_MONTHS: usize = 3;

/// Tóm tắt từ chuỗi tháng (cũ nhất trước, tháng cuối là tháng đang chạy nên bị bỏ) và số dư hiện có.
/// Chỉ tính các tháng có chi, để người mới dùng không bị kéo thấp bởi tháng chưa có dữ liệu.
pub fn health_snapshot(months: &[MonthTotal], balance: i64) -> HealthSnapshot {
    let complete = months.split_last().map_or(&[][..], |(_, rest)| rest);
    let recent = &complete[complete.len().saturating_sub(HEALTH_MONTHS)..];
    let used: Vec<&MonthTotal> = recent.iter().filter(|m| m.expense > 0).collect();
    let count = i64::try_from(used.len()).unwrap_or(0);
    let income: i64 = used.iter().map(|m| m.income).sum();
    let expense: i64 = used.iter().map(|m| m.expense).sum();
    let avg = if count > 0 { expense / count } else { 0 };
    let runway = (avg > 0).then(|| {
        let tenths = i128::from(balance.max(0)) * 10 / i128::from(avg);
        i64::try_from(tenths).unwrap_or(i64::MAX)
    });
    HealthSnapshot {
        months_used: u32::try_from(count).unwrap_or(0),
        savings_rate: if count > 0 { savings_rate(income, expense) } else { None },
        avg_monthly_expense: avg,
        balance,
        runway_tenths: runway,
    }
}

/// Chuỗi ngày liên tiếp dài nhất không có chi, trong khoảng `[first, last]` (số ngày kể từ 1970-01-01).
pub fn longest_no_spend_streak(spend_days: &BTreeSet<i64>, first: i64, last: i64) -> i64 {
    let (mut best, mut run) = (0, 0);
    for day in first..=last {
        if spend_days.contains(&day) {
            run = 0;
        } else {
            run += 1;
            best = best.max(run);
        }
    }
    best
}

/// Ngày chi nhiều nhất; hoà thì lấy ngày gần hơn.
pub fn biggest_day(daily: &[DailySpend]) -> Option<DayAmount> {
    daily
        .iter()
        .filter(|d| d.expense > 0)
        .max_by_key(|d| (d.expense, d.day))
        .map(|d| DayAmount {
            date: Date::from_epoch_days(d.day).to_iso(),
            amount: d.expense,
        })
}

/// Thứ trong tuần chi nhiều nhất (cộng dồn các ngày cùng thứ); hoà thì lấy thứ đứng trước.
pub fn busiest_weekday(daily: &[DailySpend]) -> Option<WeekdayAmount> {
    let mut totals = [0_i64; 7];
    for d in daily {
        let idx = usize::try_from(Date::from_epoch_days(d.day).weekday()).unwrap_or(0);
        totals[idx] += d.expense;
    }
    let (weekday, amount) = totals
        .iter()
        .enumerate()
        .fold((0_usize, 0_i64), |best, (i, &t)| if t > best.1 { (i, t) } else { best });
    (amount > 0).then(|| WeekdayAmount {
        weekday: u32::try_from(weekday).unwrap_or(0),
        amount,
    })
}

/// Giữ `max` nhóm lớn nhất; phần còn lại gom thành một nhóm `None` (loại `Other`).
fn top_with_other(items: &[CategoryTotal], max: usize) -> Vec<(Option<i64>, i64, bool)> {
    let positive: Vec<&CategoryTotal> = items.iter().filter(|c| c.amount > 0).collect();
    if positive.len() <= max {
        return positive
            .iter()
            .map(|c| (c.category_id, c.amount, false))
            .collect();
    }
    let keep = max.saturating_sub(1);
    let mut out: Vec<_> = positive
        .iter()
        .take(keep)
        .map(|c| (c.category_id, c.amount, false))
        .collect();
    let rest: i64 = positive.iter().skip(keep).map(|c| c.amount).sum();
    out.push((None, rest, true));
    out
}

/// Dựng biểu đồ dòng chảy: nguồn thu → nút giữa → nơi tiêu, kèm phần còn lại hoặc phần chi vượt thu.
pub fn build_sankey(income: &[CategoryTotal], expense: &[CategoryTotal]) -> Sankey {
    let sources = top_with_other(income, MAX_INCOME_NODES);
    let spends = top_with_other(expense, MAX_EXPENSE_NODES);
    let income_total: i64 = sources.iter().map(|s| s.1).sum();
    let expense_total: i64 = spends.iter().map(|s| s.1).sum();
    if income_total == 0 && expense_total == 0 {
        return Sankey {
            nodes: Vec::new(),
            links: Vec::new(),
            total: 0,
        };
    }

    let mut nodes = Vec::new();
    let mut links = Vec::new();
    let index = |len: usize| u32::try_from(len).unwrap_or(u32::MAX);

    // Nút giữa luôn nằm sau các nguồn thu: biết trước chỉ số của nó
    let deficit = (expense_total - income_total).max(0);
    let savings = (income_total - expense_total).max(0);
    let total = income_total + deficit;
    let source_count = sources.len() + usize::from(deficit > 0);
    let total_index = index(source_count);

    for (category_id, amount, other) in &sources {
        links.push(SankeyLink {
            from: index(nodes.len()),
            to: total_index,
            amount: *amount,
        });
        nodes.push(SankeyNode {
            kind: if *other { SankeyNodeKind::Other } else { SankeyNodeKind::Income },
            category_id: *category_id,
            amount: *amount,
        });
    }
    if deficit > 0 {
        links.push(SankeyLink {
            from: index(nodes.len()),
            to: total_index,
            amount: deficit,
        });
        nodes.push(SankeyNode {
            kind: SankeyNodeKind::Deficit,
            category_id: None,
            amount: deficit,
        });
    }
    nodes.push(SankeyNode {
        kind: SankeyNodeKind::Total,
        category_id: None,
        amount: total,
    });
    for (category_id, amount, other) in &spends {
        links.push(SankeyLink {
            from: total_index,
            to: index(nodes.len()),
            amount: *amount,
        });
        nodes.push(SankeyNode {
            kind: if *other { SankeyNodeKind::Other } else { SankeyNodeKind::Expense },
            category_id: *category_id,
            amount: *amount,
        });
    }
    if savings > 0 {
        links.push(SankeyLink {
            from: total_index,
            to: index(nodes.len()),
            amount: savings,
        });
        nodes.push(SankeyNode {
            kind: SankeyNodeKind::Savings,
            category_id: None,
            amount: savings,
        });
    }
    Sankey { nodes, links, total }
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;

    fn month(m: u32, income: i64, expense: i64) -> MonthTotal {
        MonthTotal { year: 2026, month: m, income, expense }
    }

    #[test]
    fn health_ignores_running_month_and_empty_months() {
        // tháng 8 chưa có dữ liệu, tháng 11 đang chạy
        let months = [month(8, 0, 0), month(9, 20_000, 10_000), month(10, 20_000, 14_000), month(11, 5_000, 1_000)];
        let h = health_snapshot(&months, 36_000);
        assert_eq!(h.months_used, 2);
        assert_eq!(h.avg_monthly_expense, 12_000);
        assert_eq!(h.savings_rate, Some(40));
        assert_eq!(h.runway_tenths, Some(30));
    }

    #[test]
    fn health_without_history_has_no_runway() {
        let h = health_snapshot(&[month(11, 1_000, 500)], 10_000);
        assert_eq!((h.months_used, h.savings_rate, h.runway_tenths), (0, None, None));
        assert_eq!(health_snapshot(&[], 0).avg_monthly_expense, 0);
    }

    #[test]
    fn health_negative_balance_gives_zero_runway() {
        let h = health_snapshot(&[month(10, 100, 100), month(11, 0, 0)], -5_000);
        assert_eq!(h.runway_tenths, Some(0));
    }

    fn cat(id: i64, amount: i64) -> CategoryTotal {
        CategoryTotal {
            category_id: Some(id),
            amount,
            count: 1,
        }
    }

    fn day(y: i32, m: u32, d: u32) -> i64 {
        Date { year: y, month: m, day: d }.to_epoch_days()
    }

    #[test]
    fn percent_change_rounds_and_handles_no_baseline() {
        assert_eq!(percent_change(100, 150), Some(50));
        assert_eq!(percent_change(100, 50), Some(-50));
        assert_eq!(percent_change(300, 400), Some(33));
        assert_eq!(percent_change(300, 200), Some(-33));
        assert_eq!(percent_change(0, 10), None);
        assert_eq!(percent_change(-5, 10), None);
        assert_eq!(percent_change(100, 100), Some(0));
    }

    #[test]
    fn savings_rate_is_clamped_and_needs_income() {
        assert_eq!(savings_rate(1_000, 400), Some(60));
        assert_eq!(savings_rate(1_000, 1_000), Some(0));
        assert_eq!(savings_rate(1_000, 5_000), Some(-100));
        assert_eq!(savings_rate(0, 100), None);
        assert_eq!(savings_rate(1_000, 0), Some(100));
    }

    #[test]
    fn streak_counts_longest_run_without_spend() {
        let spend: BTreeSet<i64> = [1, 5, 6, 10].into_iter().collect();
        assert_eq!(longest_no_spend_streak(&spend, 1, 10), 3); // 2,3,4
        assert_eq!(longest_no_spend_streak(&spend, 5, 6), 0);
        assert_eq!(longest_no_spend_streak(&BTreeSet::new(), 1, 7), 7);
        assert_eq!(longest_no_spend_streak(&spend, 11, 10), 0); // khoảng rỗng
    }

    #[test]
    fn biggest_day_and_busiest_weekday() {
        // 2026-11-21 là Thứ Bảy (5), 2026-11-22 Chủ nhật (6), 2026-11-14 cũng Thứ Bảy
        let daily = [
            DailySpend { day: day(2026, 11, 21), expense: 300 },
            DailySpend { day: day(2026, 11, 22), expense: 500 },
            DailySpend { day: day(2026, 11, 14), expense: 400 },
        ];
        let big = biggest_day(&daily).unwrap();
        assert_eq!((big.date.as_str(), big.amount), ("2026-11-22", 500));
        let busy = busiest_weekday(&daily).unwrap();
        assert_eq!((busy.weekday, busy.amount), (5, 700));
        assert!(biggest_day(&[]).is_none());
        assert!(busiest_weekday(&[DailySpend { day: 1, expense: 0 }]).is_none());
    }

    #[test]
    fn sankey_balances_with_savings() {
        let s = build_sankey(&[cat(1, 1_000)], &[cat(2, 600), cat(3, 100)]);
        assert_eq!(s.total, 1_000);
        let kinds: Vec<_> = s.nodes.iter().map(|n| n.kind).collect();
        assert_eq!(
            kinds,
            [
                SankeyNodeKind::Income,
                SankeyNodeKind::Total,
                SankeyNodeKind::Expense,
                SankeyNodeKind::Expense,
                SankeyNodeKind::Savings
            ]
        );
        // Mọi nút giữa: vào = ra
        let total = 1_u32;
        let into: i64 = s.links.iter().filter(|l| l.to == total).map(|l| l.amount).sum();
        let out: i64 = s.links.iter().filter(|l| l.from == total).map(|l| l.amount).sum();
        assert_eq!((into, out), (1_000, 1_000));
        assert_eq!(s.nodes[4].amount, 300);
    }

    #[test]
    fn sankey_shows_deficit_when_spending_exceeds_income() {
        let s = build_sankey(&[cat(1, 500)], &[cat(2, 800)]);
        assert_eq!(s.total, 800);
        assert!(s.nodes.iter().any(|n| n.kind == SankeyNodeKind::Deficit && n.amount == 300));
        assert!(s.nodes.iter().all(|n| n.kind != SankeyNodeKind::Savings));
        let total_idx = s.nodes.iter().position(|n| n.kind == SankeyNodeKind::Total).unwrap();
        let into: i64 = s.links.iter().filter(|l| usize::try_from(l.to).unwrap() == total_idx).map(|l| l.amount).sum();
        assert_eq!(into, 800);
    }

    #[test]
    fn sankey_groups_small_categories_into_other() {
        let expense: Vec<_> = (1..=9).map(|i| cat(i, 100 - i)).collect();
        let s = build_sankey(&[cat(100, 5_000)], &expense);
        let spends: Vec<_> = s.nodes.iter().filter(|n| matches!(n.kind, SankeyNodeKind::Expense | SankeyNodeKind::Other)).collect();
        assert_eq!(spends.len(), MAX_EXPENSE_NODES);
        let other = spends.last().unwrap();
        assert_eq!(other.kind, SankeyNodeKind::Other);
        // 9 danh mục: giữ 5 lớn nhất, gom 4 còn lại
        let rest: i64 = (6..=9).map(|i| 100 - i).sum();
        assert_eq!(other.amount, rest);
    }

    #[test]
    fn sankey_is_empty_without_data_and_ignores_non_positive() {
        let s = build_sankey(&[], &[cat(1, 0)]);
        assert!(s.nodes.is_empty() && s.links.is_empty());
        assert_eq!(s.total, 0);
    }
}
