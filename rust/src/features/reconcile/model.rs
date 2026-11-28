/// Loại nguyên nhân có thể gây lệch số dư.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, uniffi::Enum)]
pub enum HintKind {
    /// Một khoản ghi hai lần gần nhau, đúng bằng chênh lệch.
    Duplicate,
    /// Một khoản ghi nhầm loại thu/chi (chênh lệch bằng hai lần khoản đó).
    WrongType,
    /// Khoản cùng số tiền đang nằm ở ví khác, có thể thuộc ví này.
    WrongWallet,
    /// Chênh lệch khớp một mức phí ngân hàng hay gặp mà chưa ghi.
    Fee,
    /// Không tìm thấy nguyên nhân: nên ghi điều chỉnh số dư.
    Missing,
}

/// Một gợi ý nguyên nhân.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct ReconcileHint {
    pub kind: HintKind,
    /// Giao dịch liên quan (bấm để mở), nếu có.
    pub transaction_id: Option<i64>,
    /// Số tiền liên quan.
    pub amount: i64,
}

/// Kết quả đối chiếu một ví.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct ReconcileResult {
    /// Số dư trong app.
    pub app_balance: i64,
    /// Số dư thật nhập vào.
    pub real_balance: i64,
    /// `real_balance - app_balance`: dương = app đang thiếu tiền, âm = app đang thừa.
    pub diff: i64,
    pub hints: Vec<ReconcileHint>,
}

/// Số dư thật người dùng nhập cho một ví.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Record)]
pub struct WalletBalance {
    pub account_id: i64,
    pub real_balance: i64,
}

/// Tình trạng đối chiếu định kỳ.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Record)]
pub struct CheckupStatus {
    /// Số ngày từ lần đối chiếu gần nhất; `None` = chưa đối chiếu lần nào.
    pub days_since: Option<u32>,
    /// Đến lúc nhắc (đã quá hạn và không đang hoãn).
    pub due: bool,
}
