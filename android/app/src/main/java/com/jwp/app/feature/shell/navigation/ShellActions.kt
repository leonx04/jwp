package com.jwp.app.feature.shell.navigation

import com.jwp.app.core.timeline.TimelineItem
import com.jwp.app.core.timeline.TransactionItem
import com.jwp.app.core.timeline.TransferItem
import com.jwp.app.feature.entry.model.EntryKind
import com.jwp.app.feature.entry.model.EntryPrefill
import com.jwp.app.feature.entry.model.EntryRequest
import uniffi.jwp_core.Flow

/** Các thao tác mà màn hình trong khung có thể yêu cầu: mở bảng trượt, đẩy màn phủ, chuyển tab. */
class ShellActions(
    val openSheet: (SheetRequest) -> Unit,
    val openRoute: (Route) -> Unit,
    val showTransactionsTab: () -> Unit,
    /** Chuyển sang tab Sắp tới; `cycle` = true thì ở chế độ Kỳ lương. */
    val showPlanTab: (cycle: Boolean) -> Unit,
    /** Chuyển sang tab Ví ở một chế độ (xem [WalletMode]). */
    val showWalletTab: (WalletMode) -> Unit,
)

/** Chạm vào một dòng giao dịch / chuyển tiền thì mở form sửa tương ứng. */
fun TimelineItem.toEditRequest(): EntryRequest = when (this) {
    is TransactionItem -> EntryRequest.EditTransaction(transaction.id)
    is TransferItem -> EntryRequest.EditTransfer(transfer.id)
}

/** Form mới điền sẵn theo một giao dịch / lần chuyển tiền có sẵn (ngày lấy là bây giờ). */
fun TimelineItem.toDuplicateRequest(): EntryRequest.New = when (this) {
    is TransactionItem -> {
        val kind = if (transaction.kind == Flow.INCOME) EntryKind.INCOME else EntryKind.EXPENSE
        EntryRequest.New(
            kind = kind,
            accountId = transaction.accountId,
            prefill = EntryPrefill(
                kind = kind,
                amount = transaction.amount,
                title = transaction.title,
                note = transaction.note.orEmpty(),
                accountId = transaction.accountId,
                categoryId = transaction.categoryId,
            ),
        )
    }
    is TransferItem -> EntryRequest.New(
        kind = EntryKind.TRANSFER,
        accountId = transfer.fromAccountId,
        prefill = EntryPrefill(
            kind = EntryKind.TRANSFER,
            amount = transfer.amount,
            title = transfer.title,
            note = transfer.note.orEmpty(),
            accountId = transfer.fromAccountId,
            toAccountId = transfer.toAccountId,
        ),
    )
}
