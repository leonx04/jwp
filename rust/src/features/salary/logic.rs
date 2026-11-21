//! Thuế, bảo hiểm và mô phỏng tăng lương.
//!
//! CHỈ ƯỚC TÍNH, cho người làm công ăn lương:
//! - Bảo hiểm người lao động: BHXH 8% + BHYT 1,5% + BHTN 1% (tổng 10,5%), có trần mức lương đóng.
//! - Thuế TNCN: thu nhập tính thuế = lương gộp − bảo hiểm − giảm trừ bản thân − giảm trừ người phụ thuộc,
//!   rồi tính luỹ tiến 5 bậc (Luật 109/2025/QH15, hiệu lực từ 1/7/2026).
//! - Giảm trừ gia cảnh theo Nghị quyết 110/2025/UBTVQH15: 15,5 triệu / người nộp thuế, 6,2 triệu / người phụ thuộc.
//!
//! Hằng số gom ở đầu file để cập nhật khi quy định đổi.

use super::model::{GoalEta, GoalNeed, NetBreakdown, Projection, ProjectionInput, ProjectionMonth};
use crate::core::{
    calendar::Date,
    error::{AppError, AppResult},
    money::MAX_AMOUNT,
};

/// Lương cơ sở dùng tính trần BHXH / BHYT (đồng).
const BASE_SALARY: i64 = 2_340_000;
/// Lương tối thiểu vùng I dùng tính trần BHTN (đồng).
const REGION_MIN_WAGE: i64 = 5_310_000;
/// Trần = 20 lần mức tham chiếu.
const CAP_MULTIPLIER: i64 = 20;
const RATE_BHXH: f64 = 0.08;
const RATE_BHYT: f64 = 0.015;
const RATE_BHTN: f64 = 0.01;
const SELF_DEDUCTION: i64 = 15_500_000;
const DEPENDENT_DEDUCTION: i64 = 6_200_000;
/// Bậc thuế theo thu nhập tính thuế THÁNG: (giới hạn trên, thuế suất); bậc cuối không giới hạn.
const BRACKETS: [(i64, f64); 5] = [
    (10_000_000, 0.05),
    (30_000_000, 0.10),
    (60_000_000, 0.20),
    (100_000_000, 0.30),
    (i64::MAX, 0.35),
];

/// Số người phụ thuộc tối đa chấp nhận.
const MAX_DEPENDENTS: i64 = 20;

/// Quỹ đạt mục tiêu quá ngần này tháng thì coi là không bao giờ.
const MAX_GOAL_MONTHS: u32 = 120;

/// Số tháng mô phỏng tối đa.
pub const MAX_PROJECTION_MONTHS: u32 = 120;

fn invalid(what: &str) -> AppError {
    AppError::InvalidInput(what.to_owned())
}

/// Thuế luỹ tiến từng phần trên thu nhập tính thuế tháng.
pub fn progressive_tax(taxable: i64) -> i64 {
    let mut tax = 0.0;
    let mut lower = 0;
    for (upper, rate) in BRACKETS {
        if taxable <= lower {
            break;
        }
        tax += (taxable.min(upper) - lower) as f64 * rate;
        lower = upper;
    }
    tax.round() as i64
}

/// Lương gộp → thực nhận.
pub fn gross_to_net(gross: i64, dependents: i64) -> NetBreakdown {
    let g = gross.max(0);
    let social_base = g.min(BASE_SALARY * CAP_MULTIPLIER);
    let unemployment_base = g.min(REGION_MIN_WAGE * CAP_MULTIPLIER);
    let bhxh = (social_base as f64 * RATE_BHXH).round() as i64;
    let bhyt = (social_base as f64 * RATE_BHYT).round() as i64;
    let bhtn = (unemployment_base as f64 * RATE_BHTN).round() as i64;
    let insurance = bhxh + bhyt + bhtn;
    let taxable = (g
        - insurance
        - SELF_DEDUCTION
        - dependents.clamp(0, MAX_DEPENDENTS) * DEPENDENT_DEDUCTION)
        .max(0);
    let pit = progressive_tax(taxable);
    NetBreakdown {
        gross: g,
        bhxh,
        bhyt,
        bhtn,
        insurance,
        taxable,
        pit,
        net: g - insurance - pit,
    }
}

