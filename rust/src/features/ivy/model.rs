use serde::{Deserialize, de::IgnoredAny};

/// Thời điểm Ivy: mili-giây, hoặc chuỗi ISO ở bản cũ.
#[derive(Debug, Clone, Deserialize)]
#[serde(untagged)]
pub enum IvyInstant {
    Millis(i64),
    Float(f64),
    Text(String),
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct IvyAccount {
    pub id: String,
    #[serde(default)]
    pub name: String,
    #[serde(default)]
    pub color: i64,
    #[serde(default = "yes")]
    pub include_in_balance: bool,
    #[serde(default)]
    pub is_deleted: bool,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct IvyCategory {
    pub id: String,
    #[serde(default)]
    pub name: String,
    #[serde(default)]
    pub color: i64,
    #[serde(default)]
    pub is_deleted: bool,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct IvyTransaction {
    pub id: String,
    pub account_id: String,
    /// `INCOME`, `EXPENSE` hoặc `TRANSFER`.
    #[serde(rename = "type")]
    pub kind: String,
    #[serde(default)]
    pub amount: f64,
    #[serde(default)]
    pub to_account_id: Option<String>,
    #[serde(default)]
    pub title: Option<String>,
    #[serde(default)]
    pub description: Option<String>,
    #[serde(default)]
    pub date_time: Option<IvyInstant>,
    #[serde(default)]
    pub category_id: Option<String>,
    #[serde(default)]
    pub loan_id: Option<String>,
    #[serde(default)]
    pub is_deleted: bool,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct IvyTag {
    pub id: String,
    #[serde(default)]
    pub name: String,
    #[serde(default)]
    pub is_deleted: bool,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct IvyTagAssociation {
    pub tag_id: String,
    pub associated_id: String,
    #[serde(default)]
    pub is_deleted: bool,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct IvyLoan {
    pub id: String,
    #[serde(default)]
    pub name: String,
    #[serde(default)]
    pub amount: f64,
    /// `BORROW` = tôi đi vay, `LEND` = tôi cho vay.
    #[serde(rename = "type")]
    pub kind: String,
    #[serde(default)]
    pub note: Option<String>,
    #[serde(default)]
    pub date_time: Option<IvyInstant>,
    #[serde(default)]
    pub is_deleted: bool,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct IvyLoanRecord {
    pub id: String,
    pub loan_id: String,
    #[serde(default)]
    pub amount: f64,
    #[serde(default)]
    pub note: Option<String>,
    #[serde(default)]
    pub date_time: Option<IvyInstant>,
    #[serde(default)]
    pub interest: bool,
    /// `INCREASE` hoặc `DECREASE` (mặc định, trả bớt).
    #[serde(default)]
    pub loan_record_type: Option<String>,
    #[serde(default)]
    pub is_deleted: bool,
}

fn yes() -> bool {
    true
}

/// File sao lưu Ivy. Chỉ khai báo trường cần dùng.
#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct IvyBackup {
    pub accounts: Vec<IvyAccount>,
    pub transactions: Vec<IvyTransaction>,
    #[serde(default)]
    pub categories: Vec<IvyCategory>,
    #[serde(default)]
    pub tags: Vec<IvyTag>,
    #[serde(default)]
    pub tag_associations: Vec<IvyTagAssociation>,
    #[serde(default)]
    pub loans: Vec<IvyLoan>,
    #[serde(default)]
    pub loan_records: Vec<IvyLoanRecord>,
    // Chưa nhập: chỉ đếm để báo cho người dùng.
    #[serde(default)]
    pub budgets: Vec<IgnoredAny>,
    #[serde(default)]
    pub planned_payment_rules: Vec<IgnoredAny>,
}

/// Kết quả nhập từ Ivy.
#[derive(Debug, Clone, Default, PartialEq, Eq, uniffi::Record)]
pub struct IvyReport {
    pub accounts_added: i64,
    pub categories_added: i64,
    pub tags_added: i64,
    pub transactions_added: i64,
    pub transfers_added: i64,
    pub debts_added: i64,
    pub debt_records_added: i64,
    /// Đã có từ lần nhập trước (nhận ra theo mã Ivy), bỏ qua.
    pub already_present: i64,
    /// Bản ghi Ivy đánh dấu đã xoá.
    pub skipped_deleted: i64,
    /// Khoản "sắp tới" Ivy sinh sẵn (không có ngày).
    pub skipped_upcoming: i64,
    /// Dòng không hợp lệ (số tiền 0, ví không tồn tại...).
    pub skipped_invalid: i64,
    pub ignored_budgets: i64,
    pub ignored_schedules: i64,
}
