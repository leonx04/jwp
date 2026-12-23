//! Giao diện công khai cho Kotlin (UniFFI). Lớp mỏng: kiểm tra đầu vào (logic) rồi gọi repo.
//!
//! Mọi hàm ở đây chạy đồng bộ; phía Kotlin gọi từ luồng nền (`Dispatchers.IO`),
//! không bao giờ gọi trên luồng giao diện.

use std::{path::Path, sync::Arc};

use crate::{
    core::{
        calendar::{Date, local_date},
        db,
        error::AppResult,
        flow::Flow,
        money::{self, parse_signed_amount},
        state::AppState,
    },
    features::{
        accounts::{
            logic as account_logic,
            model::{Account, AccountInput},
            repo as accounts,
        },
        ask::{
            logic as ask_logic,
            model::{Answer, AskKind},
            repo as ask_repo,
        },
        backup::{logic as backup_logic, model::ImportReport, repo as backup},
        budgets::{
            alerts as budget_alerts,
            logic as budget_logic,
            model::{Budget, BudgetAlert, BudgetInput, BudgetProgress},
            repo as budgets,
        },
        categories::{
            model::{Category, CategoryInput},
            repo as categories,
        },
        categorize::{
            model::{CategoryAssignment, CategoryChange, CategorySuggestion, MixedGroup, UncategorizedGroup},
            repo as categorize,
        },
        credit::{model::CreditStatus, repo as credit},
        dataquality::{model::DataIssue, repo as dataquality},
        debts::{
            logic as debt_logic,
            model::{
                DebtDetail, DebtInput, DebtPlan, DebtPlanInput, DebtRecordInput, DebtStatusFilter,
                DebtSuggestion, DebtSummary, DebtView, DueInstallment, Person,
            },
            plan as debt_plan,
            repo as debts,
            suggest as debt_suggest,
        },
        detection::{model::RecurringSuggestion, repo as detection},
        export::repo as export,
        forecast::{
            model::{CashflowForecast, SafeToSpend},
            repo as forecast,
        },
        frequent::{model::FrequentEntry, repo as frequent},
        fuel::{
            logic as fuel_logic,
            model::{FuelInput, FuelLog, FuelStats, LastFuel},
            repo as fuel,
        },
        goals::{
            logic as goal_logic,
            model::{Goal, GoalInput, GoalView},
            repo as goals,
        },
        ivy::{logic as ivy_logic, model::IvyReport, repo as ivy},
        items::{
            logic as item_logic,
            model::{ItemPurchase, ItemSort, LineItem, ParsedItems, PurchasedItem},
            repo as items,
        },
        loans::{
            logic as loan_logic,
            model::{LoanInput, LoanSchedule},
        },
        quickadd::{logic as quickadd_logic, model::QuickEntry},
        receipt::{logic as receipt_logic, model::ReceiptDraft},
        reconcile::{
            checkup,
            model::{CheckupStatus, ReconcileResult, WalletBalance},
            repo as reconcile,
        },
        salary::{
            logic as salary_logic,
            model::{NetBreakdown, Projection, ProjectionInput},
        },
        schedules::{
            logic as schedule_logic,
            model::{Reminder, Schedule, ScheduleInput, ScheduledItem},
            repo as schedules,
        },
        paycycle::{
            envelopes as pay_envelopes,
            model::{CycleOverview, Envelope, EnvelopeInput, EnvelopeSuggestion},
            repo as paycycle,
        },
        profile::{repo as profile, repo::ProfileImportReport},
        settings::repo as settings,
        snapshot::{
            model::{RestoreReport, SnapshotPreview},
            repo as snapshot,
        },
        reports::{
            model::{MonthReport, Sankey, Wrapped},
            repo as reports,
        },
        stats::{
            model::{CategoryTotal, MonthTotal},
            repo as stats,
        },
        suggestions::{model::TitleSuggestion, repo as suggestions},
        tags::{
            logic as tag_logic,
            model::{Tag, TagInput},
            repo as tags,
        },
        tet::{
            logic as tet_logic,
            model::{TetPlan, TetSpend},
            repo as tet,
        },
        transactions::{
            logic as transaction_logic,
            model::{FlowSummary, Transaction, TransactionFilter, TransactionInput},
            repo as transactions,
        },
        transfers::{
            logic as transfer_logic,
            model::{Transfer, TransferFilter, TransferInput, TransferPair},
            repo as transfers,
        },
    },
};

