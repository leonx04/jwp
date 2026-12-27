//! Ví, danh mục, nhãn, giao dịch, chuyển tiền.

use super::*;

#[uniffi::export]
impl JwpCore {
    // ---- Ví ----

    pub fn list_accounts(&self, include_archived: bool) -> AppResult<Vec<Account>> {
        accounts::list(&*self.state.db()?, include_archived)
    }

    pub fn create_account(&self, input: AccountInput) -> AppResult<Account> {
        let clean = account_logic::clean(&input)?;
        accounts::insert(
            &*self.state.db()?,
            input.kind,
            &clean,
            input.include_in_total,
            self.state.now_ms(),
        )
    }

    pub fn update_account(&self, id: i64, input: AccountInput) -> AppResult<Account> {
        let clean = account_logic::clean(&input)?;
        accounts::update(
            &*self.state.db()?,
            id,
            input.kind,
            &clean,
            input.include_in_total,
            self.state.now_ms(),
        )
    }

    pub fn get_account(&self, id: i64) -> AppResult<Account> {
        accounts::get(&*self.state.db()?, id)
    }

    /// Đặt thứ tự hiển thị của ví theo danh sách `ids`; ví không nêu xếp sau.
    pub fn reorder_accounts(&self, ids: Vec<i64>) -> AppResult<()> {
        accounts::reorder(&*self.state.db()?, &ids, self.state.now_ms())
    }

    /// Lưu trữ hoặc bỏ lưu trữ ví (không xoá để giữ lịch sử).
    pub fn archive_account(&self, id: i64, archived: bool) -> AppResult<Account> {
        accounts::set_archived(&*self.state.db()?, id, archived, self.state.now_ms())
    }

    /// Tổng số dư các ví được tính vào tổng.
    pub fn total_balance(&self) -> AppResult<i64> {
        account_logic::total_balance(&accounts::list(&*self.state.db()?, false)?)
    }

    // ---- Ảnh đính kèm ----

    /// Các ảnh đính kèm của một giao dịch, cũ trước.
    pub fn list_attachments(&self, transaction_id: i64) -> AppResult<Vec<Attachment>> {
        attachments::list(&*self.state.db()?, transaction_id)
    }

    /// Gắn file ảnh (đã được app sao chép vào thư mục riêng) vào giao dịch; tối đa 5 ảnh mỗi giao dịch.
    pub fn add_attachment(&self, transaction_id: i64, file_name: String) -> AppResult<Attachment> {
        attachments::add(&*self.state.db()?, transaction_id, &file_name, self.state.now_ms())
    }

    /// Bỏ một ảnh; trả về tên file để app xoá file.
    pub fn remove_attachment(&self, id: i64) -> AppResult<String> {
        attachments::remove(&*self.state.db()?, id)
    }

    /// Mọi tên file ảnh còn được dùng, để app dọn file mồ côi.
    pub fn list_attachment_files(&self) -> AppResult<Vec<String>> {
        attachments::all_file_names(&*self.state.db()?)
    }

    // ---- Danh mục ----

    pub fn list_categories(&self, include_archived: bool) -> AppResult<Vec<Category>> {
        categories::list(&*self.state.db()?, include_archived)
    }

    pub fn create_category(&self, input: CategoryInput) -> AppResult<Category> {
        categories::insert(
            &*self.state.db()?,
            &input.name,
            input.kind,
            input.color.as_deref(),
            input.icon.as_deref(),
            self.state.now_ms(),
        )
    }

    pub fn update_category(&self, id: i64, input: CategoryInput) -> AppResult<Category> {
        categories::update(
            &*self.state.db()?,
            id,
            &input.name,
            input.color.as_deref(),
            input.icon.as_deref(),
            self.state.now_ms(),
        )
    }

    /// Sắp xếp lại các danh mục cùng chiều theo thứ tự `ids`.
    pub fn reorder_categories(&self, kind: Flow, ids: Vec<i64>) -> AppResult<()> {
        categories::reorder(&*self.state.db()?, kind, &ids, self.state.now_ms())
    }

    pub fn archive_category(&self, id: i64, archived: bool) -> AppResult<Category> {
        categories::set_archived(&*self.state.db()?, id, archived, self.state.now_ms())
    }

    // ---- Tag ----

    pub fn list_tags(&self) -> AppResult<Vec<Tag>> {
        tags::list(&*self.state.db()?)
    }

