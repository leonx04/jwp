package com.jwp.app.feature.paycycle.overview

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.data.DataChanges
import com.jwp.app.core.error.errorMessageRes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uniffi.jwp_core.CycleOverview
import uniffi.jwp_core.EnvelopeSuggestion

private const val STOP_TIMEOUT_MS = 5_000L

/** Xem lùi / tới tối đa bấy nhiêu kỳ. */
private const val MAX_BACK = 24
private const val MAX_AHEAD = 12

/** Số kỳ sắp tới hiện trong phần "nghĩa vụ sắp tới". */
private const val OUTLOOK_CYCLES = 3

/** Khoá cài đặt dùng chung với lõi Rust. */
const val KEY_PAY_DAY = "pay_day"
const val KEY_OBLIGATION_LIMIT = "obligation_limit_percent"

sealed interface PayCycleUiState {
    data object Loading : PayCycleUiState

    @Immutable
    data class Ready(
        val offset: Int,
        val overview: CycleOverview,
        /** Các kỳ sau kỳ này (chỉ tải khi đang xem kỳ này). */
        val outlook: List<CycleOverview>,
        val suggestions: List<EnvelopeSuggestion>,
    ) : PayCycleUiState

    data class Failure(@StringRes val messageRes: Int) : PayCycleUiState
}

/** Ngày lương hợp lệ từ chữ người dùng gõ; `null` nếu không phải số 1–31. */
fun parsePayDay(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in 1..31 }

@OptIn(ExperimentalCoroutinesApi::class)
class PayCycleViewModel(
    private val gateway: CoreGateway,
    private val changes: DataChanges,
) : ViewModel() {

    private val offset = MutableStateFlow(0)

    val state: StateFlow<PayCycleUiState> = combine(changes.version, offset) { _, value -> value }
        .mapLatest { load(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), PayCycleUiState.Loading)

    fun previous() = offset.update { (it - 1).coerceAtLeast(-MAX_BACK) }

    fun next() = offset.update { (it + 1).coerceAtMost(MAX_AHEAD) }

    fun retry() = changes.notifyChanged()

    /** `null` = để app tự suy ra từ lịch sử (chuỗi rỗng được lõi bỏ qua). */
    fun setPayDay(day: Int?) = save(KEY_PAY_DAY, day?.toString().orEmpty())

    fun setLimit(percent: Int) = save(KEY_OBLIGATION_LIMIT, percent.toString())

    private fun save(key: String, value: String) {
        viewModelScope.launch {
            runCatching { gateway.mutate { it.setSetting(key, value) } }
        }
    }

    private suspend fun load(value: Int): PayCycleUiState = try {
        gateway.query { core ->
            PayCycleUiState.Ready(
                offset = value,
                overview = core.payCycleOverview(value),
                outlook = if (value == 0) (1..OUTLOOK_CYCLES).map { core.payCycleOverview(it) } else emptyList(),
                suggestions = if (value == 0) core.envelopeSuggestions() else emptyList(),
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        PayCycleUiState.Failure(e.errorMessageRes())
    }
}
