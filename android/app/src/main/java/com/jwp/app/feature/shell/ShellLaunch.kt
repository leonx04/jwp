package com.jwp.app.feature.shell

import android.content.Context
import com.jwp.app.core.launch.LaunchRequest
import com.jwp.app.feature.entry.model.EntryKind
import com.jwp.app.feature.entry.model.EntryRequest
import com.jwp.app.feature.receipt.recent.data.RecentScreenshots
import com.jwp.app.feature.shell.navigation.Route
import com.jwp.app.feature.shell.navigation.SheetRequest
import com.jwp.app.feature.shell.navigation.ShellActions

/** Đưa một yêu cầu mở từ bên ngoài (widget, lối tắt, ảnh chia sẻ) tới đúng màn hình. */
internal suspend fun applyLaunchRequest(
    request: LaunchRequest,
    context: Context,
    actions: ShellActions,
    closeSheet: () -> Unit,
) {
    when (request) {
        is LaunchRequest.Entry -> {
            val prefill = request.prefill
            actions.openSheet(SheetRequest.Entry(EntryRequest.New(prefill.kind, prefill.accountId, prefill)))
        }
        is LaunchRequest.OpenDue -> {
            actions.showPlanTab(false)
            actions.openSheet(SheetRequest.ScheduledItemAction(request.scheduleId, request.dueDate))
        }
        is LaunchRequest.OpenCredit -> {
            actions.showPlanTab(false)
            actions.openSheet(SheetRequest.CreditStatement(request.accountId))
        }
        LaunchRequest.AddExpense -> actions.openSheet(SheetRequest.Entry(EntryRequest.New(EntryKind.EXPENSE)))
        LaunchRequest.AddIncome -> actions.openSheet(SheetRequest.Entry(EntryRequest.New(EntryKind.INCOME)))
        LaunchRequest.ScanLatest -> {
            val latest = RecentScreenshots.suggestion(context)
            latest?.let { RecentScreenshots.markHandled(context, it.id) }
            actions.openSheet(SheetRequest.ReceiptScan(imageUri = latest?.let { RecentScreenshots.uriOf(it.id).toString() }))
        }
        is LaunchRequest.SharedImages -> if (request.uris.size == 1) {
            actions.openSheet(SheetRequest.ReceiptScan(imageUri = request.uris.first()))
        } else {
            closeSheet()
            actions.openRoute(Route.BatchScan(System.currentTimeMillis(), request.uris))
        }
    }
}
