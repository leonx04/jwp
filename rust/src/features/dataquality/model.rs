/// Loại vấn đề dữ liệu.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, uniffi::Enum)]
pub enum IssueKind {
    /// Ngày quá xa trong quá khứ hoặc ở tương lai.
    BadDate,
    /// Các giao dịch cùng ví, loại, số tiền, tiêu đề, cách nhau vài phút: có thể nhập trùng.
    Duplicate,
    /// Số tiền lệch xa so với các lần cùng tiêu đề.
    Outlier,
    /// Giao dịch chưa có danh mục.
    Uncategorized,
    /// Nhãn chưa gắn vào giao dịch nào.
    UnusedTag,
}

/// Một nhóm vấn đề. `ids` là mã giao dịch, riêng `UnusedTag` là mã nhãn.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct DataIssue {
    pub kind: IssueKind,
    pub ids: Vec<i64>,
}