/// Lương gộp cần có để thực nhận `net` (tìm nhị phân vì thực nhận tăng đơn điệu theo lương gộp).
pub fn net_to_gross(net: i64, dependents: i64) -> AppResult<NetBreakdown> {
    if !(0..=MAX_AMOUNT).contains(&net) {
        return Err(invalid("net salary"));
    }
    let target = net;
    if target == 0 {
        return Ok(gross_to_net(0, dependents));
    }
    // Bất biến: thực nhận ở `lo` < mục tiêu <= thực nhận ở `hi` (lo = 0 luôn thoả với mục tiêu dương)
    let mut lo = 0;
    let mut hi = target * 2 + 1_000_000;
    while gross_to_net(hi, dependents).net < target {
        hi = hi.saturating_mul(2);
        if hi >= i64::MAX / 4 {
            return Err(invalid("net salary"));
        }
    }
    while hi - lo > 1 {
        let mid = lo + (hi - lo) / 2;
        if gross_to_net(mid, dependents).net < target {
            lo = mid;
        } else {
            hi = mid;
        }
    }
    Ok(gross_to_net(hi, dependents))
}

/// `YYYY-MM` của một ngày.
fn month_key(date: Date) -> String {
    format!("{:04}-{:02}", date.year, date.month)
}

/// Số tháng từ `a` đến `b` (đều là mùng 1 của tháng).
fn months_between(a: Date, b: Date) -> i32 {
    (b.year - a.year) * 12
        + (i32::try_from(b.month).unwrap_or(1) - i32::try_from(a.month).unwrap_or(1))
}

/// Bao nhiêu tháng để cộng dồn đủ `remaining`; tháng ngoài khoảng mô phỏng lấy theo tháng cuối.
fn months_until(remaining: i64, surplus_at: impl Fn(usize) -> i64) -> Option<u32> {
    if remaining <= 0 {
        return Some(0);
    }
    let mut saved = 0i64;
    for i in 0..MAX_GOAL_MONTHS {
        saved = saved.saturating_add(surplus_at(i as usize).max(0));
        if saved >= remaining {
            return Some(i + 1);
        }
    }
    None
}

