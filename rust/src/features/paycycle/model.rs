//! Kiểu dữ liệu của kỳ lương.

/// Một kỳ lương: từ ngày nhận lương đến trước ngày nhận lương kế tiếp.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct PayCycle {
    /// Ngày đầu kỳ `YYYY-MM-DD`.
    pub start_date: String,
    /// Ngày cuối kỳ `YYYY-MM-DD` (tính cả ngày này).
    pub last_date: String,
    /// Khoảng `[from_ms, to_ms)` tính theo UTC ms.
    pub from_ms: i64,
    pub to_ms: i64,
}

/// Nguồn của một khoản bắt buộc.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum ObligationSource {
    /// Lịch chi định kỳ hoặc khoản hẹn một lần.
    Schedule,
    /// Một kỳ trả góp của khoản đi vay.
    Installment,
    /// Khoản đi vay có hạn trả trong kỳ.
    DebtDue,
    /// Sao kê ví trả sau / thẻ tín dụng đến hạn.
    Statement,
    /// Phong bì để riêng.
    Envelope,
}

/// Một khoản phải trả hoặc để riêng trong kỳ.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct Obligation {
    pub source: ObligationSource,
    /// Mã lịch / khoản nợ / ví / phong bì tuỳ nguồn.
    pub ref_id: i64,
    pub title: String,
    /// Hạn `YYYY-MM-DD`; phong bì không có hạn.
    pub due_date: Option<String>,
    pub amount: i64,
    /// Phần đã trả hoặc đã chi từ phong bì (có thể lớn hơn `amount` nếu chi vượt phong bì).
    pub paid_amount: i64,
    pub is_estimate: bool,
    /// Kỳ cuối của khoản này `YYYY-MM-DD` nếu biết được (trả góp, khoản hẹn một lần, lịch có ngày kết thúc).
    pub ends_on: Option<String>,
}

/// Toàn cảnh một kỳ lương.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct CycleOverview {
    pub cycle: PayCycle,
    /// Ngày nhận lương dùng để chia kỳ (1–31).
    pub pay_day: u32,
    /// `true`: ngày lương do app suy ra từ lịch sử, người dùng chưa tự đặt.
    pub pay_day_inferred: bool,
    /// Lương dự kiến của một kỳ (0 nếu chưa đoán được).
    pub expected_income: i64,
    /// Thu thực tế đã ghi trong kỳ.
    pub received_income: i64,
    /// Số dùng để tính: kỳ đã nhận đủ thì lấy số thực, chưa thì lấy dự kiến.
    pub income_base: i64,
    pub obligations: Vec<Obligation>,
    /// Tổng phải dành ra (mỗi khoản lấy số lớn hơn giữa dự tính và đã chi).
    pub committed: i64,
    /// Phần trong `committed` đã trả / đã chi.
    pub committed_paid: i64,
    /// `committed` chiếm bao nhiêu phần trăm `income_base`; `None` nếu chưa có thu nhập.
    pub committed_percent: Option<u32>,
    /// Ngưỡng cảnh báo do người dùng đặt (phần trăm).
    pub limit_percent: u32,
    pub over_limit: bool,
    /// Đã tiêu ngoài các khoản bắt buộc và phong bì.
    pub spent_free: i64,
    /// `income_base - committed - spent_free` (âm là đã tiêu lấn).
    pub free_left: i64,
    /// Số ngày còn lại của kỳ tính cả hôm nay; 0 nếu kỳ đã qua.
    pub days_left: u32,
    /// Số ngày từ hôm nay đến ngày đầu kỳ (0 nếu kỳ đang chạy hoặc đã qua): cho biết kỳ sau bắt đầu sau bao lâu.
    pub days_until_start: u32,
    /// Mức tiêu mỗi ngày còn lại (0 nếu đã âm hoặc kỳ đã qua).
    pub per_day: i64,
}

/// Dữ liệu tạo hoặc sửa phong bì.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct EnvelopeInput {
    pub name: String,
    pub amount: i64,
    pub category_id: Option<i64>,
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct Envelope {
    pub id: i64,
    pub name: String,
    pub amount: i64,
    pub category_id: Option<i64>,
}

/// Gợi ý tạo phong bì từ thói quen: danh mục chi lớn lặp lại ở nhiều kỳ.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct EnvelopeSuggestion {
    pub category_id: i64,
    pub name: String,
    /// Mức thường chi mỗi kỳ (trung vị các kỳ có chi).
    pub amount: i64,
    /// Số kỳ có chi trong các kỳ gần đây.
    pub cycles: u32,
}
