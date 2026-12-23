/// Tình trạng một ví trả sau / thẻ tín dụng.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct CreditStatus {
    pub account_id: i64,
    pub account_name: String,
    /// Đang nợ (số dư âm đổi dấu; 0 nếu ví đang dương).
    pub owed: i64,
    pub credit_limit: Option<i64>,
    /// Hạn mức còn lại = hạn mức − nợ (có thể âm); `None` nếu chưa đặt hạn mức.
    pub available: Option<i64>,
    /// Đã dùng bao nhiêu phần trăm hạn mức (làm tròn xuống, có thể > 100).
    pub utilization_percent: Option<u32>,
    /// Dùng từ 80% hạn mức trở lên.
    pub high_utilization: bool,
    /// Ngày chốt sao kê gần nhất `YYYY-MM-DD`; `None` nếu chưa đặt ngày chốt.
    pub statement_close_date: Option<String>,
    /// Số phát sinh trong kỳ sao kê gần nhất (chi − thu).
    pub statement_amount: i64,
    /// `statement_amount` là số người dùng tự nhập, không phải số tính từ giao dịch.
    pub statement_is_custom: bool,
    /// Đã trả (chuyển vào ví) kể từ ngày chốt.
    pub paid_since_close: i64,
    /// Còn phải trả của kỳ sao kê = `statement_amount - paid_since_close` (không âm).
    pub remaining_due: i64,
    /// Hạn thanh toán của kỳ sao kê; `None` nếu chưa đặt ngày đến hạn.
    pub due_date: Option<String>,
    /// Số ngày tới hạn (âm = quá hạn); `None` nếu không có hạn.
    pub days_to_due: Option<i64>,
}
