use crate::core::sql_enum::sql_enum;

sql_enum! {
    /// Phương pháp trả nợ.
    /// `Annuity` = niên kim (trả đều gốc + lãi mỗi kỳ), `EqualPrincipal` = gốc đều lãi giảm dần,
    /// `Flat` = lãi tính trên gốc ban đầu, `InterestOnly` = chỉ trả lãi, gốc trả cuối kỳ hạn.
    #[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, uniffi::Enum)]
    pub enum LoanMethod {
        Annuity => "annuity",
        EqualPrincipal => "equal_principal",
        Flat => "flat",
        InterestOnly => "interest_only",
    }
}

sql_enum! {
    /// Cách tính lãi mỗi kỳ: `Monthly` = lãi năm / 12; `Actual365` = theo số ngày thực tế của kỳ / 365.
    #[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, uniffi::Enum)]
    pub enum DayCount {
        Monthly => "monthly",
        Actual365 => "actual_365",
    }
}

/// Lãi suất mới áp dụng từ một kỳ (ưu đãi → thả nổi).
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct RateStep {
    /// Kỳ bắt đầu áp dụng (1 = kỳ đầu).
    pub from_period: u32,
    /// Lãi suất %/năm.
    pub annual_rate: f64,
}

/// Đầu vào máy tính khoản vay.
#[derive(Debug, Clone, uniffi::Record)]
pub struct LoanInput {
    /// Số tiền vay (đồng).
    pub principal: i64,
    /// Lãi suất %/năm danh nghĩa.
    pub annual_rate: f64,
    /// Số tháng của khoản vay.
    pub months: u32,
    pub method: LoanMethod,
    pub day_count: DayCount,
    /// Ngày giải ngân `YYYY-MM-DD`; kỳ k đến hạn cùng ngày của tháng thứ k sau đó.
    pub start_date: String,
    /// Số tháng đầu chỉ trả lãi.
    #[uniffi(default = 0)]
    pub grace_months: u32,
    /// Phí cộng vào mỗi kỳ (bảo hiểm, phí quản lý), đồng.
    #[uniffi(default = 0)]
    pub monthly_fee: i64,
    #[uniffi(default = [])]
    pub rate_steps: Vec<RateStep>,
}

/// Một kỳ trả nợ.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct LoanPeriod {
    /// Số thứ tự kỳ, từ 1.
    pub period: u32,
    /// Ngày đến hạn `YYYY-MM-DD`.
    pub due_date: String,
    pub principal: i64,
    pub interest: i64,
    pub fee: i64,
    /// Tổng phải trả kỳ này = gốc + lãi + phí.
    pub total: i64,
    /// Dư nợ gốc sau kỳ này.
    pub balance: i64,
}

/// Lịch trả nợ đầy đủ.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct LoanSchedule {
    pub periods: Vec<LoanPeriod>,
    pub total_interest: i64,
    pub total_fee: i64,
    /// Tổng phải trả cả kỳ hạn.
    pub total_paid: i64,
}
