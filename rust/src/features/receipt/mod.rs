//! Đọc biên lai chuyển tiền / thanh toán từ chữ OCR (ảnh chụp màn hình app ngân hàng, ví điện tử, hoá đơn).
//! Nhận chữ thô, trả về bản nháp giao dịch; việc nhận dạng chữ trên ảnh do giao diện (ML Kit) lo.

pub(crate) mod logic;
pub mod model;
