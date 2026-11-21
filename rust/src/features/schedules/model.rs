use crate::core::{flow::Flow, sql_enum::sql_enum, weekend::WeekendRule};
use crate::features::recurrence::model::{EndType, Frequency};

sql_enum! {
    /// Trạng thái đã lưu của một kỳ (kỳ chưa xử lý không có dòng nào trong DB).
    #[derive(Debug, Clone, Copy, PartialEq, Eq, Hash)]
    pub enum OccurrenceStatus {
        Paid => "paid",
        Skipped => "skipped",
        Rescheduled => "rescheduled",
    }
}

/// Trạng thái của một kỳ khi hiển thị.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum ItemState {
    /// Chưa thanh toán (có thể đã quá hạn).
    Pending,
    Paid,
    Skipped,
}

/// Một lịch thu/chi định kỳ. Ngày dạng `YYYY-MM-DD` (giờ Việt Nam).
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct Schedule {
    pub id: i64,
    pub flow: Flow,
    pub amount: i64,
    /// Số tiền chỉ là ước tính (điện, nước): phải nhập số thực tế khi thanh toán.
    pub is_estimate: bool,
    pub account_id: i64,
    pub category_id: Option<i64>,
    pub title: String,
    pub note: Option<String>,
    pub start_date: String,
    pub frequency: Frequency,
    pub interval: u32,
    /// Lặp theo tuần: 1 = Thứ Hai … 7 = Chủ nhật.
    pub weekdays: Vec<u32>,
    /// Lặp theo tháng: 1–31, hoặc -1 = ngày cuối tháng.
    pub month_day: Option<i32>,
    pub weekend_rule: WeekendRule,
    pub end_type: EndType,
    pub end_date: Option<String>,
    pub end_count: Option<u32>,
    /// Đến hạn tự ghi giao dịch (vd lương vào thẳng ví).
    pub auto_post: bool,
    pub remind_days_before: u32,
    /// Giờ nhắc `HH:MM`.
    pub remind_time: String,
    pub active: bool,
}

/// Dữ liệu tạo hoặc sửa lịch.
#[derive(Debug, Clone, uniffi::Record)]
pub struct ScheduleInput {
    pub flow: Flow,
    pub amount: i64,
    #[uniffi(default = false)]
    pub is_estimate: bool,
    pub account_id: i64,
    #[uniffi(default = None)]
    pub category_id: Option<i64>,
    #[uniffi(default = "")]
    pub title: String,
    #[uniffi(default = None)]
    pub note: Option<String>,
    pub start_date: String,
    pub frequency: Frequency,
    #[uniffi(default = 1)]
    pub interval: u32,
    #[uniffi(default = [])]
    pub weekdays: Vec<u32>,
    #[uniffi(default = None)]
    pub month_day: Option<i32>,
    pub weekend_rule: WeekendRule,
    pub end_type: EndType,
    #[uniffi(default = None)]
    pub end_date: Option<String>,
    #[uniffi(default = None)]
    pub end_count: Option<u32>,
    #[uniffi(default = false)]
    pub auto_post: bool,
    #[uniffi(default = 1)]
    pub remind_days_before: u32,
    #[uniffi(default = "09:00")]
    pub remind_time: String,
    #[uniffi(default = true)]
    pub active: bool,
}

/// Một kỳ cụ thể của một lịch (đã tính cả kỳ bị dời ngày / bỏ qua / đã trả).
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct ScheduledItem {
    pub schedule_id: i64,
    pub flow: Flow,
    pub title: String,
    /// Số tiền áp dụng: số thực tế nếu đã nhập, không thì số của lịch.
    pub amount: i64,
    pub is_estimate: bool,
    pub account_id: i64,
    pub category_id: Option<i64>,
    /// Ngày gốc theo quy tắc: khoá của kỳ này.
    pub due_date: String,
    /// Ngày hiệu lực (sau khi dời ngày).
    pub date: String,
    pub state: ItemState,
    /// Giao dịch đã sinh ra khi thanh toán.
    pub transaction_id: Option<i64>,
    pub auto_post: bool,
    pub remind_days_before: u32,
    pub remind_time: String,
}

/// Một nhắc nhở đến hạn cần báo cho người dùng.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct Reminder {
    pub schedule_id: i64,
    pub title: String,
    pub flow: Flow,
    pub amount: i64,
    pub is_estimate: bool,
    pub due_date: String,
    pub date: String,
    /// Số ngày còn lại tới hạn; âm nghĩa là đã quá hạn.
    pub days_left: i64,
    pub remind_time: String,
}
