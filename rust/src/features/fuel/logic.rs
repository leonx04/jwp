//! Nghiệp vụ thuần của nhật ký đổ xăng.

use super::model::{FuelInput, FuelStats};
use crate::core::{
    error::{AppError, AppResult},
    money::MAX_AMOUNT,
    text::normalize_for_search,
};

/// Giá xăng mỗi lít tối đa chấp nhận (đồng).
pub const MAX_PRICE: i64 = 10_000_000;

/// Số km công tơ mét tối đa.
pub const MAX_ODOMETER_KM: i64 = 10_000_000;

/// Số lít tối đa một lần đổ (nghìn lít): 1.000 lít.
pub const MAX_MILLI_LITERS: i64 = 1_000_000;

fn invalid(what: &str) -> AppError {
    AppError::InvalidInput(what.to_owned())
}

/// Tiêu đề / danh mục có phải đổ xăng không: "Đổ xăng", "xăng xe", "nhiên liệu"...
pub fn is_fuel_text(text: &str) -> bool {
    let key = normalize_for_search(text);
    key.split(|c: char| !c.is_alphanumeric())
        .any(|w| w == "xang" || w == "nhien" && key.contains("nhien lieu"))
}

/// Số lít (nghìn lít) từ số tiền và giá mỗi lít; 0 nếu giá không hợp lệ.
pub fn milli_liters_for(amount: i64, price_per_liter: i64) -> i64 {
    if price_per_liter <= 0 {
        return 0;
    }
    let value = i128::from(amount) * 1000 * 2 / i128::from(price_per_liter);
    i64::try_from((value + 1) / 2).unwrap_or(i64::MAX) // làm tròn nửa lên
}

/// Kiểm tra đầu vào và điền số lít nếu bỏ trống. Trả (giá, nghìn lít, km).
pub fn clean(input: &FuelInput, amount: i64) -> AppResult<(i64, i64, Option<i64>)> {
    if !(1..=MAX_PRICE).contains(&input.price_per_liter) {
        return Err(invalid("price per liter"));
    }
    let milli = match input.milli_liters {
        Some(m) if !(0..=MAX_MILLI_LITERS).contains(&m) => return Err(invalid("liters")),
        Some(m) => m,
        None => milli_liters_for(amount, input.price_per_liter).min(MAX_MILLI_LITERS),
    };
    if input
        .odometer_km
        .is_some_and(|km| !(0..=MAX_ODOMETER_KM).contains(&km))
    {
        return Err(invalid("odometer"));
    }
    Ok((input.price_per_liter, milli, input.odometer_km))
}

/// Một lần đổ để thống kê.
#[derive(Debug, Clone, Copy)]
pub struct Fill {
    pub occurred_at: i64,
    pub amount: i64,
    pub milli_liters: i64,
    pub odometer_km: Option<i64>,
}

/// Thống kê các lần đổ (đã sắp theo thời gian tăng dần hoặc không: hàm tự sắp).
pub fn stats(fills: &[Fill]) -> FuelStats {
    let total_amount: i64 = fills.iter().map(|f| f.amount).sum();
    let total_milli: i64 = fills.iter().map(|f| f.milli_liters).sum();
    let with_liters_amount: i64 = fills
        .iter()
        .filter(|f| f.milli_liters > 0)
        .map(|f| f.amount)
        .sum();
    let average_price = (total_milli > 0).then(|| {
        i64::try_from(i128::from(with_liters_amount) * 1000 / i128::from(total_milli))
            .unwrap_or(i64::MAX)
    });

    // Quãng đường: giữa lần đổ đầu và lần đổ cuối có công tơ mét. Xăng đã đổ ở lần cuối chưa dùng hết
    // nên không tính vào mức tiêu thụ; chỉ tính các lần đổ trước lần cuối.
    let mut odo: Vec<&Fill> = fills.iter().filter(|f| f.odometer_km.is_some()).collect();
    odo.sort_by_key(|f| (f.odometer_km, f.occurred_at));
    let (distance, cost100, liters100) = match (odo.first(), odo.last()) {
        (Some(first), Some(last)) if odo.len() >= 2 => {
            let km = last.odometer_km.unwrap_or(0) - first.odometer_km.unwrap_or(0);
            if km > 0 {
                let used: Vec<&&Fill> = odo.iter().take(odo.len() - 1).collect();
                let cost: i64 = used.iter().map(|f| f.amount).sum();
                let milli: i64 = used.iter().map(|f| f.milli_liters).sum();
                let per100 =
                    |value: i64| i64::try_from(i128::from(value) * 100 / i128::from(km)).ok();
                (
                    Some(km),
                    per100(cost),
                    (milli > 0).then(|| per100(milli)).flatten(),
                )
            } else {
                (None, None, None)
            }
        }
        _ => (None, None, None),
    };
    FuelStats {
        fills: u32::try_from(fills.len()).unwrap_or(u32::MAX),
        total_amount,
        total_milli_liters: total_milli,
        average_price,
        distance_km: distance,
        cost_per_100km: cost100,
        milli_liters_per_100km: liters100,
    }
}

