/// Một mục tiêu tiết kiệm.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct Goal {
    pub id: i64,
    pub name: String,
    /// Số tiền cần đạt (đồng).
    pub target_amount: i64,
    /// Ví làm quỹ: tiến độ = số dư ví. `None` = tiến độ là số đã góp tay.
    pub account_id: Option<i64>,
    /// Số đã góp tay (chỉ dùng khi không gắn ví).
    pub saved_amount: i64,
    /// Hạn đạt mục tiêu `YYYY-MM-DD`.
    pub deadline: Option<String>,
    pub icon: Option<String>,
    pub color: Option<String>,
    pub note: Option<String>,
}

/// Dữ liệu tạo hoặc sửa mục tiêu.
#[derive(Debug, Clone, uniffi::Record)]
pub struct GoalInput {
    pub name: String,
    pub target_amount: i64,
    #[uniffi(default = None)]
    pub account_id: Option<i64>,
    #[uniffi(default = 0)]
    pub saved_amount: i64,
    #[uniffi(default = None)]
    pub deadline: Option<String>,
    #[uniffi(default = None)]
    pub icon: Option<String>,
    #[uniffi(default = None)]
    pub color: Option<String>,
    #[uniffi(default = None)]
    pub note: Option<String>,
}

/// Tiến độ của một mục tiêu tại một ngày.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct GoalProgress {
    pub target: i64,
    /// Số đã có (không âm).
    pub saved: i64,
    /// Còn thiếu (0 khi đã đạt).
    pub remaining: i64,
    /// Phần trăm đã đạt, 0–100 (làm tròn xuống).
    pub percent: u32,
    pub done: bool,
    /// Số ngày tới hạn (âm = đã quá hạn); `None` nếu không đặt hạn.
    pub days_left: Option<i64>,
    /// Số tháng còn lại để chia đều (≥ 1); `None` nếu không đặt hạn hoặc đã xong.
    pub months_left: Option<i64>,
    /// Cần góp mỗi tháng để kịp hạn (làm tròn lên); `None` nếu không áp dụng.
    pub per_month: Option<i64>,
    /// Quá hạn mà chưa đạt.
    pub overdue: bool,
}

/// Mục tiêu kèm tiến độ.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct GoalView {
    pub goal: Goal,
    pub progress: GoalProgress,
}