/// Số cặp ví gợi ý mặc định khi chuyển tiền.
const DEFAULT_PAIR_LIMIT: u32 = 5;

/// Lõi ứng dụng: giữ kết nối SQLite và đồng hồ. Tạo một lần khi app khởi động.
#[derive(uniffi::Object)]
pub struct JwpCore {
    state: AppState,
}

#[uniffi::export]
impl JwpCore {
    /// Mở (hoặc tạo) file dữ liệu tại `db_path` và chạy các migration còn thiếu.
    #[uniffi::constructor]
    pub fn open(db_path: String) -> AppResult<Arc<Self>> {
        let conn = db::open(Path::new(&db_path))?;
        // Điền lại khoá tìm kiếm cho dòng cũ (nếu có) để tìm không dấu luôn đúng
        transactions::reindex_search_keys(&conn)?;
        Ok(Arc::new(Self {
            state: AppState::new(conn),
        }))
    }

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

    // ---- Hỏi đáp tiếng Việt ----

    /// Trả lời một câu hỏi tiếng Việt về chi tiêu, số dư, nợ ("tháng này ăn uống hết bao nhiêu?").
    /// Không hiểu thì `kind = NotUnderstood`. Hiểu bằng luật nên chạy hoàn toàn trên máy.
    pub fn ask(&self, question: String) -> AppResult<Answer> {
        let db = self.state.db()?;
        let today = self.today();
        let categories: Vec<ask_logic::CategoryRef> = categories::list(&db, true)?
            .into_iter()
            .map(|c| {
                let mut aliases: Vec<String> = c.key.as_deref().map(ask_logic::default_aliases).unwrap_or_default().iter().map(|a| (*a).to_owned()).collect();
                if let Some(name) = c.name.as_deref() {
                    aliases.push(crate::core::text::normalize_for_search(name));
                }
                ask_logic::CategoryRef { id: c.id, aliases, flow: c.kind }
            })
            .collect();
        let accounts: Vec<(i64, String)> = accounts::list(&db, false)?.into_iter().map(|a| (a.id, a.name)).collect();
        let q = ask_logic::parse(&question, &ask_logic::AskContext { today, categories: &categories, accounts: &accounts });
        let (from, to) = ask_logic::period_range(q.period, today);

        let (amount, count, biggest) = match q.kind {
            AskKind::Spent => {
                let (sum, n) = ask_repo::total(&db, &q, Flow::Expense, from, to)?;
                (Some(sum), n, None)
            }
            AskKind::Earned => {
                let (sum, n) = ask_repo::total(&db, &q, Flow::Income, from, to)?;
                (Some(sum), n, None)
            }
            AskKind::BiggestExpense => {
                let top = ask_repo::biggest(&db, &q, from, to)?;
                (top.as_ref().map(|t| t.amount), i64::from(top.is_some()), top)
            }
            AskKind::Balance => match q.account_id {
                Some(id) => (Some(accounts::get(&db, id)?.balance), 1, None),
                None => (Some(account_logic::total_balance(&accounts::list(&db, false)?)?), 0, None),
            },
            AskKind::SafeToSpend => (Some(forecast::safe_to_spend(&db, today)?.remaining_today), 0, None),
            AskKind::OwedToMe => (Some(debts::summary(&db, today)?.lent_outstanding), 0, None),
            AskKind::IOwe => (Some(debts::summary(&db, today)?.borrowed_outstanding), 0, None),
            AskKind::NotUnderstood => (None, 0, None),
        };
        Ok(Answer {
            kind: q.kind,
            period: q.period,
            amount,
            count,
            category_id: q.category_id,
            account_id: q.account_id,
            keyword: q.keyword,
            biggest,
        })
    }

