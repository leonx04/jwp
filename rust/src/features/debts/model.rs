use crate::core::sql_enum::sql_enum;

sql_enum! {
    /// Chiều của khoản nợ: `Lent` = tôi cho vay (họ nợ tôi), `Borrowed` = tôi đi vay (tôi nợ họ).
    #[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, uniffi::Enum)]
    pub enum DebtDirection {
        Lent => "lent",
        Borrowed => "borrowed",
    }
}

sql_enum! {
    /// Loại lần ghi: trả bớt gốc, vay / cho vay thêm, hoặc cộng tiền lãi vào số nợ.
    #[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, uniffi::Enum)]
    pub enum DebtRecordType {
        Repay => "repay",
        Increase => "increase",
        Interest => "interest",
    }
}

/// Một người trong sổ nợ.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct Person {
    pub id: i64,
    pub name: String,
    pub phone: Option<String>,
    pub note: Option<String>,
}

/// Một khoản nợ.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct Debt {
    pub id: i64,
    pub person_id: i64,
    pub person_name: String,
    pub direction: DebtDirection,
    /// Số tiền gốc ban đầu (đồng).
    pub amount: i64,
    pub title: String,
    /// Ngày phát sinh, UTC ms.
    pub occurred_at: i64,
    /// Hạn trả `YYYY-MM-DD`.
    pub due_date: Option<String>,
    pub note: Option<String>,
    /// Ví liên kết: tiền đi ra / vào ví này khi ghi nợ.
    pub account_id: Option<i64>,
    /// Thời điểm tất toán; `None` = còn nợ.
    pub closed_at: Option<i64>,
}

/// Một lần ghi của khoản nợ.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct DebtRecord {
    pub id: i64,
    pub debt_id: i64,
    pub kind: DebtRecordType,
    pub amount: i64,
    pub occurred_at: i64,
    pub note: Option<String>,
    pub account_id: Option<i64>,
}

/// Khoản nợ kèm số liệu tính được.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct DebtView {
    pub debt: Debt,
    /// Tổng đã trả bớt.
    pub repaid: i64,
    /// Tổng vay / cho vay thêm.
    pub increased: i64,
    /// Tổng tiền lãi đã cộng.
    pub interest: i64,
    /// Còn nợ = gốc + thêm + lãi − đã trả.
    pub outstanding: i64,
    /// Còn nợ và đã quá hạn (so với hôm nay).
    pub overdue: bool,
}

/// Chi tiết một khoản nợ.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct DebtDetail {
    pub view: DebtView,
    /// Các lần ghi, cũ nhất trước.
    pub records: Vec<DebtRecord>,
}

/// Dữ liệu tạo khoản nợ.
#[derive(Debug, Clone, uniffi::Record)]
pub struct DebtInput {
    /// Tên người; chưa có thì tạo mới (không phân biệt dấu / hoa thường).
    pub person_name: String,
    pub direction: DebtDirection,
    pub amount: i64,
    #[uniffi(default = "")]
    pub title: String,
    pub occurred_at: i64,
    #[uniffi(default = None)]
    pub due_date: Option<String>,
    #[uniffi(default = None)]
    pub note: Option<String>,
    /// Có ví thì ghi giao dịch làm đổi số dư ví (không tính vào thống kê thu chi).
    #[uniffi(default = None)]
    pub account_id: Option<i64>,
}

/// Dữ liệu một lần ghi.
#[derive(Debug, Clone, uniffi::Record)]
pub struct DebtRecordInput {
    pub debt_id: i64,
    pub kind: DebtRecordType,
    pub amount: i64,
    pub occurred_at: i64,
    #[uniffi(default = None)]
    pub note: Option<String>,
    /// Ví liên kết (bỏ qua với tiền lãi: lãi chỉ cộng vào số nợ).
    #[uniffi(default = None)]
    pub account_id: Option<i64>,
}

/// Tổng hợp toàn sổ nợ (chỉ các khoản còn nợ).
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Record)]
pub struct DebtSummary {
    /// Người khác đang nợ tôi.
    pub lent_outstanding: i64,
    /// Tôi đang nợ người khác.
    pub borrowed_outstanding: i64,
    pub open_count: u32,
    pub overdue_count: u32,
}

/// Bộ lọc danh sách khoản nợ.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum DebtStatusFilter {
    Open,
    Closed,
    All,
}
