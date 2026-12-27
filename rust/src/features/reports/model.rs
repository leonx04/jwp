use crate::features::{stats::model::CategoryTotal, transactions::model::Transaction};

/// Một ngày và số tiền của ngày đó.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct DayAmount {
    /// `YYYY-MM-DD` (giờ Việt Nam).
    pub date: String,
    pub amount: i64,
}

/// Tóm tắt sức khoẻ tài chính dựa trên các tháng đã trọn vẹn gần đây.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Record)]
pub struct HealthSnapshot {
    /// Số tháng đã có chi được dùng để tính (0–3).
    pub months_used: u32,
    /// Tỉ lệ tiết kiệm theo phần trăm (−100…100); `None` khi không có thu nhập.
    pub savings_rate: Option<i64>,
    /// Chi trung bình mỗi tháng.
    pub avg_monthly_expense: i64,
    /// Số dư các ví tính vào tổng.
    pub balance: i64,
    /// Số dư đủ chi bao nhiêu tháng, tính theo phần mười (25 = 2,5 tháng); `None` khi chưa có chi để so.
    pub runway_tenths: Option<i64>,
}

/// Báo cáo một tháng dương lịch.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct MonthReport {
    pub year: i32,
    /// 1–12.
    pub month: u32,
    pub income: i64,
    pub expense: i64,
    /// `income - expense`, có thể âm.
    pub balance: i64,
    /// Tỉ lệ tiết kiệm theo phần trăm, giới hạn −100…100; `None` khi không có thu nhập.
    pub savings_rate: Option<i64>,
    /// Chi của tháng liền trước.
    pub previous_expense: i64,
    /// Chi tăng / giảm bao nhiêu phần trăm so với tháng trước; `None` khi tháng trước không có chi.
    pub expense_change_percent: Option<i64>,
    /// Chi trung bình mỗi ngày (tháng đang diễn ra thì chia theo số ngày đã qua).
    pub daily_average: i64,
    /// Số ngày có phát sinh chi.
    pub spend_days: i64,
    /// Ngày chi nhiều nhất.
    pub biggest_day: Option<DayAmount>,
    /// Các danh mục chi lớn nhất (tối đa 5).
    pub top_categories: Vec<CategoryTotal>,
    /// Các khoản chi lớn nhất (tối đa 5).
    pub big_expenses: Vec<Transaction>,
    /// Tổng số giao dịch thu / chi trong tháng.
    pub transaction_count: i64,
}

/// Loại nút trong biểu đồ dòng chảy.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum SankeyNodeKind {
    /// Nguồn thu (một danh mục thu).
    Income,
    /// Nút giữa gom toàn bộ tiền đi qua.
    Total,
    /// Nơi tiêu (một danh mục chi).
    Expense,
    /// Phần còn lại của thu nhập.
    Savings,
    /// Phần chi vượt thu, lấy từ số dư có sẵn.
    Deficit,
    /// Gom các danh mục nhỏ còn lại.
    Other,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Record)]
pub struct SankeyNode {
    pub kind: SankeyNodeKind,
    /// Danh mục (khi `kind` là Income / Expense); `None` cho nút gom hoặc giao dịch chưa phân loại.
    pub category_id: Option<i64>,
    pub amount: i64,
}

/// Dòng tiền từ nút `from` sang nút `to` (chỉ số trong `nodes`).
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Record)]
pub struct SankeyLink {
    pub from: u32,
    pub to: u32,
    pub amount: i64,
}

/// Dữ liệu vẽ biểu đồ dòng chảy đồng lương: nguồn thu → tổng → nơi tiêu và phần còn lại.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct Sankey {
    pub nodes: Vec<SankeyNode>,
    pub links: Vec<SankeyLink>,
    /// Tổng tiền đi qua nút giữa.
    pub total: i64,
}

/// Thứ trong tuần và số tiền chi.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Record)]
pub struct WeekdayAmount {
    /// 0 = Thứ Hai … 6 = Chủ nhật.
    pub weekday: u32,
    pub amount: i64,
}

/// Tiêu đề hay gặp nhất.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct TitleTotal {
    pub title: String,
    pub count: i64,
    pub amount: i64,
}

/// Tổng kết một khoảng thời gian.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct Wrapped {
    pub from: i64,
    pub to: i64,
    pub income: i64,
    pub expense: i64,
    pub net: i64,
    pub savings_rate: Option<i64>,
    pub transaction_count: i64,
    pub spend_days: i64,
    pub daily_average: i64,
    pub top_category: Option<CategoryTotal>,
    pub biggest_expense: Option<Transaction>,
    pub biggest_day: Option<DayAmount>,
    /// Thứ chi nhiều nhất.
    pub busiest_weekday: Option<WeekdayAmount>,
    /// Chuỗi ngày liên tiếp dài nhất không chi gì (chỉ tính đến hôm nay).
    pub longest_no_spend_streak: i64,
    pub top_title: Option<TitleTotal>,
}