    // ---- Trả góp & gợi ý nợ ----

    /// Đặt (hoặc thay) kế hoạch trả góp cho một khoản nợ còn mở.
    pub fn set_debt_plan(&self, input: DebtPlanInput) -> AppResult<DebtPlan> {
        debt_plan::set(&*self.state.db()?, &input, self.state.now_ms(), self.today())
    }

    pub fn clear_debt_plan(&self, debt_id: i64) -> AppResult<()> {
        debt_plan::clear(&*self.state.db()?, debt_id)
    }

    /// Kế hoạch trả góp của khoản nợ, `None` nếu chưa có.
    pub fn get_debt_plan(&self, debt_id: i64) -> AppResult<Option<DebtPlan>> {
        debt_plan::get(&*self.state.db()?, debt_id, self.today())
    }

    /// Các kỳ trả góp chưa trả có hạn đến hết `until` (`YYYY-MM-DD`), kể cả kỳ đã quá hạn.
    pub fn due_installments(&self, until: String) -> AppResult<Vec<DueInstallment>> {
        debt_plan::due_until(&*self.state.db()?, parse_date(&until)?, self.today())
    }

    /// Các giao dịch trông như cho vay / đi vay nhưng chưa nằm trong sổ nợ.
    pub fn suggest_debts(&self) -> AppResult<Vec<DebtSuggestion>> {
        debt_suggest::suggestions(&*self.state.db()?, self.state.now_ms())
    }

    /// Biến giao dịch được gợi ý thành khoản nợ (số dư ví giữ nguyên).
    pub fn adopt_debt_suggestion(&self, transaction_id: i64, person_name: String) -> AppResult<DebtView> {
        debt_suggest::adopt(&*self.state.db()?, transaction_id, &person_name, self.state.now_ms(), self.today())
    }

