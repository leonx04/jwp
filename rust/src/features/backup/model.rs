use serde::{Deserialize, de::IgnoredAny};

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
pub struct BackupData {
    #[serde(default)]
    pub accounts: Vec<OldAccount>,
    #[serde(default)]
    pub categories: Vec<OldCategory>,
    #[serde(default)]
    pub transactions: Vec<OldTransaction>,
    // Các bảng chưa có trong app mới: chỉ đếm để báo cho người dùng biết còn dữ liệu chưa nhập.
    #[serde(default)]
    pub tags: Vec<IgnoredAny>,
    #[serde(default)]
    pub schedules: Vec<IgnoredAny>,
    #[serde(default)]
    pub debts: Vec<IgnoredAny>,
    #[serde(default)]
    pub budgets: Vec<IgnoredAny>,
    #[serde(default)]
    pub goals: Vec<IgnoredAny>,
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
    pub ignored_goals: i64,
}
