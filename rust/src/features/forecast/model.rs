/// Số dư dự kiến cuối một ngày.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct DayForecast {
    /// `YYYY-MM-DD`.
    pub date: String,
    pub inflow: i64,
    pub outflow: i64,
    /// Số dư dự kiến cuối ngày.
    pub balance: i64,
}

/// Dòng tiền dự kiến trong vài tuần tới theo các kỳ chưa thanh toán.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct CashflowForecast {
    /// Tổng số dư các ví tính vào tổng, hôm nay.
    pub start_balance: i64,
    pub days: Vec<DayForecast>,
    pub lowest_balance: i64,
    /// Ngày đầu tiên số dư dự kiến xuống dưới 0.
    pub first_negative_date: Option<String>,
}

/// Số còn được chi hôm nay.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct SafeToSpend {
    /// Tổng số dư các ví tính vào tổng.
    pub balance: i64,
    /// Tổng các khoản chi định kỳ chưa thanh toán trước mốc `until_date` (kể cả quá hạn).
    pub reserved: i64,
    /// `balance - reserved` (có thể âm).
    pub available: i64,
    /// Mốc tính: ngày nhận thu nhập định kỳ kế tiếp, không có thì đầu tháng sau.
    pub until_date: String,
    /// Số ngày từ hôm nay đến mốc (≥ 1).
    pub days: u32,
    /// Mức chi mỗi ngày để không vượt (0 nếu đã âm).
    pub per_day: i64,
    pub spent_today: i64,
    /// `per_day - spent_today`, âm nghĩa là hôm nay đã chi quá mức.
    pub remaining_today: i64,
}
