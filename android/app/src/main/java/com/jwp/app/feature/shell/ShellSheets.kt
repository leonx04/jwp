package com.jwp.app.feature.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import com.jwp.app.core.viewmodel.ProvideDisposableViewModelStore
import com.jwp.app.feature.accounts.adjust.AdjustBalanceSheet
import com.jwp.app.feature.accounts.form.AccountFormSheet
import com.jwp.app.feature.budgets.form.BudgetFormSheet
import com.jwp.app.feature.categories.form.CategoryFormSheet
import com.jwp.app.feature.credit.statement.CreditStatementSheet
import com.jwp.app.feature.debts.detail.DebtDetailSheet
import com.jwp.app.feature.debts.form.DebtFormSheet
import com.jwp.app.feature.debts.split.SplitBillSheet
import com.jwp.app.feature.entry.form.EntrySheet
import com.jwp.app.feature.entry.model.EntryRequest
import com.jwp.app.feature.goals.form.GoalFormSheet
import com.jwp.app.feature.items.history.ItemHistorySheet
import com.jwp.app.feature.paycycle.envelopes.EnvelopeFormSheet
import com.jwp.app.feature.plan.item.ScheduledItemSheet
import com.jwp.app.feature.plan.schedule.ScheduleFormSheet
import com.jwp.app.feature.receipt.scan.ReceiptScanSheet
import com.jwp.app.feature.reconcile.ReconcileSheet
import com.jwp.app.feature.shell.navigation.SheetRequest
import com.jwp.app.feature.tags.form.TagFormSheet

/** Bảng trượt: mỗi [SheetRequest] một form, có kho ViewModel riêng. */
@Composable
internal fun SheetHost(
    sheet: SheetRequest?,
    onClose: () -> Unit,
    onOpen: (SheetRequest) -> Unit,
    onBatch: (List<String>) -> Unit,
) {
    if (sheet == null) return
    // Mỗi lần mở có kho ViewModel riêng, đóng là xoá: form luôn bắt đầu mới, không dùng lại trạng thái "đã xong".
    key(sheet) { ProvideDisposableViewModelStore { SheetContent(sheet, onClose, onOpen, onBatch) } }
}

@Composable
internal fun SheetContent(
    sheet: SheetRequest,
    onClose: () -> Unit,
    onOpen: (SheetRequest) -> Unit,
    onBatch: (List<String>) -> Unit,
) {
    when (sheet) {
        is SheetRequest.Entry -> EntrySheet(request = sheet.request, onClose = onClose)
        is SheetRequest.ReceiptScan -> ReceiptScanSheet(
            onBatch = onBatch,
            pasteNow = sheet.pasteNow,
            imageUri = sheet.imageUri,
            onClose = onClose,
            onResult = { prefill -> onOpen(SheetRequest.Entry(EntryRequest.New(prefill.kind, prefill.accountId, prefill))) },
        )
        is SheetRequest.AccountForm -> AccountFormSheet(accountId = sheet.accountId, onClose = onClose)
        is SheetRequest.AdjustBalance -> AdjustBalanceSheet(accountId = sheet.accountId, onClose = onClose)
        is SheetRequest.CategoryForm -> CategoryFormSheet(
            categoryId = sheet.categoryId,
            kind = sheet.kind,
            onClose = onClose,
        )
        SheetRequest.DebtForm -> DebtFormSheet(onClose = onClose)
        SheetRequest.SplitBill -> SplitBillSheet(onClose = onClose)
        is SheetRequest.GoalForm -> GoalFormSheet(goalId = sheet.goalId, onClose = onClose)
        is SheetRequest.DebtDetail -> DebtDetailSheet(debtId = sheet.debtId, onClose = onClose)
        is SheetRequest.Reconcile -> ReconcileSheet(accountId = sheet.accountId, onClose = onClose)
        is SheetRequest.ScheduleForm -> ScheduleFormSheet(
            scheduleId = sheet.scheduleId,
            prefill = sheet.prefill,
            onClose = onClose,
        )
        is SheetRequest.ScheduledItemAction -> ScheduledItemSheet(
            scheduleId = sheet.scheduleId,
            dueDate = sheet.dueDate,
            onClose = onClose,
        )
        is SheetRequest.CreditStatement -> CreditStatementSheet(
            accountId = sheet.accountId,
            onClose = onClose,
            onPay = { prefill -> onOpen(SheetRequest.Entry(EntryRequest.New(prefill.kind, null, prefill))) },
        )
        is SheetRequest.EnvelopeForm -> EnvelopeFormSheet(
            envelopeId = sheet.envelopeId,
            initialName = sheet.name,
            initialAmount = sheet.amount,
            initialCategoryId = sheet.categoryId,
            onClose = onClose,
        )
        is SheetRequest.ItemHistory -> ItemHistorySheet(
            nameKey = sheet.nameKey,
            name = sheet.name,
            onClose = onClose,
            onOpenTransaction = { onOpen(SheetRequest.Entry(EntryRequest.EditTransaction(it))) },
        )
        is SheetRequest.BudgetForm -> BudgetFormSheet(budgetId = sheet.budgetId, onClose = onClose)
        is SheetRequest.TagForm -> TagFormSheet(tagId = sheet.tagId, onClose = onClose)
    }
}
