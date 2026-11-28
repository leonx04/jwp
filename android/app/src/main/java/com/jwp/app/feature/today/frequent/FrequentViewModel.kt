package com.jwp.app.feature.today.frequent

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.data.DataChanges
import com.jwp.app.core.error.errorMessageRes
import com.jwp.app.core.notice.Notice
import com.jwp.app.core.notice.NoticeCenter
import com.jwp.app.feature.budgets.list.DEFAULT_CYCLE_START_DAY
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uniffi.jwp_core.Flow
import uniffi.jwp_core.FrequentEntry
import uniffi.jwp_core.TransactionInput

private const val STOP_TIMEOUT_MS = 5_000L

/** Số khoản hay dùng hiện trên thẻ. */
private const val SHOWN = 6u

/** Thời gian còn bấm "Hoàn tác" được. */
private const val UNDO_WINDOW_MS = 8_000L

/** Khoản vừa ghi bằng một chạm, còn hoàn tác được. */
@Immutable
data class RecordedEntry(val transactionId: Long, val title: String, val amount: Long)

@Immutable
data class FrequentAction(
    val recorded: RecordedEntry? = null,
    val busy: Boolean = false,
    @StringRes val errorRes: Int? = null,
)

/** Giao dịch sẽ ghi khi chạm một khoản hay dùng: thời điểm là lúc chạm. */
fun FrequentEntry.toTransactionInput(nowMs: Long): TransactionInput = TransactionInput(
    accountId = accountId,
    categoryId = categoryId,
    kind = Flow.EXPENSE,
    amount = amount,
    title = title,
    note = null,
    occurredAt = nowMs,
)

@OptIn(ExperimentalCoroutinesApi::class)
class FrequentViewModel(
    private val gateway: CoreGateway,
    changes: DataChanges,
    private val notices: NoticeCenter,
) : ViewModel() {

    val entries: StateFlow<List<FrequentEntry>> = changes.version
        .mapLatest { load() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val _action = MutableStateFlow(FrequentAction())
    val action: StateFlow<FrequentAction> = _action.asStateFlow()

    fun record(entry: FrequentEntry) {
        // Chặn chạm đúp: đang ghi thì bỏ qua
        if (_action.value.busy) return
        _action.update { it.copy(busy = true, errorRes = null) }
        viewModelScope.launch {
            try {
                val saved = gateway.mutate { it.createTransaction(entry.toTransactionInput(System.currentTimeMillis())) }
                val recorded = RecordedEntry(saved.id, saved.title, saved.amount)
                _action.update { FrequentAction(recorded = recorded) }
                postBudgetAlerts(saved.id)
                delay(UNDO_WINDOW_MS)
                _action.update { if (it.recorded == recorded) it.copy(recorded = null) else it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _action.update { FrequentAction(errorRes = e.errorMessageRes()) }
            }
        }
    }

    fun undo() {
        val recorded = _action.value.recorded ?: return
        if (_action.value.busy) return
        _action.update { it.copy(busy = true, errorRes = null) }
        viewModelScope.launch {
            try {
                gateway.mutate { it.deleteTransaction(recorded.transactionId) }
                _action.update { FrequentAction() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _action.update { it.copy(busy = false, errorRes = e.errorMessageRes()) }
            }
        }
    }

    private suspend fun postBudgetAlerts(transactionId: Long) {
        val alerts = runCatching {
            gateway.query { it.budgetAlertsForTransaction(transactionId, DEFAULT_CYCLE_START_DAY) }
        }.getOrDefault(emptyList())
        if (alerts.isNotEmpty()) notices.post(Notice.BudgetAlerts(alerts))
    }

    /** Thẻ này chỉ là tiện ích: lỗi đọc thì ẩn đi chứ không làm hỏng màn Hôm nay. */
    private suspend fun load(): List<FrequentEntry> =
        runCatching { gateway.query { it.frequentEntries(SHOWN) } }.getOrDefault(emptyList())
}
