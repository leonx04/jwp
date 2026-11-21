//! Thuật toán sinh kỳ đến hạn.

use super::model::{EndType, Frequency, RecurrenceRule};
use crate::core::{
    calendar::{Date, days_in_month},
    weekend,
};

/// Giới hạn an toàn: tránh vòng lặp vô tận khi quy tắc lỗi.
const MAX_ITERATIONS: usize = 20_000;

/// Số ngày trong tuần được xét thêm sau `to` vì quy tắc cuối tuần có thể kéo ngày về trước.
const WEEKEND_LOOKAHEAD_DAYS: i64 = 7;

fn to_i32(value: i64) -> i32 {
    i32::try_from(value).unwrap_or(i32::MAX)
}

/// Dòng ngày "gốc" (chưa áp quy tắc cuối tuần), tăng dần.
fn raw_dates(rule: &RecurrenceRule) -> Box<dyn Iterator<Item = Date>> {
    let interval = i64::from(rule.interval.max(1));
    let start = rule.start;
    match rule.frequency {
        Frequency::Once => Box::new(std::iter::once(start)),
        Frequency::Daily => Box::new((0i64..).map(move |k| start.add_days(k * interval))),
        Frequency::Weekly => {
            let mut days: Vec<u32> = if rule.weekdays.is_empty() {
                vec![start.weekday() + 1]
            } else {
                rule.weekdays.clone()
            };
            days.retain(|d| (1..=7).contains(d));
            days.sort_unstable();
            days.dedup();
            let first_week = start.add_days(-i64::from(start.weekday()));
            Box::new((0i64..).flat_map(move |w| {
                let week_start = first_week.add_days(w * interval * 7);
                days.clone()
                    .into_iter()
                    .map(move |d| week_start.add_days(i64::from(d) - 1))
                    .filter(move |date| *date >= start)
            }))
        }
        Frequency::Monthly => {
            let anchor = rule.month_day.unwrap_or(to_i32(i64::from(start.day)));
            let first = start.first_of_month();
            Box::new(
                (0i64..)
                    .map(move |k| {
                        let month_first = first.add_months(to_i32(k * interval));
                        let dim = days_in_month(month_first.year, month_first.month);
                        let day = if anchor == -1 {
                            dim
                        } else {
                            u32::try_from(anchor).unwrap_or(1).clamp(1, dim)
                        };
                        Date::clamped(month_first.year, month_first.month, day)
                    })
                    .filter(move |date| *date >= start),
            )
        }
        Frequency::Yearly => Box::new((0i64..).map(move |k| {
            Date::clamped(start.year + to_i32(k * interval), start.month, start.day)
        })),
    }
}

/// Các kỳ trong `[from, to]` (gồm hai đầu), đã áp quy tắc cuối tuần và điều kiện kết thúc.
/// Điều kiện kết thúc tính theo ngày gốc; số lần (`Count`) đếm từ kỳ đầu tiên.
pub fn generate(rule: &RecurrenceRule, from: Date, to: Date) -> Vec<Date> {
    let mut result = Vec::new();
    for (index, raw) in raw_dates(rule).enumerate() {
        if index >= MAX_ITERATIONS {
            break;
        }
        if rule.end_type == EndType::Count && index >= rule.end_count.unwrap_or(0) as usize {
            break;
        }
        if rule.end_type == EndType::Until && rule.end_date.is_some_and(|end| raw > end) {
            break;
        }
        let date = weekend::apply(raw, rule.weekend_rule);
        if raw > to && date > to {
            if raw > to.add_days(WEEKEND_LOOKAHEAD_DAYS) {
                break;
            }
            continue;
        }
        if date >= from && date <= to {
            result.push(date);
        }
    }
    result
}

