package com.jwp.app.feature.shell.navigation

import com.jwp.app.core.timeline.TimelineItem
import com.jwp.app.core.timeline.TransactionItem
import com.jwp.app.core.timeline.TransferItem
import com.jwp.app.feature.entry.model.EntryRequest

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
