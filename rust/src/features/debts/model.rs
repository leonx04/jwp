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

/// Chia hoá đơn đều cho mình và những người cùng ăn. Mình đã trả cả hoá đơn từ `account_id`.
#[derive(Debug, Clone, uniffi::Record)]
pub struct SplitBillInput {
    pub title: String,
    /// Tổng hoá đơn.
    pub total: i64,
    /// Ví đã trả.
    pub account_id: i64,
    #[uniffi(default = None)]
    pub category_id: Option<i64>,
    pub occurred_at: i64,
    /// Tên những người khác cùng chia (không gồm mình).
    pub people: Vec<String>,
    /// Hạn họ trả lại (`YYYY-MM-DD`).
    #[uniffi(default = None)]
    pub due_date: Option<String>,
}

/// Kết quả chia hoá đơn.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Record)]
pub struct SplitBillResult {
    /// Phần của mình (ghi thành khoản chi).
    pub my_share: i64,
    /// Phần mỗi người khác (ghi thành khoản cho vay).
    pub each_share: i64,
    pub debts_created: u32,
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

/// Trạng thái một kỳ trả góp.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum InstallmentState {
    /// Đã trả đủ (theo tổng đã trả của khoản nợ).
    Paid,
    /// Chưa trả, chưa đến hạn.
    Pending,
    /// Chưa trả và đã quá hạn.
    Overdue,
}

/// Một kỳ trả góp.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct Installment {
    /// Kỳ thứ mấy (từ 1).
    pub number: u32,
    /// `YYYY-MM-DD`.
    pub due_date: String,
    pub amount: i64,
    pub state: InstallmentState,
}

/// Dữ liệu tạo hoặc đổi kế hoạch trả góp.
#[derive(Debug, Clone, uniffi::Record)]
pub struct DebtPlanInput {
    pub debt_id: i64,
    /// Số kỳ (1–360).
    pub installments: u32,
    /// Hạn của kỳ đầu `YYYY-MM-DD`; các kỳ sau cách nhau một tháng.
    pub first_due: String,
    /// Số tiền mỗi kỳ; kỳ cuối gom phần còn lại.
    pub amount_each: i64,
}

/// Kế hoạch trả góp kèm các kỳ đã tính.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct DebtPlan {
    pub debt_id: i64,
    pub installments: u32,
    pub first_due: String,
    pub amount_each: i64,
    pub rows: Vec<Installment>,
    pub paid_count: u32,
    pub overdue_count: u32,
    /// Hạn và số tiền của kỳ chưa trả đầu tiên.
    pub next_due: Option<String>,
    pub next_amount: Option<i64>,
}

/// Một kỳ trả góp chưa trả của một khoản nợ còn mở, dùng cho nhắc nhở và "cần chi đến kỳ lương".
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct DueInstallment {
    pub debt_id: i64,
    pub person_name: String,
    pub direction: DebtDirection,
    pub number: u32,
    pub due_date: String,
    pub amount: i64,
    pub overdue: bool,
}

/// Gợi ý biến một giao dịch có sẵn thành khoản nợ.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct DebtSuggestion {
    pub transaction_id: i64,
    pub person_name: String,
    pub direction: DebtDirection,
    pub amount: i64,
    pub title: String,
    pub occurred_at: i64,
    pub account_id: i64,
}
