package com.jwp.app.feature.loans.calculator

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.R
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.error.errorMessageRes
import com.jwp.app.core.time.toIso
import com.jwp.app.core.time.todayVn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uniffi.jwp_core.DayCount
import uniffi.jwp_core.LoanInput
import uniffi.jwp_core.LoanMethod
import uniffi.jwp_core.LoanSchedule
import uniffi.jwp_core.parseAmount

/** Trạng thái máy tính khoản vay. */
@Immutable
data class LoanState(
    val principalText: String = "",
    val rateText: String = "",
    val monthsText: String = "12",
    val method: LoanMethod = LoanMethod.ANNUITY,
    val dayCount: DayCount = DayCount.MONTHLY,
    val startDate: String = todayVn().toIso(),
    val graceText: String = "0",
    val feeText: String = "",
    val schedule: LoanSchedule? = null,
    val calculating: Boolean = false,
    @StringRes val errorRes: Int? = null,
)

class LoanViewModel(private val gateway: CoreGateway) : ViewModel() {

    private val _state = MutableStateFlow(LoanState())
    val state: StateFlow<LoanState> = _state.asStateFlow()

    fun setPrincipal(value: String) = edit { it.copy(principalText = value) }
    fun setRate(value: String) = edit { it.copy(rateText = value) }
    fun setMonths(value: String) = edit { it.copy(monthsText = value) }
    fun setMethod(value: LoanMethod) = edit { it.copy(method = value) }
    fun setDayCount(value: DayCount) = edit { it.copy(dayCount = value) }
    fun setStart(value: String) = edit { it.copy(startDate = value) }
    fun setGrace(value: String) = edit { it.copy(graceText = value) }
    fun setFee(value: String) = edit { it.copy(feeText = value) }

    /** Đổi đầu vào thì kết quả cũ không còn đúng nên xoá đi. */
    private fun edit(change: (LoanState) -> LoanState) = _state.update { change(it).copy(schedule = null, errorRes = null) }

    fun calculate() {
        val s = _state.value
        val months = s.monthsText.trim().toUIntOrNull()
        val grace = s.graceText.trim().ifEmpty { "0" }.toUIntOrNull()
        // Lãi suất cho phép dấu phẩy thập phân kiểu Việt Nam
        val rate = s.rateText.trim().replace(',', '.').ifEmpty { "0" }.toDoubleOrNull()
        if (months == null || grace == null || rate == null) {
            _state.update { it.copy(errorRes = R.string.error_invalid_input) }
            return
        }
        _state.update { it.copy(calculating = true, errorRes = null) }
        viewModelScope.launch {
            try {
                val schedule = gateway.query { core ->
                    core.loanSchedule(
                        LoanInput(
                            principal = parseAmount(s.principalText),
                            annualRate = rate,
                            months = months,
                            method = s.method,
                            dayCount = s.dayCount,
                            startDate = s.startDate,
                            graceMonths = grace,
                            monthlyFee = s.feeText.trim().takeIf { it.isNotEmpty() }?.let(::parseAmount) ?: 0L,
                            rateSteps = emptyList(),
                        ),
                    )
                }
                _state.update { it.copy(calculating = false, schedule = schedule) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(calculating = false, errorRes = e.errorMessageRes()) }
            }
        }
    }
}