/// Mô phỏng thu / chi / tiền dư từng tháng khi lương đổi, so với giữ nguyên.
pub fn project(input: &ProjectionInput) -> AppResult<Projection> {
    let today = Date::parse_iso(&input.today).ok_or_else(|| invalid("today"))?;
    let effective =
        Date::parse_iso(&input.effective_from).ok_or_else(|| invalid("effective date"))?;
    if !(1..=MAX_PROJECTION_MONTHS).contains(&input.months) {
        return Err(invalid("months"));
    }
    for v in [
        input.current_income,
        input.new_income,
        input.current_expense,
    ] {
        if !(0..=MAX_AMOUNT).contains(&v) {
            return Err(invalid("amount"));
        }
    }
    let ok = |x: f64| x.is_finite() && (-100.0..=1000.0).contains(&x);
    if !ok(input.yearly_raise_pct)
        || !ok(input.yearly_inflation_pct)
        || !input.extra_spend_ratio.is_finite()
    {
        return Err(invalid("percent"));
    }

    let growth = 1.0 + input.yearly_raise_pct / 100.0;
    let inflation = 1.0 + input.yearly_inflation_pct / 100.0;
    let ratio = input.extra_spend_ratio.clamp(0.0, 1.0);
    let effective_first = effective.first_of_month();
    let effective_key = month_key(effective);
    let first_of_month = today.first_of_month();

    let mut rows: Vec<ProjectionMonth> = Vec::with_capacity(input.months as usize);
    let (mut base_saved, mut saved) = (0i64, 0i64);
    for i in 0..input.months {
        let month = first_of_month.add_months(i32::try_from(i).unwrap_or(0));
        let key = month_key(month);
        let year_index = i32::try_from(i / 12).unwrap_or(0);
        let base_expense =
            (input.current_expense as f64 * inflation.powi(year_index)).round() as i64;
        let base_income = input.current_income;
        let income = if key < effective_key {
            base_income
        } else {
            let years_after = months_between(effective_first, month) / 12;
            (input.new_income as f64 * growth.powi(years_after)).round() as i64
        };
        let extra_income = (income - base_income).max(0);
        let expense = base_expense + (extra_income as f64 * ratio).round() as i64;
        let base_surplus = base_income - base_expense;
        let surplus = income - expense;
        base_saved += base_surplus;
        saved += surplus;
        rows.push(ProjectionMonth {
            month: key,
            base_income,
            income,
            base_expense,
            expense,
            base_surplus,
            surplus,
            base_saved,
            saved,
        });
    }

    let last = rows.last().cloned().ok_or_else(|| invalid("months"))?;
    let first_raised = rows
        .iter()
        .find(|r| r.month >= effective_key)
        .unwrap_or(&last);
    let at = |i: usize| &rows[i.min(rows.len() - 1)];
    let goals: Vec<GoalEta> = input
        .goals
        .iter()
        .filter(|g: &&GoalNeed| g.remaining > 0)
        .map(|g| {
            let base_months = months_until(g.remaining, |i| at(i).base_surplus);
            let months = months_until(g.remaining, |i| at(i).surplus);
            GoalEta {
                id: g.id,
                name: g.name.clone(),
                remaining: g.remaining,
                base_months,
                months,
                months_earlier: base_months
                    .zip(months)
                    .map(|(b, m)| i64::from(b) - i64::from(m)),
            }
        })
        .collect();

    Ok(Projection {
        monthly_raise: (input.new_income - input.current_income).max(0),
        extra_surplus_per_month: first_raised.surplus - first_raised.base_surplus,
        total_extra_saved: last.saved - last.base_saved,
        base_saving_rate: if last.base_income > 0 {
            last.base_surplus as f64 / last.base_income as f64
        } else {
            0.0
        },
        saving_rate: if last.income > 0 {
            last.surplus as f64 / last.income as f64
        } else {
            0.0
        },
        goals,
        months: rows,
    })
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;

    fn base() -> ProjectionInput {
        ProjectionInput {
            today: "2026-10-16".into(),
            current_income: 15_000_000,
            new_income: 18_000_000,
            effective_from: "2026-12-01".into(),
            current_expense: 10_000_000,
            extra_spend_ratio: 0.3,
            yearly_raise_pct: 0.0,
            yearly_inflation_pct: 0.0,
            months: 12,
            goals: vec![],
        }
    }

    #[test]
    fn no_tax_below_deduction() {
        // 15tr: bảo hiểm 10,5% = 1.575.000; 15tr − 1,575tr − 15,5tr < 0 → không chịu thuế
        let n = gross_to_net(15_000_000, 0);
        assert_eq!((n.bhxh, n.bhyt, n.bhtn), (1_200_000, 225_000, 150_000));
        assert_eq!((n.insurance, n.taxable, n.pit), (1_575_000, 0, 0));
        assert_eq!(n.net, 13_425_000);
    }

    #[test]
    fn progressive_brackets_apply_marginally() {
        assert_eq!(progressive_tax(0), 0);
        assert_eq!(progressive_tax(10_000_000), 500_000);
        assert_eq!(progressive_tax(20_000_000), 500_000 + 1_000_000);
        assert_eq!(progressive_tax(30_000_000), 500_000 + 2_000_000);
        assert_eq!(progressive_tax(50_000_000), 500_000 + 2_000_000 + 4_000_000);
        // bậc cao nhất 35%
        assert_eq!(
            progressive_tax(110_000_000),
            500_000 + 2_000_000 + 6_000_000 + 12_000_000 + 3_500_000
        );
    }

    #[test]
    fn high_salary_pays_tax_and_dependents_reduce_it() {
        let alone = gross_to_net(50_000_000, 0);
        let with_kids = gross_to_net(50_000_000, 2);
        assert!(alone.pit > 0);
        assert!(with_kids.pit < alone.pit);
        assert_eq!(alone.net + alone.insurance + alone.pit, 50_000_000);
        assert_eq!(alone.taxable, 50_000_000 - alone.insurance - SELF_DEDUCTION);
    }

    #[test]
    fn insurance_is_capped_for_very_high_salaries() {
        let a = gross_to_net(200_000_000, 0);
        let b = gross_to_net(300_000_000, 0);
        assert_eq!((a.bhxh, a.bhyt), (b.bhxh, b.bhyt)); // chạm trần 20 × lương cơ sở
        assert_eq!(a.bhxh, (2_340_000.0 * 20.0 * 0.08_f64).round() as i64);
    }

    #[test]
    fn net_to_gross_inverts_gross_to_net() {
        for (net, dependents) in [(10_000_000, 0), (30_000_000, 1), (80_000_000, 2)] {
            let g = net_to_gross(net, dependents).unwrap();
            assert!(g.net >= net && g.net - net <= 1, "{net}: {}", g.net);
            // thấp hơn 1 đồng thì không đủ
            assert!(gross_to_net(g.gross - 1, dependents).net < net);
        }
        assert_eq!(net_to_gross(0, 0).unwrap().gross, 0);
        assert!(net_to_gross(-1, 0).is_err());
        assert!(net_to_gross(MAX_AMOUNT + 1, 0).is_err());
    }

    #[test]
    fn negative_inputs_are_clamped() {
        let n = gross_to_net(-5, -3);
        assert_eq!((n.gross, n.net, n.pit), (0, 0, 0));
    }

    #[test]
    fn projection_switches_to_new_income_from_effective_month() {
        let p = project(&base()).unwrap();
        assert_eq!(p.months.len(), 12);
        assert_eq!(
            (
                p.months[0].month.as_str(),
                p.months[0].income,
                p.months[0].surplus
            ),
            ("2026-10", 15_000_000, 5_000_000)
        );
        assert_eq!(p.months[1].income, 15_000_000); // tháng 11
        assert_eq!(p.months[2].income, 18_000_000); // tháng 12
    }

    #[test]
    fn extra_income_is_split_by_spend_ratio() {
        let p = project(&base()).unwrap();
        assert_eq!(p.monthly_raise, 3_000_000);
        assert_eq!(p.extra_surplus_per_month, 2_100_000); // tăng 3tr, chi thêm 30%
        assert_eq!(p.total_extra_saved, 21_000_000); // 10 tháng × 2,1tr
    }

    #[test]
    fn saving_rate_improves_with_raise_and_spending_all_saves_nothing() {
        let p = project(&base()).unwrap();
        assert!((p.base_saving_rate - 5.0 / 15.0).abs() < 1e-9);
        assert!((p.saving_rate - 7.1 / 18.0).abs() < 1e-9);
        let mut spend_all = base();
        spend_all.extra_spend_ratio = 1.0;
        let q = project(&spend_all).unwrap();
        assert_eq!((q.extra_surplus_per_month, q.total_extra_saved), (0, 0));
    }

    #[test]
    fn yearly_raise_applies_after_a_full_year() {
        let mut i = base();
        i.months = 24;
        i.yearly_raise_pct = 10.0;
        let p = project(&i).unwrap();
        assert_eq!(p.months[13].income, 18_000_000); // 11/2027: chưa đủ một năm
        assert_eq!(p.months[14].income, 19_800_000); // 12/2027: +10%
    }

    #[test]
    fn inflation_raises_expenses_in_both_scenarios() {
        let mut i = base();
        i.months = 14;
        i.yearly_inflation_pct = 10.0;
        let p = project(&i).unwrap();
        assert_eq!(p.months[12].base_expense, 11_000_000);
        assert!(p.months[12].expense > p.months[12].base_expense);
    }

    #[test]
    fn goals_are_reached_sooner_with_a_raise() {
        let mut i = base();
        i.goals = vec![
            GoalNeed {
                id: 1,
                name: "Laptop".into(),
                remaining: 60_000_000,
            },
            GoalNeed {
                id: 2,
                name: "Xong".into(),
                remaining: 0,
            },
        ];
        let p = project(&i).unwrap();
        assert_eq!(p.goals.len(), 1); // bỏ quỹ đã đủ
        let g = &p.goals[0];
        assert_eq!(g.base_months, Some(12)); // 5tr/tháng
        assert!(g.months.unwrap() < 12);
        assert_eq!(
            g.months_earlier,
            Some(i64::from(g.base_months.unwrap()) - i64::from(g.months.unwrap()))
        );
    }

    #[test]
    fn goal_never_reached_without_surplus() {
        let mut i = base();
        i.current_expense = 20_000_000; // chi vượt thu
        i.new_income = 15_000_000;
        i.goals = vec![GoalNeed {
            id: 1,
            name: "X".into(),
            remaining: 1_000,
        }];
        let p = project(&i).unwrap();
        assert_eq!(
            (
                p.goals[0].base_months,
                p.goals[0].months,
                p.goals[0].months_earlier
            ),
            (None, None, None)
        );
    }

    #[test]
    fn rejects_bad_input() {
        let bad = |f: &dyn Fn(&mut ProjectionInput)| {
            let mut i = base();
            f(&mut i);
            project(&i).unwrap_err().code()
        };
        assert_eq!(bad(&|i| i.today = "x".into()), "invalid_input");
        assert_eq!(
            bad(&|i| i.effective_from = "2026-13-01".into()),
            "invalid_input"
        );
        assert_eq!(bad(&|i| i.months = 0), "invalid_input");
        assert_eq!(
            bad(&|i| i.months = MAX_PROJECTION_MONTHS + 1),
            "invalid_input"
        );
        assert_eq!(bad(&|i| i.current_income = -1), "invalid_input");
        assert_eq!(bad(&|i| i.yearly_raise_pct = f64::NAN), "invalid_input");
    }
}
