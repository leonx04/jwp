/// Chi tiết lương gộp → thực nhận (đồng, một tháng).
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct NetBreakdown {
    pub gross: i64,
    pub bhxh: i64,
    pub bhyt: i64,
    pub bhtn: i64,
    /// Tổng bảo hiểm người lao động đóng.
    pub insurance: i64,
    /// Thu nhập tính thuế (không âm).
    pub taxable: i64,
    /// Thuế thu nhập cá nhân.
    pub pit: i64,
    pub net: i64,
}

/// Quỹ tiết kiệm còn thiếu, để ước tính đạt sớm hơn bao lâu khi tăng lương.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct GoalNeed {
    pub id: i64,
    pub name: String,
    pub remaining: i64,
}

/// Đầu vào mô phỏng tăng lương.
#[derive(Debug, Clone, uniffi::Record)]
pub struct ProjectionInput {
    /// Hôm nay `YYYY-MM-DD`: tháng đầu tiên của mô phỏng.
    pub today: String,
    /// Thu nhập trung bình mỗi tháng hiện tại.
    pub current_income: i64,
    /// Thu nhập mới mỗi tháng sau khi tăng.
    pub new_income: i64,
    /// Ngày bắt đầu nhận mức mới (chỉ lấy tháng).
    pub effective_from: String,
    /// Chi tiêu trung bình mỗi tháng hiện tại.
    pub current_expense: i64,
    /// 0–1: phần tiền tăng thêm sẽ tiêu thêm; phần còn lại để dành.
    pub extra_spend_ratio: f64,
    /// % tăng thêm mỗi năm sau mốc tăng đầu tiên.
    #[uniffi(default = 0.0)]
    pub yearly_raise_pct: f64,
    /// Lạm phát chi tiêu % mỗi năm, áp cho cả hai kịch bản.
    #[uniffi(default = 0.0)]
    pub yearly_inflation_pct: f64,
    /// Số tháng mô phỏng.
    #[uniffi(default = 12)]
    pub months: u32,
    #[uniffi(default = [])]
    pub goals: Vec<GoalNeed>,
}

/// Một tháng của mô phỏng. Tiền tố `base_` là kịch bản giữ nguyên lương.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct ProjectionMonth {
    /// `YYYY-MM`.
    pub month: String,
    pub base_income: i64,
    pub income: i64,
    pub base_expense: i64,
    pub expense: i64,
    pub base_surplus: i64,
    pub surplus: i64,
    /// Tiền dư cộng dồn từ tháng đầu đến hết tháng này.
    pub base_saved: i64,
    pub saved: i64,
}

/// Một quỹ đạt mục tiêu sớm hơn bao lâu.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct GoalEta {
    pub id: i64,
    pub name: String,
    pub remaining: i64,
    /// Số tháng đủ tiền nếu giữ nguyên lương; `None` = không bao giờ hoặc quá 10 năm.
    pub base_months: Option<u32>,
    pub months: Option<u32>,
    /// Sớm hơn bao nhiêu tháng (`None` nếu một trong hai không xác định).
    pub months_earlier: Option<i64>,
}

/// Kết quả mô phỏng.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct Projection {
    pub months: Vec<ProjectionMonth>,
    pub monthly_raise: i64,
    /// Tiền dư tăng thêm mỗi tháng so với không tăng lương (từ tháng có hiệu lực).
    pub extra_surplus_per_month: i64,
    /// Tổng tiền để dành thêm trong cả giai đoạn.
    pub total_extra_saved: i64,
    /// Tỷ lệ tiết kiệm (tiền dư / thu nhập) ở tháng cuối.
    pub base_saving_rate: f64,
    pub saving_rate: f64,
    pub goals: Vec<GoalEta>,
}
