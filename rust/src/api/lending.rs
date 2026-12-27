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

    /// Xem trước phần mỗi người khi chia đều `total` cho mình và `people` người khác (chưa ghi gì).
    pub fn preview_split(&self, total: i64, people: u32) -> AppResult<SplitBillResult> {
        let count = usize::try_from(people).unwrap_or(usize::MAX);
        let (my_share, each_share) = debt_logic::split_equal(total, count)?;
        Ok(SplitBillResult { my_share, each_share, debts_created: people })
    }

    /// Chia hoá đơn đều: phần của mình ghi thành khoản chi, phần mỗi người khác ghi thành khoản cho vay
    /// (cùng ví đã trả). Một bước lỗi thì gỡ lại những bước đã ghi.
    pub fn split_bill(&self, input: SplitBillInput) -> AppResult<SplitBillResult> {
        let people = debt_logic::clean_split_people(&input.people)?;
        let (my_share, each_share) = debt_logic::split_equal(input.total, people.len())?;
        let expense = TransactionInput {
            account_id: input.account_id,
            category_id: input.category_id,
            kind: Flow::Expense,
            amount: my_share,
            title: input.title.clone(),
            note: None,
            occurred_at: input.occurred_at,
        };
        let clean_expense = transaction_logic::clean(&expense)?;
        let now = self.state.now_ms();
        let db = self.state.db()?;
        let created = transactions::insert(&db, &expense, &clean_expense, now)?;
        let mut debt_ids = Vec::new();
        for person in &people {
            let debt = DebtInput {
                person_name: person.clone(),
                direction: crate::features::debts::model::DebtDirection::Lent,
                amount: each_share,
                title: input.title.clone(),
                occurred_at: input.occurred_at,
                due_date: input.due_date.clone(),
                note: None,
                account_id: Some(input.account_id),
            };
            let made = debt_logic::clean_debt(&debt)
                .and_then(|clean| debts::create(&db, &debt, &clean, now, self.today()));
            match made {
                Ok(view) => debt_ids.push(view.debt.id),
                Err(error) => {
                    // Gỡ lại để không để dở dang: khoản chi và các khoản cho vay đã ghi
                    for id in debt_ids {
                        let _ = debts::delete_debt(&db, id);
                    }
                    let _ = transactions::delete(&db, created.id);
                    return Err(error);
                }
            }
        }
        Ok(SplitBillResult {
            my_share,
            each_share,
            debts_created: u32::try_from(debt_ids.len()).unwrap_or(0),
        })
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

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use crate::{
        core::db,
        features::{
            accounts::model::{AccountInput, AccountKind},
            transactions::model::TransactionFilter,
        },
    };

    fn core_with_wallet(balance: i64) -> (JwpCore, i64) {
        let core = JwpCore { state: AppState::new(db::open_in_memory().unwrap()) };
        let wallet = core
            .create_account(AccountInput {
                name: "Ví".into(),
                kind: AccountKind::Cash,
                initial_balance: balance,
                color: None,
                include_in_total: true,
                credit_limit: None,
                statement_day: None,
                due_day: None,
                payment_account_id: None,
                icon: None,
            })
            .unwrap();
        (core, wallet.id)
    }

    fn bill(account_id: i64, total: i64, people: &[&str]) -> SplitBillInput {
        SplitBillInput {
            title: "Lẩu".into(),
            total,
            account_id,
            category_id: None,
            occurred_at: 1_800_000_000_000,
            people: people.iter().map(|p| (*p).to_owned()).collect(),
            due_date: None,
        }
    }

    #[test]
    fn split_bill_records_my_share_and_loans() {
        let (core, wallet) = core_with_wallet(1_000_000);
        let result = core.split_bill(bill(wallet, 300_001, &["Lan", "Minh"])).unwrap();
        assert_eq!((result.my_share, result.each_share, result.debts_created), (100_001, 100_000, 2));
        // Ví giảm đủ cả hoá đơn; thống kê chi chỉ có phần của mình
        assert_eq!(core.total_balance().unwrap(), 1_000_000 - 300_001);
        let summary = core.flow_summary(0, 4_000_000_000_000).unwrap();
        assert_eq!(summary.expense, 100_001);
        let debts = core.list_debts(DebtStatusFilter::Open).unwrap();
        assert_eq!(debts.len(), 2);
        assert!(debts.iter().all(|d| d.outstanding == 100_000));
    }

    #[test]
    fn split_bill_failure_leaves_nothing_behind() {
        let (core, wallet) = core_with_wallet(1_000_000);
        // Ví không tồn tại: không được để lại khoản chi hay khoản nợ nào
        assert!(core.split_bill(bill(wallet + 99, 300_000, &["Lan"])).is_err());
        // Hạn sai định dạng làm khoản nợ đầu tiên lỗi, khoản chi đã ghi phải được gỡ
        let mut bad = bill(wallet, 300_000, &["Lan"]);
        bad.due_date = Some("không phải ngày".into());
        assert!(core.split_bill(bad).is_err());
        assert_eq!(core.total_balance().unwrap(), 1_000_000);
        assert!(core.list_transactions(TransactionFilter::default()).unwrap().is_empty());
        assert!(core.list_debts(DebtStatusFilter::All).unwrap().is_empty());
    }
}