    pub fn create_tag(&self, input: TagInput) -> AppResult<Tag> {
        let clean = tag_logic::clean(&input)?;
        tags::insert(&*self.state.db()?, &clean, self.state.now_ms())
    }

    pub fn update_tag(&self, id: i64, input: TagInput) -> AppResult<Tag> {
        let clean = tag_logic::clean(&input)?;
        tags::update(&*self.state.db()?, id, &clean, self.state.now_ms())
    }

    pub fn delete_tag(&self, id: i64) -> AppResult<()> {
        tags::delete(&*self.state.db()?, id)
    }

    /// Mã các tag đang gắn vào một giao dịch.
    pub fn transaction_tag_ids(&self, transaction_id: i64) -> AppResult<Vec<i64>> {
        tags::ids_of(&*self.state.db()?, transaction_id)
    }

    /// Đặt đúng tập tag cho giao dịch (thay toàn bộ).
    pub fn set_transaction_tags(&self, transaction_id: i64, tag_ids: Vec<i64>) -> AppResult<()> {
        let conn = self.state.db()?;
        transactions::get(&conn, transaction_id)?; // báo not_found nếu giao dịch không tồn tại
        tags::set_for_transaction(&conn, transaction_id, &tag_ids)
    }

    // ---- Giao dịch ----

    pub fn list_transactions(&self, filter: TransactionFilter) -> AppResult<Vec<Transaction>> {
        transactions::list(&*self.state.db()?, &filter)
    }

    pub fn create_transaction(&self, input: TransactionInput) -> AppResult<Transaction> {
        let clean = transaction_logic::clean(&input)?;
        transactions::insert(&*self.state.db()?, &input, &clean, self.state.now_ms())
    }

    pub fn update_transaction(&self, id: i64, input: TransactionInput) -> AppResult<Transaction> {
        let clean = transaction_logic::clean(&input)?;
        transactions::update(&*self.state.db()?, id, &input, &clean, self.state.now_ms())
    }

    pub fn get_transaction(&self, id: i64) -> AppResult<Transaction> {
        transactions::get(&*self.state.db()?, id)
    }

    pub fn delete_transaction(&self, id: i64) -> AppResult<()> {
        transactions::delete(&*self.state.db()?, id)
    }

    /// Đưa số dư ví về đúng `target_balance` bằng một giao dịch bù chênh lệch.
    /// Trả `None` nếu số dư đã khớp.
    pub fn adjust_balance(
        &self,
        account_id: i64,
        target_balance: i64,
        occurred_at: i64,
    ) -> AppResult<Option<Transaction>> {
        transactions::adjust_balance(
            &*self.state.db()?,
            account_id,
            target_balance,
            occurred_at,
            self.state.now_ms(),
        )
    }

    /// Tổng thu/chi trong `[from, to)` (UTC ms); bỏ qua điều chỉnh số dư.
    pub fn flow_summary(&self, from: i64, to: i64) -> AppResult<FlowSummary> {
        transactions::summary(&*self.state.db()?, from, to)
    }

    // ---- Chuyển tiền ----

    pub fn list_transfers(&self, filter: TransferFilter) -> AppResult<Vec<Transfer>> {
        transfers::list(&*self.state.db()?, &filter)
    }

    pub fn create_transfer(&self, input: TransferInput) -> AppResult<Transfer> {
        let clean = transfer_logic::clean(&input)?;
        transfers::insert(&*self.state.db()?, &input, &clean, self.state.now_ms())
    }

    pub fn update_transfer(&self, id: i64, input: TransferInput) -> AppResult<Transfer> {
        let clean = transfer_logic::clean(&input)?;
        transfers::update(&*self.state.db()?, id, &input, &clean, self.state.now_ms())
    }

    pub fn get_transfer(&self, id: i64) -> AppResult<Transfer> {
        transfers::get(&*self.state.db()?, id)
    }

    pub fn delete_transfer(&self, id: i64) -> AppResult<()> {
        transfers::delete(&*self.state.db()?, id)
    }

    /// Các cặp ví hay chuyển nhất, để gợi ý nhanh.
    pub fn frequent_transfer_pairs(&self, limit: Option<u32>) -> AppResult<Vec<TransferPair>> {
        transfers::frequent_pairs(&*self.state.db()?, limit.unwrap_or(DEFAULT_PAIR_LIMIT))
    }
}
