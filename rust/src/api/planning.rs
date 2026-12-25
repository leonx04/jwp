//! Lịch định kỳ, dự báo, kỳ lương, ngân sách, mục tiêu, lương, Tết.

use super::*;

#[uniffi::export]
impl JwpCore {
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
}
