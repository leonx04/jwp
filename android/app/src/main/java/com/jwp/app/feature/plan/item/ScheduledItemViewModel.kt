package com.jwp.app.feature.plan.item

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.R
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.error.errorMessageRes
import com.jwp.app.core.time.parseIso
import com.jwp.app.core.time.toIso
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uniffi.jwp_core.AppException
import uniffi.jwp_core.ItemState
import uniffi.jwp_core.JwpCore
import uniffi.jwp_core.ScheduledItem
import uniffi.jwp_core.parseAmount

/** Số ngày tìm hai phía ngày gốc để thấy cả kỳ đã bị dời xa. */
private const val SEARCH_RADIUS_DAYS = 400L

/** Trạng thái bảng thao tác với một kỳ của lịch. */
@Immutable
data class ScheduledItemState(
    val item: ScheduledItem? = null,
    /** Số tiền thực tế người dùng gõ; mặc định là số của lịch. */
    val amountText: String = "",
    /** Ngày mới khi dời kỳ. */
    val moveDate: String = "",
    val loading: Boolean = true,
    val working: Boolean = false,
    @StringRes val errorRes: Int? = null,
    val done: Boolean = false,
) {
    val isPending: Boolean get() = item?.state == ItemState.PENDING
}

class ScheduledItemViewModel(
    private val gateway: CoreGateway,
    private val scheduleId: Long,
    private val dueDate: String,
) : ViewModel() {

    private val _state = MutableStateFlow(ScheduledItemState())
    val state: StateFlow<ScheduledItemState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val item = gateway.query { core ->
                    val due = parseIso(dueDate) ?: error("bad date")
                    core.scheduledItems(
                        due.minusDays(SEARCH_RADIUS_DAYS).toIso(),
                        due.plusDays(SEARCH_RADIUS_DAYS).toIso(),
                        includeDone = true,
                    ).firstOrNull { it.scheduleId == scheduleId && it.dueDate == dueDate }
                }
                _state.update {
                    it.copy(
                        loading = false,
                        item = item,
                        amountText = item?.amount?.toString().orEmpty(),
                        moveDate = item?.date ?: dueDate,
                        errorRes = if (item == null) R.string.error_not_found else null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, errorRes = e.errorMessageRes()) }
            }
        }
    }

    fun setAmount(value: String) = _state.update { it.copy(amountText = value, errorRes = null) }

    fun setMoveDate(value: String) = _state.update { it.copy(moveDate = value) }

    /** Ghi nhận đã trả / đã nhận vào thời điểm hiện tại. */
    fun pay() = act { core, item ->
        val amount = parseAmount(_state.value.amountText)
        core.payScheduled(item.scheduleId, item.dueDate, amount, System.currentTimeMillis())
    }

    /** Chỉ sửa số tiền của kỳ này (chưa ghi giao dịch); số của cả lịch giữ nguyên. */
    fun saveAmount() = act { core, item ->
        core.setScheduledAmount(item.scheduleId, item.dueDate, parseAmount(_state.value.amountText))
    }

    fun skip() = act { core, item -> core.skipScheduled(item.scheduleId, item.dueDate) }

    fun move() = act { core, item ->
        core.rescheduleScheduled(item.scheduleId, item.dueDate, _state.value.moveDate)
    }

    fun undo() = act { core, item -> core.undoScheduled(item.scheduleId, item.dueDate) }

    private fun act(block: (JwpCore, ScheduledItem) -> Unit) {
        val current = _state.value
        val item = current.item ?: return
        if (current.working) return
        _state.update { it.copy(working = true, errorRes = null) }
        viewModelScope.launch {
            try {
                gateway.mutate { core -> block(core, item) }
                _state.update { it.copy(working = false, done = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AppException.InvalidInput) {
                _state.update { it.copy(working = false, errorRes = R.string.tx_invalid_amount) }
            } catch (e: Exception) {
                _state.update { it.copy(working = false, errorRes = e.errorMessageRes()) }
            }
        }
    }
}
