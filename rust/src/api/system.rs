//! Nhập app cũ, cài đặt, hồ sơ, sao lưu, biên lai.

use super::*;

#[uniffi::export]
impl JwpCore {
    // ---- Nhập dữ liệu từ app JWP cũ ----

    /// Nhập bản sao lưu JSON của app JWP cũ. Chạy trong một transaction; nhập lại cùng file hoặc
    /// file mới hơn thì chỉ thêm phần chưa có, không nhân đôi.
    pub fn import_jwp_backup(&self, json: String) -> AppResult<ImportReport> {
        let plan = backup_logic::plan(backup_logic::parse(&json)?);
        backup::apply(&*self.state.db()?, &plan, self.state.now_ms())
    }

    // ---- Cài đặt ----

    /// Đọc một cài đặt; `None` nếu chưa đặt.
    pub fn get_setting(&self, key: String) -> AppResult<Option<String>> {
        settings::get(&*self.state.db()?, &key)
    }

    pub fn set_setting(&self, key: String, value: String) -> AppResult<()> {
        settings::set(&*self.state.db()?, &key, &value, self.state.now_ms())
    }

    // ---- Hồ sơ cài đặt ----

    /// Xuất tuỳ chọn giao diện / thông báo ra JSON (không gồm dữ liệu nhạy cảm).
    pub fn export_settings_profile(&self) -> AppResult<String> {
        profile::export(&*self.state.db()?)
    }

    /// Nhập hồ sơ cài đặt; giá trị sai hoặc khoá lạ bị bỏ qua.
    pub fn import_settings_profile(&self, json: String) -> AppResult<ProfileImportReport> {
        profile::import(&*self.state.db()?, &json, self.state.now_ms())
    }

    // ---- Sao lưu, khôi phục, xuất file ----

    /// Toàn bộ dữ liệu thành một chuỗi JSON để lưu ra file.
    pub fn export_backup(&self) -> AppResult<String> {
        snapshot::export(&*self.state.db()?, self.state.now_ms())
    }

    /// Xem trước một file sao lưu (số dòng từng bảng), chưa đụng dữ liệu hiện có.
    pub fn preview_backup(&self, json: String) -> AppResult<SnapshotPreview> {
        snapshot::preview(&*self.state.db()?, &json)
    }

    /// Khôi phục: THAY THẾ toàn bộ dữ liệu hiện có bằng nội dung file. Lỗi thì giữ nguyên dữ liệu cũ.
    pub fn restore_backup(&self, json: String) -> AppResult<RestoreReport> {
        snapshot::restore(&*self.state.db()?, &json)
    }

    /// CSV giao dịch và chuyển tiền trong `[from, to)`. `category_labels` dịch khoá danh mục mặc định.
    pub fn export_transactions_csv(
        &self,
        from: i64,
        to: i64,
        category_labels: std::collections::HashMap<String, String>,
    ) -> AppResult<String> {
        export::transactions_csv(&*self.state.db()?, from, to, &category_labels)
    }

    /// Nhập bản sao lưu của Ivy Wallet (JSON đã giải mã thành UTF-8). Nhập lại không nhân đôi.
    pub fn import_ivy_backup(&self, json: String) -> AppResult<IvyReport> {
        let backup = ivy_logic::parse(&json)?;
        ivy::import(&*self.state.db()?, &backup, self.state.now_ms())
    }

    // ---- Biên lai (OCR) ----

    /// Đọc chữ OCR của biên lai thành bản nháp giao dịch (số tiền, chiều, người nhận, ngày, mã giao dịch...).
    pub fn parse_receipt_text(&self, text: String) -> ReceiptDraft {
        receipt_logic::parse(&text, self.state.now_ms())
    }

    /// Ví khớp với chữ mô tả nguồn tiền trên biên lai.
    pub fn match_receipt_account(&self, source_text: String) -> AppResult<Option<i64>> {
        let accounts: Vec<(i64, String)> = accounts::list(&*self.state.db()?, false)?
            .into_iter()
            .map(|a| (a.id, a.name))
            .collect();
        Ok(receipt_logic::match_account(&source_text, &accounts))
    }
}
