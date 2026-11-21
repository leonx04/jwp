use crate::core::{calendar::Date, sql_enum::sql_enum, weekend::WeekendRule};

sql_enum! {
    /// Tần suất lặp.
    #[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, uniffi::Enum)]
    pub enum Frequency {
        Once => "once",
        Daily => "daily",
        Weekly => "weekly",
        Monthly => "monthly",
        Yearly => "yearly",
    }
}

sql_enum! {
    /// Cách kết thúc: không bao giờ, đến một ngày, hoặc sau một số lần.
    #[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, uniffi::Enum)]
    pub enum EndType {
        Never => "never",
        Until => "until",
        Count => "count",
    }
}

/// Quy tắc lặp. Ngày dùng lịch dương giờ Việt Nam.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct RecurrenceRule {
    pub start: Date,
    pub frequency: Frequency,
    /// Mỗi N ngày / tuần / tháng / năm (≥ 1).
    pub interval: u32,
    /// Lặp theo tuần: các thứ (1 = Thứ Hai … 7 = Chủ nhật). Rỗng → thứ của ngày bắt đầu.
    pub weekdays: Vec<u32>,
    /// Lặp theo tháng: 1–31, hoặc -1 = ngày cuối tháng. `None` → ngày của ngày bắt đầu.
    pub month_day: Option<i32>,
    pub weekend_rule: WeekendRule,
    pub end_type: EndType,
    pub end_date: Option<Date>,
    pub end_count: Option<u32>,
}
