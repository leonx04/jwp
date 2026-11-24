use crate::core::flow::Flow;

/// Bản nháp giao dịch đọc từ biên lai. Mọi trường chỉ là gợi ý để điền sẵn vào form; người dùng xác nhận.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct ReceiptDraft {
    /// Số tiền chính (đồng, > 0).
    pub amount: Option<i64>,
    /// Chi hay thu; `None` nếu không đoán được.
    pub kind: Option<Flow>,
    /// Người nhận (khoản chi), người chuyển (khoản thu) hoặc cửa hàng.
    pub counterparty: Option<String>,
    /// Nội dung chuyển khoản / lời nhắn.
    pub content: Option<String>,
    /// Thời điểm giao dịch (UTC ms); `None` nếu không đọc được ngày.
    pub occurred_at: Option<i64>,
    /// Mã giao dịch / số tham chiếu, dùng để chống nhập trùng.
    pub transaction_ref: Option<String>,
    /// Phí giao dịch (0 = miễn phí).
    pub fee: Option<i64>,
    /// Chữ mô tả nguồn tiền ("Techcombank", "Ví MoMo") để khớp với ví của người dùng.
    pub source_text: Option<String>,
    /// Trả bằng ví trả sau (SPayLater, Ví trả sau MoMo...).
    pub pay_later: bool,
    /// Nạp / rút tiền giữa ví điện tử và ngân hàng (thực chất là chuyển giữa hai ví của mình).
    pub top_up: bool,
    /// Độ tin cậy của số tiền, 0–100.
    pub confidence: u32,
}
