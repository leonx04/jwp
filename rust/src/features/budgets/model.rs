pub use crate::core::weekend::WeekendRule;

/// Mức dùng của một ngân sách.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum BudgetState {
    /// Dưới 80% hạn mức.
    Ok,
    /// Từ 80% hạn mức trở lên nhưng chưa vượt.
    Warning,
    /// Đã chi quá hạn mức.
    Over,
}

/// Ngân sách. Danh sách rỗng nghĩa là không lọc (mọi danh mục / mọi ví).
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct Budget {
    pub id: i64,
    pub name: String,
    /// Hạn mức mỗi kỳ, đồng.
    pub amount: i64,
    /// Ngày bắt đầu kỳ (1–31); `None` = mùng 1 hoặc ngày bắt đầu chung.
    pub start_day: Option<u32>,
    pub weekend_rule: WeekendRule,
    pub category_ids: Vec<i64>,
    pub account_ids: Vec<i64>,
}

/// Dữ liệu tạo hoặc sửa ngân sách.
#[derive(Debug, Clone, uniffi::Record)]
pub struct BudgetInput {
    pub name: String,
    pub amount: i64,
    #[uniffi(default = None)]
    pub start_day: Option<u32>,
    pub weekend_rule: WeekendRule,
    #[uniffi(default = [])]
    pub category_ids: Vec<i64>,
    #[uniffi(default = [])]
    pub account_ids: Vec<i64>,
}

/// Tiến độ ngân sách trong kỳ hiện tại.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct BudgetProgress {
    pub budget: Budget,
    /// Đầu kỳ (bao gồm), UTC ms.
    pub period_start: i64,
    /// Cuối kỳ (không bao gồm), UTC ms.
    pub period_end: i64,
    pub spent: i64,
    /// Còn lại, âm khi vượt.
    pub remaining: i64,
    /// Đã dùng bao nhiêu phần hạn mức (1.0 = 100%), tối đa 1000.0.
    pub ratio: f64,
    pub state: BudgetState,
    /// Số ngày còn lại của kỳ, tính cả hôm nay (≥ 1).
    pub days_left: u32,
    /// Mỗi ngày còn được chi tối đa bao nhiêu để không vượt (0 nếu đã vượt).
    pub per_day: i64,
    /// Dự báo tổng chi cuối kỳ nếu giữ tốc độ chi từ đầu kỳ.
    pub projected: i64,
    /// Giữ tốc độ này sẽ vượt hạn mức trước hết kỳ.
    pub will_exceed: bool,
}

/// Cảnh báo sau khi lưu một khoản chi làm ngân sách vượt qua một mức mới.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct BudgetAlert {
    pub budget_id: i64,
    pub name: String,
    /// `Warning` = sắp hết (từ 80%), `Over` = đã vượt.
    pub state: BudgetState,
    pub spent: i64,
    pub amount: i64,
    /// Còn lại, âm khi vượt.
    pub remaining: i64,
}
