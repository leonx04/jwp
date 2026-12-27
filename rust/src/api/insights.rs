//! Báo cáo, thống kê, hỏi đáp, gợi ý, món trong hoá đơn, tự phân loại, đổ xăng.

use super::*;

#[uniffi::export]
impl JwpCore {
    // ---- Báo cáo ----

    /// Báo cáo một tháng dương lịch (giờ Việt Nam).
    pub fn month_report(&self, year: i32, month: u32, start_day: u32) -> AppResult<MonthReport> {
        reports::month_report(&*self.state.db()?, year, month, start_day, self.state.now_ms())
    }

    /// Tóm tắt sức khoẻ tài chính: tỉ lệ tiết kiệm và số dư đủ chi mấy tháng.
    pub fn financial_health(&self) -> AppResult<HealthSnapshot> {
        reports::health(&*self.state.db()?, self.state.now_ms())
    }

    /// Chi mỗi ngày của `days` ngày gần nhất (tối đa 31), cũ nhất trước, kết thúc ở hôm nay.
    pub fn recent_daily_expense(&self, days: u32) -> AppResult<Vec<i64>> {
        reports::recent_daily_expense(&*self.state.db()?, self.state.now_ms(), days)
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
}