/// Số tiền hợp lệ của giao dịch để gắn nhật ký (chi dương, trong giới hạn).
pub fn check_amount(amount: i64) -> AppResult<()> {
    if (1..=MAX_AMOUNT).contains(&amount) {
        Ok(())
    } else {
        Err(invalid("amount"))
    }
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;

    #[test]
    fn recognizes_fuel_text_without_accents() {
        for yes in [
            "Đổ xăng",
            "xăng xe",
            "Đổ Xăng 50k",
            "tiền xang",
            "Nhiên liệu tháng 11",
        ] {
            assert!(is_fuel_text(yes), "{yes}");
        }
        for no in ["Phở bò", "xangxe", "Dầu ăn", "", "nhiên"] {
            assert!(!is_fuel_text(no), "{no}");
        }
    }

    #[test]
    fn liters_are_rounded_half_up() {
        assert_eq!(milli_liters_for(60_000, 21_350), 2_810); // 2,810 lít
        assert_eq!(milli_liters_for(50_000, 25_000), 2_000);
        assert_eq!(milli_liters_for(1, 3), 333);
        assert_eq!(milli_liters_for(2, 3), 667);
        assert_eq!(milli_liters_for(100, 0), 0);
    }

    #[test]
    fn clean_fills_liters_and_validates_ranges() {
        let ok = clean(
            &FuelInput {
                price_per_liter: 21_350,
                milli_liters: None,
                odometer_km: Some(12_000),
            },
            60_000,
        )
        .unwrap();
        assert_eq!(ok, (21_350, 2_810, Some(12_000)));
        let given = clean(
            &FuelInput {
                price_per_liter: 20_000,
                milli_liters: Some(3_000),
                odometer_km: None,
            },
            1,
        )
        .unwrap();
        assert_eq!(given.1, 3_000);
        for bad in [
            FuelInput {
                price_per_liter: 0,
                milli_liters: None,
                odometer_km: None,
            },
            FuelInput {
                price_per_liter: MAX_PRICE + 1,
                milli_liters: None,
                odometer_km: None,
            },
            FuelInput {
                price_per_liter: 1,
                milli_liters: Some(-1),
                odometer_km: None,
            },
            FuelInput {
                price_per_liter: 1,
                milli_liters: Some(MAX_MILLI_LITERS + 1),
                odometer_km: None,
            },
            FuelInput {
                price_per_liter: 1,
                milli_liters: None,
                odometer_km: Some(-1),
            },
        ] {
            assert_eq!(clean(&bad, 1).unwrap_err().code(), "invalid_input");
        }
    }

    fn fill(at: i64, amount: i64, milli: i64, km: Option<i64>) -> Fill {
        Fill {
            occurred_at: at,
            amount,
            milli_liters: milli,
            odometer_km: km,
        }
    }

    #[test]
    fn stats_without_odometer_give_totals_and_average_price() {
        let s = stats(&[fill(1, 60_000, 2_800, None), fill(2, 100_000, 4_700, None)]);
        assert_eq!(
            (s.fills, s.total_amount, s.total_milli_liters),
            (2, 160_000, 7_500)
        );
        assert_eq!(s.average_price, Some(21_333)); // 160.000 / 7,5 lít
        assert_eq!(
            (s.distance_km, s.cost_per_100km, s.milli_liters_per_100km),
            (None, None, None)
        );
    }

    #[test]
    fn stats_with_odometer_exclude_the_last_unused_fill() {
        // đi 400 km giữa lần đổ đầu và cuối; chi phí tính trên hai lần đổ đầu (xăng của lần cuối chưa dùng)
        let s = stats(&[
            fill(1, 100_000, 4_000, Some(10_000)),
            fill(2, 100_000, 4_000, Some(10_200)),
            fill(3, 90_000, 4_000, Some(10_400)),
        ]);
        assert_eq!(s.distance_km, Some(400));
        assert_eq!(s.cost_per_100km, Some(50_000)); // 200.000 / 400 × 100
        assert_eq!(s.milli_liters_per_100km, Some(2_000)); // 8 lít / 400 km × 100
    }

    #[test]
    fn stats_handle_empty_and_single_odometer_reading() {
        let empty = stats(&[]);
        assert_eq!(
            (empty.fills, empty.average_price, empty.distance_km),
            (0, None, None)
        );
        let one = stats(&[fill(1, 10, 1, Some(5))]);
        assert_eq!(one.distance_km, None);
        // công tơ mét không tăng thì không tính quãng đường
        let flat = stats(&[fill(1, 10, 1, Some(5)), fill(2, 10, 1, Some(5))]);
        assert_eq!(flat.distance_km, None);
    }

    #[test]
    fn amount_check_matches_money_limits() {
        assert!(check_amount(1).is_ok());
        assert!(check_amount(0).is_err());
        assert!(check_amount(MAX_AMOUNT + 1).is_err());
    }
}