/// Kỳ đầu tiên không sớm hơn `from`, tìm trong `horizon_days` ngày tới.
pub fn next(rule: &RecurrenceRule, from: Date, horizon_days: i64) -> Option<Date> {
    generate(rule, from, from.add_days(horizon_days))
        .into_iter()
        .next()
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::core::weekend::WeekendRule;

    fn d(y: i32, m: u32, day: u32) -> Date {
        Date {
            year: y,
            month: m,
            day,
        }
    }

    fn rule(frequency: Frequency, start: Date) -> RecurrenceRule {
        RecurrenceRule {
            start,
            frequency,
            interval: 1,
            weekdays: vec![],
            month_day: None,
            weekend_rule: WeekendRule::None,
            end_type: EndType::Never,
            end_date: None,
            end_count: None,
        }
    }

    #[test]
    fn once_yields_only_start() {
        let r = rule(Frequency::Once, d(2026, 11, 5));
        assert_eq!(
            generate(&r, d(2026, 1, 1), d(2027, 1, 1)),
            vec![d(2026, 11, 5)]
        );
        assert!(generate(&r, d(2026, 11, 6), d(2027, 1, 1)).is_empty());
    }

    #[test]
    fn daily_with_interval() {
        let mut r = rule(Frequency::Daily, d(2026, 11, 1));
        r.interval = 3;
        let got = generate(&r, d(2026, 11, 1), d(2026, 11, 10));
        assert_eq!(
            got,
            vec![
                d(2026, 11, 1),
                d(2026, 11, 4),
                d(2026, 11, 7),
                d(2026, 11, 10)
            ]
        );
    }

    #[test]
    fn weekly_on_chosen_weekdays() {
        // 2026-11-02 là Thứ Hai; lặp Thứ Hai và Thứ Sáu
        let mut r = rule(Frequency::Weekly, d(2026, 11, 2));
        r.weekdays = vec![5, 1];
        let got = generate(&r, d(2026, 11, 1), d(2026, 11, 16));
        assert_eq!(
            got,
            vec![
                d(2026, 11, 2),
                d(2026, 11, 6),
                d(2026, 11, 9),
                d(2026, 11, 13),
                d(2026, 11, 16)
            ]
        );
    }

    #[test]
    fn weekly_defaults_to_weekday_of_start_and_skips_dates_before_start() {
        // bắt đầu Thứ Tư 4/11, chọn Thứ Hai và Thứ Tư: Thứ Hai 2/11 nằm trước ngày bắt đầu nên bỏ
        let mut r = rule(Frequency::Weekly, d(2026, 11, 4));
        r.weekdays = vec![1, 3];
        let got = generate(&r, d(2026, 11, 1), d(2026, 11, 11));
        assert_eq!(got, vec![d(2026, 11, 4), d(2026, 11, 9), d(2026, 11, 11)]);
        let plain = rule(Frequency::Weekly, d(2026, 11, 4));
        assert_eq!(
            generate(&plain, d(2026, 11, 1), d(2026, 11, 19)),
            vec![d(2026, 11, 4), d(2026, 11, 11), d(2026, 11, 18)]
        );
    }

    #[test]
    fn weekly_every_two_weeks() {
        let mut r = rule(Frequency::Weekly, d(2026, 11, 2));
        r.interval = 2;
        let got = generate(&r, d(2026, 11, 1), d(2026, 12, 1));
        assert_eq!(got, vec![d(2026, 11, 2), d(2026, 11, 16), d(2026, 11, 30)]);
    }

    #[test]
    fn monthly_clamps_short_months_and_keeps_anchor() {
        let r = rule(Frequency::Monthly, d(2026, 1, 31));
        let got = generate(&r, d(2026, 1, 1), d(2026, 5, 31));
        assert_eq!(
            got,
            vec![
                d(2026, 1, 31),
                d(2026, 2, 28),
                d(2026, 3, 31),
                d(2026, 4, 30),
                d(2026, 5, 31)
            ]
        );
    }

    #[test]
    fn monthly_last_day_and_explicit_day() {
        let mut last = rule(Frequency::Monthly, d(2026, 1, 15));
        last.month_day = Some(-1);
        let got = generate(&last, d(2026, 1, 1), d(2026, 3, 31));
        assert_eq!(got, vec![d(2026, 1, 31), d(2026, 2, 28), d(2026, 3, 31)]);

        let mut day20 = rule(Frequency::Monthly, d(2026, 1, 5));
        day20.month_day = Some(20);
        let got = generate(&day20, d(2026, 1, 1), d(2026, 3, 31));
        assert_eq!(got, vec![d(2026, 1, 20), d(2026, 2, 20), d(2026, 3, 20)]);
    }

    #[test]
    fn monthly_start_after_anchor_skips_first_month() {
        let mut r = rule(Frequency::Monthly, d(2026, 1, 25));
        r.month_day = Some(10);
        let got = generate(&r, d(2026, 1, 1), d(2026, 3, 31));
        assert_eq!(got, vec![d(2026, 2, 10), d(2026, 3, 10)]);
    }

    #[test]
    fn yearly_handles_leap_day() {
        let r = rule(Frequency::Yearly, d(2024, 2, 29));
        let got = generate(&r, d(2024, 1, 1), d(2028, 12, 31));
        assert_eq!(
            got,
            vec![
                d(2024, 2, 29),
                d(2025, 2, 28),
                d(2026, 2, 28),
                d(2027, 2, 28),
                d(2028, 2, 29)
            ]
        );
    }

    #[test]
    fn end_by_count_and_by_date() {
        let mut counted = rule(Frequency::Monthly, d(2026, 1, 10));
        counted.end_type = EndType::Count;
        counted.end_count = Some(3);
        assert_eq!(generate(&counted, d(2026, 1, 1), d(2030, 1, 1)).len(), 3);
        counted.end_count = Some(0);
        assert!(generate(&counted, d(2026, 1, 1), d(2030, 1, 1)).is_empty());

        let mut until = rule(Frequency::Monthly, d(2026, 1, 10));
        until.end_type = EndType::Until;
        until.end_date = Some(d(2026, 3, 10));
        let got = generate(&until, d(2026, 1, 1), d(2030, 1, 1));
        assert_eq!(got, vec![d(2026, 1, 10), d(2026, 2, 10), d(2026, 3, 10)]);
    }

    #[test]
    fn count_is_counted_from_first_occurrence_not_window() {
        let mut r = rule(Frequency::Monthly, d(2026, 1, 10));
        r.end_type = EndType::Count;
        r.end_count = Some(3);
        // cửa sổ bắt đầu sau kỳ đầu: chỉ còn kỳ thứ 3
        assert_eq!(
            generate(&r, d(2026, 3, 1), d(2026, 12, 31)),
            vec![d(2026, 3, 10)]
        );
    }

    #[test]
    fn weekend_rule_shifts_dates_and_keeps_window_correct() {
        // 17/10/2026 là Thứ Bảy
        let mut after = rule(Frequency::Monthly, d(2026, 10, 17));
        after.weekend_rule = WeekendRule::After;
        assert_eq!(
            generate(&after, d(2026, 10, 1), d(2026, 10, 31)),
            vec![d(2026, 10, 19)]
        );
        let mut before = after.clone();
        before.weekend_rule = WeekendRule::Before;
        assert_eq!(
            generate(&before, d(2026, 10, 1), d(2026, 10, 31)),
            vec![d(2026, 10, 16)]
        );
        // kỳ gốc ngoài cửa sổ nhưng dời vào trong cửa sổ
        let mut sunday = rule(Frequency::Once, d(2026, 10, 18));
        sunday.weekend_rule = WeekendRule::Before;
        assert_eq!(
            generate(&sunday, d(2026, 10, 16), d(2026, 10, 16)),
            vec![d(2026, 10, 16)]
        );
    }

    #[test]
    fn next_finds_first_on_or_after() {
        let r = rule(Frequency::Monthly, d(2026, 1, 10));
        assert_eq!(next(&r, d(2026, 3, 10), 400), Some(d(2026, 3, 10)));
        assert_eq!(next(&r, d(2026, 3, 11), 400), Some(d(2026, 4, 10)));
        let mut ended = r.clone();
        ended.end_type = EndType::Count;
        ended.end_count = Some(1);
        assert_eq!(next(&ended, d(2026, 2, 1), 4000), None);
    }

    #[test]
    fn runaway_rule_terminates() {
        let mut r = rule(Frequency::Daily, d(2026, 1, 1));
        r.interval = 0; // bị coi là 1
        assert_eq!(generate(&r, d(2026, 1, 1), d(2026, 1, 3)).len(), 3);
    }
}
