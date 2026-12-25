use serde::Deserialize;

/// Dấu hiệu nhận biết file sao lưu của app JWP cũ (`"app": "JWP"`).
pub const BACKUP_APP: &str = "JWP";

/// Phiên bản định dạng file cũ cao nhất mà bản này đọc được.
pub const MAX_SCHEMA_VERSION: i64 = 1;

/// File sao lưu của app JWP cũ. Chỉ khai báo trường cần dùng; trường lạ bị bỏ qua.
#[derive(Debug, Deserialize)]
pub struct JwpBackup {
    pub app: String,
    #[serde(rename = "schemaVersion")]
    pub schema_version: i64,
    #[serde(default)]
    pub data: BackupData,
}

#[derive(Debug, Default, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct BackupData {
    #[serde(default)]
    pub accounts: Vec<OldAccount>,
    #[serde(default)]
    pub categories: Vec<OldCategory>,
    #[serde(default)]
    pub transactions: Vec<OldTransaction>,
    #[serde(default)]
    pub tags: Vec<OldTag>,
    #[serde(default)]
    pub transaction_tags: Vec<OldTransactionTag>,
    #[serde(default)]
    pub schedules: Vec<OldSchedule>,
    #[serde(default)]
    pub schedule_occurrences: Vec<OldOccurrence>,
    #[serde(default)]
    pub people: Vec<OldPerson>,
    #[serde(default)]
    pub debts: Vec<OldDebt>,
    #[serde(default)]
    pub debt_records: Vec<OldDebtRecord>,
    #[serde(default)]
    pub budgets: Vec<OldBudget>,
    #[serde(default)]
    pub goals: Vec<OldGoal>,
}

#[derive(Debug, Deserialize)]
pub struct OldTag {
    pub id: String,
    pub name: String,
    pub color: Option<String>,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct OldTransactionTag {
    pub transaction_id: String,
    pub tag_id: String,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct OldSchedule {
    pub id: String,
    #[serde(rename = "type")]
    pub kind: String,
    pub amount: i64,
    pub is_estimate: Option<bool>,
    pub account_id: String,
    pub category_id: Option<String>,
    pub title: Option<String>,
    pub note: Option<String>,
    pub start_date: String,
    pub frequency: String,
    pub interval: Option<i64>,
    /// Văn bản các thứ trong tuần, vd `1,3,5`.
    pub weekdays: Option<String>,
    pub month_day: Option<i64>,
    pub weekend_rule: Option<String>,
    pub end_type: Option<String>,
    pub end_date: Option<String>,
    pub end_count: Option<i64>,
    pub auto_post: Option<bool>,
    pub remind_days_before: Option<i64>,
    pub remind_time: Option<String>,
    pub active: Option<bool>,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct OldOccurrence {
    pub schedule_id: String,
    pub due_date: String,
    pub status: String,
    pub new_date: Option<String>,
    pub amount: Option<i64>,
    pub transaction_id: Option<String>,
}

#[derive(Debug, Deserialize)]
pub struct OldPerson {
    pub id: String,
    pub name: String,
    pub phone: Option<String>,
    pub note: Option<String>,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct OldDebt {
    pub id: String,
    pub person_id: String,
    pub direction: String,
    pub amount: i64,
    pub title: Option<String>,
    pub date: i64,
    pub due_date: Option<String>,
    pub note: Option<String>,
    pub account_id: Option<String>,
    pub transaction_id: Option<String>,
    pub closed_at: Option<i64>,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct OldDebtRecord {
    pub id: String,
    pub debt_id: String,
    #[serde(rename = "type")]
    pub kind: String,
    pub amount: i64,
    pub date: i64,
    pub note: Option<String>,
    pub account_id: Option<String>,
    pub transaction_id: Option<String>,
}

/// Mục tiêu tiết kiệm của app cũ.
#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct OldGoal {
    pub id: String,
    pub name: String,
    pub target_amount: i64,
    pub account_id: Option<String>,
    #[serde(default)]
    pub saved_amount: i64,
    pub deadline: Option<String>,
    pub icon: Option<String>,
    pub color: Option<String>,
    pub note: Option<String>,
}

/// Ngân sách của app cũ. `categoryIds` / `accountIds` là chuỗi mã ngăn bằng dấu phẩy.
#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct OldBudget {
    pub id: String,
    pub name: String,
    pub amount: i64,
    pub category_ids: Option<String>,
    pub account_ids: Option<String>,
    pub start_day: Option<i64>,
    pub weekend_rule: Option<String>,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct OldAccount {
    pub id: String,
    pub name: String,
    pub color: Option<String>,
    pub include_in_balance: Option<bool>,
    pub archived: Option<bool>,
    /// Ví trả sau / thẻ tín dụng.
    pub is_credit: Option<bool>,
    /// Khoá biểu tượng của app cũ, ví dụ `bank:TPB` (logo ngân hàng / ví điện tử).
    pub icon: Option<String>,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct OldCategory {
    pub id: String,
    pub name: String,
    pub color: Option<String>,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct OldTransaction {
    pub id: String,
    /// `income`, `expense` hoặc `transfer`.
    #[serde(rename = "type")]
    pub kind: String,
    pub amount: i64,
    pub account_id: String,
    /// Chỉ có khi là chuyển tiền: ví nhận.
    pub to_account_id: Option<String>,
    pub category_id: Option<String>,
    pub title: Option<String>,
    pub note: Option<String>,
    /// Thời điểm xảy ra, mili-giây UTC.
    pub date: i64,
    /// Giao dịch con (vd phí chuyển khoản) trỏ về lần chuyển tiền cha.
    pub parent_id: Option<String>,
    pub is_adjustment: Option<bool>,
}

/// Kết quả một lần nhập, trả về cho Kotlin để hiển thị.
#[derive(Debug, Clone, Default, PartialEq, Eq, uniffi::Record)]
pub struct ImportReport {
    pub accounts_added: i64,
    pub accounts_existing: i64,
    pub categories_added: i64,
    pub categories_existing: i64,
    pub transactions_added: i64,
    pub transactions_existing: i64,
    pub transfers_added: i64,
    pub transfers_existing: i64,
    /// Giao dịch phí chuyển khoản đã gộp vào lần chuyển tiền tương ứng.
    pub fees_merged: i64,
    /// Dòng bỏ qua vì không hợp lệ (số tiền 0, ví không tồn tại...).
    pub skipped_invalid: i64,
    /// Danh mục mặc định chưa dùng đã được ẩn đi vì đã có danh mục nhập từ app cũ.
    pub default_categories_hidden: i64,
    // Dữ liệu trong file mà app mới chưa hỗ trợ (chưa nhập, file gốc vẫn còn nguyên).
    pub ignored_tags: i64,
    pub ignored_schedules: i64,
    pub ignored_debts: i64,
    pub ignored_budgets: i64,
    // Các phần đã nhập thêm (app mới hỗ trợ).
    pub tags_added: i64,
    pub schedules_added: i64,
    pub people_added: i64,
    pub debts_added: i64,
    pub budgets_added: i64,
    pub goals_added: i64,
}
