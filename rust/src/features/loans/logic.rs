//! Thuật toán lịch trả nợ.

use super::model::{DayCount, LoanInput, LoanMethod, LoanPeriod, LoanSchedule, RateStep};
use crate::core::{
    calendar::Date,
    error::{AppError, AppResult},
    money::MAX_AMOUNT,
};

/// Kỳ hạn tối đa (tháng): 50 năm.
pub const MAX_MONTHS: u32 = 600;

/// Lãi suất năm tối đa (%).
pub const MAX_RATE: f64 = 1_000.0;

fn invalid(what: &str) -> AppError {
    AppError::InvalidInput(what.to_owned())
}

fn check(input: &LoanInput) -> AppResult<Date> {
    if !(1..=MAX_AMOUNT).contains(&input.principal) {
        return Err(invalid("principal"));
    }
    let rate_ok = |r: f64| r.is_finite() && (0.0..=MAX_RATE).contains(&r);
    if !rate_ok(input.annual_rate)
        || input
            .rate_steps
            .iter()
            .any(|s| !rate_ok(s.annual_rate) || s.from_period == 0)
    {
        return Err(invalid("rate"));
    }
    if !(1..=MAX_MONTHS).contains(&input.months) || input.grace_months >= input.months {
        return Err(invalid("months"));
    }
    if !(0..=MAX_AMOUNT).contains(&input.monthly_fee) {
        return Err(invalid("fee"));
    }
    Date::parse_iso(&input.start_date).ok_or_else(|| invalid("start date"))
}

/// Lãi suất áp dụng cho kỳ `period`: bậc cuối có `from_period <= period`, không có thì lãi gốc.
fn rate_for(period: u32, base: f64, steps: &[RateStep]) -> f64 {
    steps
        .iter()
        .filter(|s| s.from_period <= period)
        .max_by_key(|s| s.from_period)
        .map_or(base, |s| s.annual_rate)
}

/// Lãi của một kỳ trên dư nợ `balance`.
fn interest_of(balance: f64, annual_rate: f64, day_count: DayCount, from: Date, to: Date) -> f64 {
    let rate = annual_rate / 100.0;
    match day_count {
        DayCount::Monthly => balance * rate / 12.0,
        DayCount::Actual365 => {
            let days = (to.to_epoch_days() - from.to_epoch_days()) as f64;
            balance * rate * days / 365.0
        }
    }
}

/// Số tiền trả đều mỗi kỳ (niên kim) cho dư nợ `balance` còn `remaining` kỳ với lãi kỳ `rate_per_period`.
fn annuity_payment(balance: f64, rate_per_period: f64, remaining: u32) -> f64 {
    let n = f64::from(remaining);
    if rate_per_period.abs() < f64::EPSILON {
        balance / n
    } else {
        balance * rate_per_period / (1.0 - (1.0 + rate_per_period).powf(-n))
    }
}

