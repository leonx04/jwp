//! Giao diện công khai cho Kotlin (UniFFI). Lớp mỏng: kiểm tra đầu vào (logic) rồi gọi repo.
//!
//! Mọi hàm ở đây chạy đồng bộ; phía Kotlin gọi từ luồng nền (`Dispatchers.IO`),
//! không bao giờ gọi trên luồng giao diện.

mod ledger;
mod planning;
mod lending;
mod insights;
mod system;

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
        attachments::{model::Attachment, repo as attachments},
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
                DebtSuggestion, DebtSummary, DebtView, DueInstallment, Person, SplitBillInput,
                SplitBillResult,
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
            model::{HealthSnapshot, MonthReport, Sankey, Wrapped},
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
