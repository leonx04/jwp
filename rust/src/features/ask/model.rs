use crate::features::transactions::model::Transaction;

/// Khoảng thời gian trong câu hỏi.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum AskPeriod {
    Today,
    Yesterday,
    ThisWeek,
    LastWeek,
    ThisMonth,
    LastMonth,
    Last7Days,
    Last30Days,
    ThisYear,
    LastYear,
    /// Một tháng cụ thể ("tháng 10", "tháng 3 năm 2025").
    SpecificMonth { year: i32, month: u32 },
    AllTime,
}

/// Điều người dùng đang hỏi.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum AskKind {
    /// Đã chi bao nhiêu.
    Spent,
    /// Đã thu bao nhiêu.
    Earned,
    /// Khoản chi lớn nhất.
    BiggestExpense,
    /// Số dư (một ví hoặc tất cả).
    Balance,
    /// Hôm nay còn được chi bao nhiêu.
    SafeToSpend,
    /// Người khác nợ tôi bao nhiêu.
    OwedToMe,
    /// Tôi nợ người khác bao nhiêu.
    IOwe,
    /// Không hiểu câu hỏi.
    NotUnderstood,
}

/// Câu hỏi đã hiểu.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Question {
    pub kind: AskKind,
    pub period: AskPeriod,
    pub category_id: Option<i64>,
    pub account_id: Option<i64>,
    /// Từ khoá tiêu đề (đã bỏ dấu) khi câu hỏi nhắc tới một khoản cụ thể ("xăng", "cà phê").
    pub keyword: Option<String>,
}

/// Câu trả lời có cấu trúc. Giao diện ghép câu chữ từ các trường này.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct Answer {
    pub kind: AskKind,
    pub period: AskPeriod,
    /// Số tiền trả lời (chi, thu, số dư, còn được chi...); `None` khi không hiểu câu hỏi.
    pub amount: Option<i64>,
    /// Số giao dịch tạo nên con số (nếu có).
    pub count: i64,
    pub category_id: Option<i64>,
    pub account_id: Option<i64>,
    pub keyword: Option<String>,
    /// Khoản chi lớn nhất (khi hỏi "chi lớn nhất").
    pub biggest: Option<Transaction>,
}