/// Dựng lịch trả nợ.
pub fn schedule(input: &LoanInput) -> AppResult<LoanSchedule> {
    let start = check(input)?;
    let total_periods = input.months;
    let grace = input.grace_months;
    let amortizing = total_periods - grace;

    let mut balance = input.principal;
    let mut periods = Vec::with_capacity(total_periods as usize);
    let mut prev = start;
    for k in 1..=total_periods {
        let due = start.add_months(i32::try_from(k).unwrap_or(i32::MAX));
        let annual = rate_for(k, input.annual_rate, &input.rate_steps);
        let interest_f = interest_of(balance as f64, annual, input.day_count, prev, due);
        let interest = interest_f.round() as i64;
        let in_grace = k <= grace;
        let last = k == total_periods;

        let principal_part = if last {
            balance // kỳ cuối trả hết, bù mọi sai số làm tròn
        } else if in_grace {
            0
        } else {
            let remaining = total_periods - k + 1;
            let wanted = match input.method {
                LoanMethod::Annuity => {
                    // Niên kim: tổng gốc + lãi đều; gốc = tổng − lãi, tính lại theo dư nợ và lãi suất hiện tại
                    let monthly_rate = match input.day_count {
                        DayCount::Monthly => annual / 100.0 / 12.0,
                        DayCount::Actual365 => interest_f / (balance as f64).max(1.0),
                    };
                    (annuity_payment(balance as f64, monthly_rate, remaining) - interest_f).round()
                        as i64
                }
                LoanMethod::EqualPrincipal => {
                    (input.principal as f64 / f64::from(amortizing)).round() as i64
                }
                LoanMethod::Flat => (input.principal as f64 / f64::from(amortizing)).round() as i64,
                LoanMethod::InterestOnly => 0,
            };
            wanted.clamp(0, balance)
        };

        // Lãi phẳng luôn tính trên gốc ban đầu
        let interest = if input.method == LoanMethod::Flat {
            (input.principal as f64 * annual / 100.0 / 12.0).round() as i64
        } else {
            interest
        };

        balance -= principal_part;
        periods.push(LoanPeriod {
            period: k,
            due_date: due.to_iso(),
            principal: principal_part,
            interest,
            fee: input.monthly_fee,
            total: principal_part + interest + input.monthly_fee,
            balance,
        });
        prev = due;
    }

    let total_interest = periods.iter().map(|p| p.interest).sum();
    let total_fee = periods.iter().map(|p| p.fee).sum();
    let total_paid = periods.iter().map(|p| p.total).sum();
    Ok(LoanSchedule {
        periods,
        total_interest,
        total_fee,
        total_paid,
    })
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;

    fn input(method: LoanMethod) -> LoanInput {
        LoanInput {
            principal: 100_000_000,
            annual_rate: 12.0,
            months: 12,
            method,
            day_count: DayCount::Monthly,
            start_date: "2026-01-15".into(),
            grace_months: 0,
            monthly_fee: 0,
            rate_steps: vec![],
        }
    }

    fn principal_sum(s: &LoanSchedule) -> i64 {
        s.periods.iter().map(|p| p.principal).sum()
    }

    #[test]
    fn annuity_matches_known_payment_and_clears_balance() {
        let s = schedule(&input(LoanMethod::Annuity)).unwrap();
        assert_eq!(s.periods.len(), 12);
        // 100tr, 12%/năm, 12 tháng: trả ~8.884.879 mỗi kỳ
        let first = &s.periods[0];
        assert_eq!(first.interest, 1_000_000);
        assert!((first.total - 8_884_879).abs() <= 2, "{}", first.total);
        assert_eq!(principal_sum(&s), 100_000_000);
        assert_eq!(s.periods.last().unwrap().balance, 0);
        // tổng lãi ~6.618.548
        assert!(
            (s.total_interest - 6_618_548).abs() <= 20,
            "{}",
            s.total_interest
        );
        // lãi giảm dần, gốc tăng dần
        assert!(s.periods.windows(2).all(|w| w[1].interest <= w[0].interest));
        assert!(
            s.periods
                .windows(2)
                .all(|w| w[1].principal >= w[0].principal - 1)
        );
    }

    #[test]
    fn equal_principal_has_constant_principal_and_falling_interest() {
        let s = schedule(&input(LoanMethod::EqualPrincipal)).unwrap();
        assert_eq!(s.periods[0].principal, 8_333_333);
        assert_eq!(s.periods[0].interest, 1_000_000);
        assert_eq!(s.periods[1].interest, 916_667); // lãi trên dư nợ 91.666.667
        assert_eq!(principal_sum(&s), 100_000_000);
        // tổng lãi = P * r * (n+1) / 2 = 6.500.000
        assert!(
            (s.total_interest - 6_500_000).abs() <= 12,
            "{}",
            s.total_interest
        );
    }

    #[test]
    fn flat_interest_is_charged_on_original_principal() {
        let s = schedule(&input(LoanMethod::Flat)).unwrap();
        assert!(s.periods.iter().all(|p| p.interest == 1_000_000));
        assert_eq!(s.total_interest, 12_000_000);
        assert_eq!(principal_sum(&s), 100_000_000);
    }

    #[test]
    fn interest_only_repays_principal_at_the_end() {
        let s = schedule(&input(LoanMethod::InterestOnly)).unwrap();
        assert!(
            s.periods[..11]
                .iter()
                .all(|p| p.principal == 0 && p.interest == 1_000_000)
        );
        assert_eq!(s.periods[11].principal, 100_000_000);
        assert_eq!(s.periods[11].balance, 0);
    }

    #[test]
    fn grace_months_pay_interest_only_then_amortize() {
        let mut i = input(LoanMethod::EqualPrincipal);
        i.grace_months = 2;
        let s = schedule(&i).unwrap();
        assert!(s.periods[..2].iter().all(|p| p.principal == 0));
        assert_eq!(s.periods[2].principal, 10_000_000); // 100tr / 10 kỳ
        assert_eq!(principal_sum(&s), 100_000_000);
        assert_eq!(s.periods[0].interest, 1_000_000);
    }

    #[test]
    fn monthly_fee_is_added_to_every_period() {
        let mut i = input(LoanMethod::Flat);
        i.monthly_fee = 50_000;
        let s = schedule(&i).unwrap();
        assert!(
            s.periods
                .iter()
                .all(|p| p.fee == 50_000 && p.total == p.principal + p.interest + 50_000)
        );
        assert_eq!(s.total_fee, 600_000);
        assert_eq!(s.total_paid, 100_000_000 + 12_000_000 + 600_000);
    }

    #[test]
    fn rate_steps_change_the_rate_from_given_period() {
        let mut i = input(LoanMethod::EqualPrincipal);
        i.annual_rate = 6.0;
        i.rate_steps = vec![RateStep {
            from_period: 7,
            annual_rate: 12.0,
        }];
        let s = schedule(&i).unwrap();
        // kỳ 6: lãi 6% trên 100tr − 5 kỳ gốc (~58,3tr)
        assert!(s.periods[5].interest < s.periods[6].interest);
        assert_eq!(principal_sum(&s), 100_000_000);
        assert_eq!(s.periods.last().unwrap().balance, 0);
    }

    #[test]
    fn due_dates_clamp_to_month_end() {
        let mut i = input(LoanMethod::Flat);
        i.start_date = "2026-01-31".into();
        i.months = 3;
        let s = schedule(&i).unwrap();
        let dates: Vec<_> = s.periods.iter().map(|p| p.due_date.as_str()).collect();
        assert_eq!(dates, ["2026-02-28", "2026-03-31", "2026-04-30"]);
    }

    #[test]
    fn actual_365_uses_real_days_between_dues() {
        let mut i = input(LoanMethod::InterestOnly);
        i.day_count = DayCount::Actual365;
        i.months = 2;
        let s = schedule(&i).unwrap();
        // 15/1 → 15/2 là 31 ngày: 100tr * 12% * 31/365 = 1.019.178
        assert_eq!(s.periods[0].interest, 1_019_178);
        // 15/2 → 15/3 là 28 ngày
        assert_eq!(s.periods[1].interest, 920_548);
    }

    #[test]
    fn zero_rate_loans_split_principal_evenly() {
        let mut i = input(LoanMethod::Annuity);
        i.annual_rate = 0.0;
        let s = schedule(&i).unwrap();
        assert_eq!(s.total_interest, 0);
        assert_eq!(principal_sum(&s), 100_000_000);
        assert!(
            s.periods
                .iter()
                .all(|p| (p.principal - 8_333_333).abs() <= 4)
        );
    }

    #[test]
    fn rejects_bad_input() {
        let bad = |f: &dyn Fn(&mut LoanInput)| {
            let mut i = input(LoanMethod::Annuity);
            f(&mut i);
            schedule(&i).unwrap_err().code()
        };
        assert_eq!(bad(&|i| i.principal = 0), "invalid_input");
        assert_eq!(bad(&|i| i.annual_rate = -1.0), "invalid_input");
        assert_eq!(bad(&|i| i.annual_rate = f64::NAN), "invalid_input");
        assert_eq!(bad(&|i| i.months = 0), "invalid_input");
        assert_eq!(bad(&|i| i.months = MAX_MONTHS + 1), "invalid_input");
        assert_eq!(bad(&|i| i.grace_months = 12), "invalid_input");
        assert_eq!(
            bad(&|i| i.start_date = "2026-02-30".into()),
            "invalid_input"
        );
        assert_eq!(bad(&|i| i.monthly_fee = -1), "invalid_input");
    }

    #[test]
    fn every_method_always_ends_with_zero_balance() {
        for method in [
            LoanMethod::Annuity,
            LoanMethod::EqualPrincipal,
            LoanMethod::Flat,
            LoanMethod::InterestOnly,
        ] {
            for months in [1u32, 2, 7, 36, 240] {
                let mut i = input(method);
                i.months = months;
                i.principal = 123_456_789;
                let s = schedule(&i).unwrap();
                assert_eq!(s.periods.last().unwrap().balance, 0, "{method:?} {months}");
                assert_eq!(principal_sum(&s), 123_456_789, "{method:?} {months}");
            }
        }
    }
}
