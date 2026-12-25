//! Sổ nợ, khoản vay, ví trả sau, kiểm tra và đối chiếu dữ liệu.

use super::*;

#[uniffi::export]
impl JwpCore {
    // ---- Sổ nợ ----

    pub fn list_people(&self) -> AppResult<Vec<Person>> {
        debts::list_people(&*self.state.db()?)
    }

    pub fn list_debts(&self, filter: DebtStatusFilter) -> AppResult<Vec<DebtView>> {
        debts::list(&*self.state.db()?, filter, self.today())
    }

    pub fn get_debt(&self, id: i64) -> AppResult<DebtDetail> {
        debts::detail(&*self.state.db()?, id, self.today())
    }

    pub fn create_debt(&self, input: DebtInput) -> AppResult<DebtView> {
        let clean = debt_logic::clean_debt(&input)?;
        debts::create(
            &*self.state.db()?,
            &input,
            &clean,
            self.state.now_ms(),
            self.today(),
        )
    }

    /// Ghi một lần trả bớt / vay thêm / tiền lãi.
    pub fn add_debt_record(&self, input: DebtRecordInput) -> AppResult<DebtView> {
        let clean = debt_logic::clean_record(&input)?;
        debts::add_record(
            &*self.state.db()?,
            &input,
            &clean,
            self.state.now_ms(),
            self.today(),
        )
    }

    pub fn delete_debt_record(&self, record_id: i64) -> AppResult<DebtView> {
        debts::delete_record(
            &*self.state.db()?,
            record_id,
            self.state.now_ms(),
            self.today(),
        )
    }

    pub fn delete_debt(&self, id: i64) -> AppResult<()> {
        debts::delete_debt(&*self.state.db()?, id)
    }

    pub fn debt_summary(&self) -> AppResult<DebtSummary> {
        debts::summary(&*self.state.db()?, self.today())
    }

    // ---- Máy tính khoản vay ----

    /// Lịch trả nợ theo phương pháp đã chọn (không lưu gì).
    pub fn loan_schedule(&self, input: LoanInput) -> AppResult<LoanSchedule> {
        loan_logic::schedule(&input)
    }

    // ---- Ví trả sau ----

    /// Tình trạng sao kê, hạn thanh toán và mức dùng hạn mức của các ví trả sau.
    pub fn credit_statuses(&self) -> AppResult<Vec<CreditStatus>> {
        credit::statuses(&*self.state.db()?, self.today())
    }

    /// Tự nhập số phải trả của kỳ sao kê gần nhất; `None` để quay về số tính từ giao dịch.
    pub fn set_credit_statement_amount(
        &self,
        account_id: i64,
        amount: Option<i64>,
    ) -> AppResult<CreditStatus> {
        let now = self.state.now_ms();
        credit::set_statement_amount(&*self.state.db()?, account_id, amount, self.today(), now)
    }

    // ---- Kiểm tra dữ liệu & đối chiếu ----

    /// Tìm các chỗ lẫn lộn trong dữ liệu (ngày sai, trùng, bất thường, chưa phân loại, nhãn không dùng).
    pub fn check_data(&self) -> AppResult<Vec<DataIssue>> {
        dataquality::check(&*self.state.db()?, self.state.now_ms())
    }

    /// Đối chiếu số dư thật của một ví với số dư trong app và gợi ý nguyên nhân lệch.
    pub fn reconcile_account(
        &self,
        account_id: i64,
        real_balance: i64,
    ) -> AppResult<ReconcileResult> {
        reconcile::reconcile(
            &*self.state.db()?,
            account_id,
            real_balance,
            self.state.now_ms(),
        )
    }
}
