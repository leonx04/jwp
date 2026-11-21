/// Kế hoạch dành tiền cho Tết.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct TetPlan {
    /// Mùng 1 Tết sắp tới `YYYY-MM-DD`.
    pub tet_date: String,
    /// Hạn có đủ tiền: 7 ngày trước Tết, để kịp mua sắm.
    pub deadline: String,
    /// Số ngày tới Tết.
    pub days_to_tet: i64,
    /// Số tháng chia đều (≥ 1).
    pub months_left: i64,
    /// Cần có trong quỹ: chi dự kiến, trừ thưởng nếu tính thưởng.
    pub target: i64,
    /// Còn thiếu so với số đã có trong quỹ.
    pub remaining: i64,
    /// Cần để dành mỗi tháng (làm tròn lên).
    pub per_month: i64,
    /// Thưởng đủ trang trải hết chi phí (chỉ khi có tính thưởng).
    pub covered: bool,
}

/// Tết trước bạn chi thêm bao nhiêu so với ngày thường.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Record)]
pub struct TetSpend {
    /// Chi thêm so với mức chi thường ngày (không âm).
    pub extra: i64,
    /// Tổng chi trong kỳ Tết (3 tuần trước đến 1 tuần sau).
    pub total: i64,
}