    /// Không gợi ý lại giao dịch này.
    pub fn dismiss_debt_suggestion(&self, transaction_id: i64) -> AppResult<()> {
        debt_suggest::dismiss(&*self.state.db()?, transaction_id, self.state.now_ms())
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

    // ---- Lịch định kỳ ----

    pub fn list_schedules(&self, include_inactive: bool) -> AppResult<Vec<Schedule>> {
        schedules::list(&*self.state.db()?, include_inactive)
    }

    pub fn get_schedule(&self, id: i64) -> AppResult<Schedule> {
        schedules::get(&*self.state.db()?, id)
    }

    pub fn create_schedule(&self, input: ScheduleInput) -> AppResult<Schedule> {
        let (clean, time) = schedule_logic::clean(&input)?;
        schedules::insert(
            &*self.state.db()?,
            &input,
            &clean,
            &time,
            self.state.now_ms(),
        )
    }

    pub fn update_schedule(&self, id: i64, input: ScheduleInput) -> AppResult<Schedule> {
        let (clean, time) = schedule_logic::clean(&input)?;
        schedules::update(
            &*self.state.db()?,
            id,
            &input,
            &clean,
            &time,
            self.state.now_ms(),
        )
    }

    pub fn set_schedule_active(&self, id: i64, active: bool) -> AppResult<Schedule> {
        schedules::set_active(&*self.state.db()?, id, active, self.state.now_ms())
    }

    pub fn delete_schedule(&self, id: i64) -> AppResult<()> {
        schedules::delete(&*self.state.db()?, id)
    }

    /// Các kỳ có ngày hiệu lực trong `[from, to]` (`YYYY-MM-DD`). `include_done` thêm kỳ đã trả / bỏ qua.
    pub fn scheduled_items(
        &self,
        from: String,
        to: String,
        include_done: bool,
    ) -> AppResult<Vec<ScheduledItem>> {
        let (from, to) = (parse_date(&from)?, parse_date(&to)?);
        schedules::scheduled_items(&*self.state.db()?, from, to, include_done)
    }

    /// Thanh toán một kỳ: ghi giao dịch tại `occurred_at`. `amount` bắt buộc với lịch ước tính.
    pub fn pay_scheduled(
        &self,
        schedule_id: i64,
        due_date: String,
        amount: Option<i64>,
        occurred_at: i64,
    ) -> AppResult<Transaction> {
        schedules::pay(
            &*self.state.db()?,
            schedule_id,
            parse_date(&due_date)?,
            amount,
            occurred_at,
            self.state.now_ms(),
        )
    }

    pub fn skip_scheduled(&self, schedule_id: i64, due_date: String) -> AppResult<()> {
        schedules::skip(
            &*self.state.db()?,
            schedule_id,
            parse_date(&due_date)?,
            self.state.now_ms(),
        )
    }

    pub fn reschedule_scheduled(
        &self,
        schedule_id: i64,
        due_date: String,
        new_date: String,
    ) -> AppResult<()> {
        schedules::reschedule(
            &*self.state.db()?,
            schedule_id,
            parse_date(&due_date)?,
            parse_date(&new_date)?,
            self.state.now_ms(),
        )
    }

    /// Sửa số tiền của riêng một kỳ chưa xử lý (không đổi số của cả lịch).
    pub fn set_scheduled_amount(
        &self,
        schedule_id: i64,
        due_date: String,
        amount: i64,
    ) -> AppResult<()> {
        schedules::set_amount(
            &*self.state.db()?,
            schedule_id,
            parse_date(&due_date)?,
            amount,
            self.state.now_ms(),
        )
    }

    pub fn undo_scheduled(&self, schedule_id: i64, due_date: String) -> AppResult<()> {
        schedules::undo(&*self.state.db()?, schedule_id, parse_date(&due_date)?)
    }

    /// Tự ghi các kỳ đã đến hạn của lịch bật "tự ghi". Trả số giao dịch đã ghi.
    pub fn auto_post_due_schedules(&self) -> AppResult<u32> {
        let now = self.state.now_ms();
        schedules::auto_post_due(&*self.state.db()?, local_date(now), now)
    }

    /// Các nhắc nhở cần báo hôm nay.
    pub fn due_reminders(&self) -> AppResult<Vec<Reminder>> {
        schedules::due_reminders(&*self.state.db()?, local_date(self.state.now_ms()))
    }

    // ---- Dự báo ----

    pub fn cashflow_forecast(&self, days: u32) -> AppResult<CashflowForecast> {
        forecast::cashflow(&*self.state.db()?, local_date(self.state.now_ms()), days)
    }

    pub fn safe_to_spend(&self) -> AppResult<SafeToSpend> {
        forecast::safe_to_spend(&*self.state.db()?, local_date(self.state.now_ms()))
    }

    /// Gợi ý các khoản lặp hằng tháng trong lịch sử.
    pub fn detect_recurring(&self) -> AppResult<Vec<RecurringSuggestion>> {
        detection::detect(&*self.state.db()?, local_date(self.state.now_ms()))
    }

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

    // ---- Mục tiêu tiết kiệm ----

    pub fn list_goals(&self) -> AppResult<Vec<GoalView>> {
        goals::list(&*self.state.db()?, self.today())
    }

    pub fn create_goal(&self, input: GoalInput) -> AppResult<Goal> {
        let clean = goal_logic::clean(&input)?;
        goals::insert(&*self.state.db()?, &input, &clean, self.state.now_ms())
    }

    pub fn update_goal(&self, id: i64, input: GoalInput) -> AppResult<Goal> {
        let clean = goal_logic::clean(&input)?;
        goals::update(&*self.state.db()?, id, &input, &clean, self.state.now_ms())
    }

    pub fn delete_goal(&self, id: i64) -> AppResult<()> {
        goals::delete(&*self.state.db()?, id)
    }

    /// Góp thêm (`delta > 0`) hoặc rút bớt (`delta < 0`) số đã góp tay của mục tiêu không gắn ví.
    pub fn contribute_goal(&self, id: i64, delta: i64) -> AppResult<GoalView> {
        goals::contribute(
            &*self.state.db()?,
            id,
            delta,
            self.state.now_ms(),
            self.today(),
        )
    }

    // ---- Lương ----

    /// Lương gộp → thực nhận (ước tính theo quy định Việt Nam).
    pub fn gross_to_net(&self, gross: i64, dependents: i64) -> NetBreakdown {
        salary_logic::gross_to_net(gross, dependents)
    }

    /// Lương gộp cần có để thực nhận `net`.
    pub fn net_to_gross(&self, net: i64, dependents: i64) -> AppResult<NetBreakdown> {
        salary_logic::net_to_gross(net, dependents)
    }

    /// Mô phỏng tăng lương: thu / chi / tiền dư từng tháng và các quỹ đạt sớm hơn bao lâu.
    pub fn project_salary(&self, input: ProjectionInput) -> AppResult<Projection> {
        salary_logic::project(&input)
    }

    // ---- Quỹ Tết ----

    /// Kế hoạch dành tiền cho Tết sắp tới: cần để dành mỗi tháng bao nhiêu.
    pub fn tet_plan(
        &self,
        expected_spend: i64,
        expected_bonus: i64,
        count_bonus: bool,
        saved: i64,
    ) -> AppResult<TetPlan> {
        let today = self.today();
        let tet_date = tet_logic::next_tet(today)
            .ok_or_else(|| crate::core::error::AppError::Internal("tet date".into()))?;
        tet_logic::plan(&tet_logic::PlanInput {
            today,
            tet: tet_date,
            expected_spend,
            expected_bonus,
            count_bonus,
            saved,
        })
    }

    /// Tết trước chi thêm bao nhiêu so với ngày thường; `None` nếu chưa đủ lịch sử.
    pub fn last_tet_extra_spend(&self) -> AppResult<Option<TetSpend>> {
        tet::last_tet_extra(&*self.state.db()?, self.today())
    }

    // ---- Đổ xăng ----

    /// Tiêu đề hoặc tên danh mục có phải đổ xăng không (để hiện ô giá xăng trong form).
    pub fn is_fuel_text(&self, text: String) -> bool {
        fuel_logic::is_fuel_text(&text)
    }

    pub fn get_fuel_log(&self, transaction_id: i64) -> AppResult<Option<FuelLog>> {
        fuel::get(&*self.state.db()?, transaction_id)
    }

    /// Ghi nhật ký đổ xăng cho một khoản chi. Số lít bỏ trống thì tính từ số tiền và giá.
    pub fn set_fuel_log(&self, transaction_id: i64, input: FuelInput) -> AppResult<FuelLog> {
        fuel::set(&*self.state.db()?, transaction_id, &input)
    }

    pub fn clear_fuel_log(&self, transaction_id: i64) -> AppResult<()> {
        fuel::clear(&*self.state.db()?, transaction_id)
    }

    /// Giá xăng lần đổ trước, để gợi ý và so sánh. `exclude` là giao dịch đang sửa.
    pub fn last_fuel_price(&self, exclude: Option<i64>) -> AppResult<Option<LastFuel>> {
        fuel::last(&*self.state.db()?, exclude)
    }

    /// Thống kê đổ xăng trong `[from, to)`.
    pub fn fuel_stats(&self, from: i64, to: i64) -> AppResult<FuelStats> {
        fuel::stats_in(&*self.state.db()?, from, to)
    }

    // ---- Ngân sách ----

    pub fn list_budgets(&self) -> AppResult<Vec<Budget>> {
        budgets::list(&*self.state.db()?)
    }

    pub fn create_budget(&self, input: BudgetInput) -> AppResult<Budget> {
        let clean = budget_logic::clean(&input)?;
        budgets::insert(&*self.state.db()?, &clean, self.state.now_ms())
    }

    pub fn update_budget(&self, id: i64, input: BudgetInput) -> AppResult<Budget> {
        let clean = budget_logic::clean(&input)?;
        budgets::update(&*self.state.db()?, id, &clean, self.state.now_ms())
    }

    pub fn delete_budget(&self, id: i64) -> AppResult<()> {
        budgets::delete(&*self.state.db()?, id)
    }

    /// Tiến độ mọi ngân sách trong kỳ hiện tại. `default_start_day` là ngày bắt đầu kỳ chung
    /// cho ngân sách không tự đặt (1 = đầu tháng).
    pub fn budget_progress(&self, default_start_day: u32) -> AppResult<Vec<BudgetProgress>> {
        budgets::progress_all(
            &*self.state.db()?,
            self.state.now_ms(),
            default_start_day.clamp(1, 31),
        )
    }

    /// Cảnh báo ngân sách sau khi lưu khoản chi `transaction_id`: chỉ những ngân sách vừa bị đẩy
    /// qua mức "sắp hết" hoặc "đã vượt". Rỗng nếu không có gì cần báo.
    pub fn budget_alerts_for_transaction(
        &self,
        transaction_id: i64,
        default_start_day: u32,
    ) -> AppResult<Vec<BudgetAlert>> {
        budget_alerts::alerts_for_transaction(
            &*self.state.db()?,
            transaction_id,
            self.state.now_ms(),
            default_start_day.clamp(1, 31),
        )
    }

    // ---- Báo cáo ----

    /// Báo cáo một tháng dương lịch (giờ Việt Nam).
    pub fn month_report(&self, year: i32, month: u32, start_day: u32) -> AppResult<MonthReport> {
        reports::month_report(&*self.state.db()?, year, month, start_day, self.state.now_ms())
    }

    /// Dòng chảy đồng lương trong `[from, to)`: nguồn thu → tổng → nơi tiêu và phần còn lại.
    pub fn salary_flow(&self, from: i64, to: i64) -> AppResult<Sankey> {
        reports::sankey(&*self.state.db()?, from, to)
    }

    /// Tổng kết một khoảng thời gian (`[from, to)`, tối đa 10 năm).
    pub fn period_wrapped(&self, from: i64, to: i64) -> AppResult<Wrapped> {
        reports::wrapped(&*self.state.db()?, from, to, self.state.now_ms())
    }

    // ---- Thống kê ----

    /// Tổng theo danh mục trong `[from, to)`, lớn nhất trước.
    pub fn category_breakdown(
        &self,
        from: i64,
        to: i64,
        kind: Flow,
    ) -> AppResult<Vec<CategoryTotal>> {
        stats::category_breakdown(&*self.state.db()?, from, to, kind)
    }

    /// Thu / chi theo tháng của `months` tháng gần nhất, cũ nhất trước.
    pub fn monthly_series(&self, months: u32) -> AppResult<Vec<MonthTotal>> {
        stats::monthly_series(&*self.state.db()?, self.state.now_ms(), months)
    }

    /// Các khoản thu hoặc chi lớn nhất trong `[from, to)`.
    pub fn top_transactions(
        &self,
        from: i64,
        to: i64,
        kind: Flow,
        limit: u32,
    ) -> AppResult<Vec<Transaction>> {
        stats::top_transactions(&*self.state.db()?, from, to, kind, limit)
    }

    // ---- Nhập nhanh & gợi ý ----

    /// Hiểu câu nhập nhanh như "phở 50k" (không đụng DB).
    pub fn parse_quick_entry(&self, text: String) -> QuickEntry {
        quickadd_logic::parse(&text)
    }

    /// Khoản chi hay dùng để ghi bằng một chạm, ưu tiên khoản hay ghi vào khung giờ hiện tại.
    pub fn frequent_entries(&self, limit: u32) -> AppResult<Vec<FrequentEntry>> {
        frequent::list(&*self.state.db()?, self.state.now_ms(), limit)
    }

    // ---- Món trong hoá đơn ----

    /// Tách từng món từ chữ đọc được của hoá đơn; rỗng nếu không giống hoá đơn mua hàng.
    pub fn parse_receipt_items(&self, text: String, total: Option<i64>) -> ParsedItems {
        item_logic::parse_items(&text, total)
    }

    pub fn transaction_items(&self, transaction_id: i64) -> AppResult<Vec<LineItem>> {
        items::list(&*self.state.db()?, transaction_id)
    }

    /// Thay toàn bộ danh sách món của một khoản chi.
    pub fn set_transaction_items(&self, transaction_id: i64, lines: Vec<LineItem>) -> AppResult<()> {
        items::set(&*self.state.db()?, transaction_id, &lines)
    }

    /// Những thứ đã mua trong `[from, to)`, gộp theo tên.
    pub fn purchased_items(&self, from: i64, to: i64, sort: ItemSort, search: String, limit: u32) -> AppResult<Vec<PurchasedItem>> {
        items::summary(&*self.state.db()?, from, to, sort, &search, limit)
    }

    /// Lịch sử mua một món.
    pub fn item_history(&self, name_key: String) -> AppResult<Vec<ItemPurchase>> {
        items::history(&*self.state.db()?, &name_key)
    }

    /// Đổi tên một món ở mọi hoá đơn (trùng tên có sẵn thì gộp).
    pub fn rename_item(&self, name_key: String, new_name: String) -> AppResult<u32> {
        items::rename(&*self.state.db()?, &name_key, &new_name)
    }

    // ---- Đối chiếu định kỳ ----

    pub fn checkup_status(&self) -> AppResult<CheckupStatus> {
        checkup::status(&*self.state.db()?, self.state.now_ms())
    }

    /// Hoãn nhắc đối chiếu vài ngày.
    pub fn snooze_checkup(&self) -> AppResult<()> {
        checkup::snooze(&*self.state.db()?, self.state.now_ms())
    }

    /// Chốt đối chiếu nhiều ví cùng lúc; trả về số ví đã được điều chỉnh.
    pub fn confirm_checkup(&self, balances: Vec<WalletBalance>) -> AppResult<u32> {
        checkup::confirm(&*self.state.db()?, &balances, self.state.now_ms())
    }

    // ---- Kỳ lương ----

    /// Toàn cảnh kỳ lương cách kỳ này `offset` kỳ (0 = kỳ này, 1 = kỳ sau, -1 = kỳ trước).
    pub fn pay_cycle_overview(&self, offset: i32) -> AppResult<CycleOverview> {
        paycycle::overview(&*self.state.db()?, self.today(), offset)
    }

    pub fn list_envelopes(&self) -> AppResult<Vec<Envelope>> {
        pay_envelopes::list(&*self.state.db()?)
    }

    pub fn create_envelope(&self, input: EnvelopeInput) -> AppResult<Envelope> {
        pay_envelopes::create(&*self.state.db()?, &input, self.state.now_ms())
    }

    pub fn update_envelope(&self, id: i64, input: EnvelopeInput) -> AppResult<Envelope> {
        pay_envelopes::update(&*self.state.db()?, id, &input, self.state.now_ms())
    }

    pub fn delete_envelope(&self, id: i64) -> AppResult<()> {
        pay_envelopes::delete(&*self.state.db()?, id)
    }

    /// Danh mục chi lớn lặp lại qua các kỳ nên lập phong bì.
    pub fn envelope_suggestions(&self) -> AppResult<Vec<EnvelopeSuggestion>> {
        paycycle::envelope_suggestions(&*self.state.db()?, self.today())
    }

    // ---- Tự phân loại ----

    /// Danh mục đề xuất cho tiêu đề đang nhập, học từ lịch sử; `None` nếu không đủ chắc.
    pub fn suggest_category(&self, title: String, kind: Flow) -> AppResult<Option<CategorySuggestion>> {
        categorize::suggest_for_title(&*self.state.db()?, &title, kind)
    }

    /// Giao dịch chưa có danh mục, gom theo tiêu đề, kèm đề xuất.
    pub fn uncategorized_groups(&self) -> AppResult<Vec<UncategorizedGroup>> {
        categorize::uncategorized(&*self.state.db()?)
    }

    /// Tiêu đề đang bị xếp vào nhiều danh mục.
    pub fn mixed_category_groups(&self) -> AppResult<Vec<MixedGroup>> {
        categorize::mixed(&*self.state.db()?)
    }

    /// Gán danh mục hàng loạt; trả về danh mục cũ của từng giao dịch đã đổi để hoàn tác.
    pub fn assign_categories(&self, items: Vec<CategoryAssignment>) -> AppResult<Vec<CategoryChange>> {
        categorize::assign(&mut *self.state.db()?, &items, self.state.now_ms())
    }

    /// Hoàn tác một lần gán hàng loạt.
    pub fn restore_categories(&self, changes: Vec<CategoryChange>) -> AppResult<()> {
        categorize::restore(&mut *self.state.db()?, &changes, self.state.now_ms())
    }

    /// Gợi ý nhãn theo tiêu đề đang gõ, dựa trên các nhãn từng gắn với cùng tiêu đề.
    pub fn suggest_tags(&self, title: String) -> AppResult<Vec<Tag>> {
        tags::suggest_for_title(&*self.state.db()?, &title, tags::MAX_SUGGESTIONS)
    }

    /// Như `parse_quick_entry` nhưng hiểu thêm ngày ("hôm qua", "5/11", "thứ hai") và tên ví đang dùng.
    pub fn parse_quick_entry_smart(&self, text: String) -> AppResult<QuickEntry> {
        let accounts: Vec<(i64, String)> = accounts::list(&*self.state.db()?, false)?
            .into_iter()
            .map(|a| (a.id, a.name))
            .collect();
        let ctx = quickadd_logic::QuickContext {
            today: self.today(),
            accounts: &accounts,
        };
        Ok(quickadd_logic::parse_with_context(&text, &ctx))
    }

    /// Gợi ý tiêu đề từ lịch sử, theo tiền tố.
    pub fn suggest_titles(
        &self,
        prefix: String,
        kind: Option<Flow>,
        limit: u32,
    ) -> AppResult<Vec<TitleSuggestion>> {
        suggestions::suggest(&*self.state.db()?, &prefix, kind, limit)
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

/// Đọc số tiền người dùng gõ (`1,5tr`, `50k`, `1.500.000`) thành số đồng. Không âm.
#[uniffi::export]
pub fn parse_amount(input: String) -> AppResult<i64> {
    money::parse_amount(&input)
}

/// Như `parse_amount` nhưng cho phép dấu `-` phía trước (số dư có thể âm).
#[uniffi::export]
pub fn parse_amount_signed(input: String) -> AppResult<i64> {
    parse_signed_amount(&input)
}

/// Đọc ngày `YYYY-MM-DD` từ giao diện; sai định dạng là lỗi đầu vào.
fn parse_date(text: &str) -> AppResult<Date> {
    Date::parse_iso(text).ok_or_else(|| crate::core::error::AppError::InvalidInput("date".into()))
}

impl JwpCore {
    /// Hôm nay theo giờ Việt Nam.
    fn today(&self) -> Date {
        local_date(self.state.now_ms())
    }
}
