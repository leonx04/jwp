package com.jwp.app.feature.salary

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import uniffi.jwp_core.GoalNeed
import uniffi.jwp_core.NetBreakdown
import uniffi.jwp_core.Projection
import uniffi.jwp_core.ProjectionInput
import uniffi.jwp_core.parseAmount

/** Chiều đổi lương. */
enum class SalaryMode { FROM_GROSS, FROM_NET }

/** Số tháng mô phỏng mặc định. */
private const val SIMULATION_MONTHS = 12u

/** Mặc định phần tăng thêm sẽ tiêu thêm (%). */
private const val DEFAULT_EXTRA_SPEND_PERCENT = "30"

/** Trạng thái màn Lương và tăng lương. */
@Immutable
data class SalaryState(
    val mode: SalaryMode = SalaryMode.FROM_GROSS,
    val amountText: String = "",
    val dependentsText: String = "0",
    val breakdown: NetBreakdown? = null,
    // Mô phỏng tăng lương
    val currentIncomeText: String = "",
    val newIncomeText: String = "",
    val effectiveFrom: String = todayVn().plusMonths(1).withDayOfMonth(1).toIso(),
    val currentExpenseText: String = "",
    val extraSpendPercentText: String = DEFAULT_EXTRA_SPEND_PERCENT,
    val projection: Projection? = null,
    val working: Boolean = false,
    @StringRes val errorRes: Int? = null,
)

class SalaryViewModel(private val gateway: CoreGateway) : ViewModel() {

    private val _state = MutableStateFlow(SalaryState())
    val state: StateFlow<SalaryState> = _state.asStateFlow()

    private fun edit(change: (SalaryState) -> SalaryState) = _state.update { change(it).copy(errorRes = null) }

    fun setMode(value: SalaryMode) = edit { it.copy(mode = value, breakdown = null) }
    fun setAmount(value: String) = edit { it.copy(amountText = value, breakdown = null) }
    fun setDependents(value: String) = edit { it.copy(dependentsText = value, breakdown = null) }
    fun setCurrentIncome(value: String) = edit { it.copy(currentIncomeText = value, projection = null) }
    fun setNewIncome(value: String) = edit { it.copy(newIncomeText = value, projection = null) }
    fun setEffective(value: String) = edit { it.copy(effectiveFrom = value, projection = null) }
    fun setCurrentExpense(value: String) = edit { it.copy(currentExpenseText = value, projection = null) }
    fun setExtraSpend(value: String) = edit { it.copy(extraSpendPercentText = value, projection = null) }

    /** Đổi lương gộp ⇄ thực nhận. */
    fun convert() {
        val s = _state.value
        val dependents = s.dependentsText.trim().toLongOrNull()
        if (dependents == null) {
            _state.update { it.copy(errorRes = com.jwp.app.R.string.error_invalid_input) }
            return
        }
        launchConversion {
            val amount = parseAmount(s.amountText)
            gateway.query { core ->
                if (s.mode == SalaryMode.FROM_GROSS) core.grossToNet(amount, dependents) else core.netToGross(amount, dependents)
            }
        }
    }

    private fun launchConversion(block: suspend () -> NetBreakdown) {
        _state.update { it.copy(working = true, errorRes = null) }
        viewModelScope.launch {
            try {
                val result = block()
                _state.update { it.copy(working = false, breakdown = result) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(working = false, errorRes = e.errorMessageRes()) }
            }
        }
    }

    /** Mô phỏng tăng lương; các quỹ chưa đạt được dùng để ước tính đạt sớm hơn bao lâu. */
    fun simulate() {
        val s = _state.value
        val percent = s.extraSpendPercentText.trim().replace(',', '.').toDoubleOrNull()
        if (percent == null) {
            _state.update { it.copy(errorRes = com.jwp.app.R.string.error_invalid_input) }
            return
        }
        _state.update { it.copy(working = true, errorRes = null) }
        viewModelScope.launch {
            try {
                val projection = gateway.query { core ->
                    val goals = core.listGoals()
                        .filter { it.progress.remaining > 0 }
                        .map { GoalNeed(id = it.goal.id, name = it.goal.name, remaining = it.progress.remaining) }
                    core.projectSalary(
                        ProjectionInput(
                            today = todayVn().toIso(),
                            currentIncome = parseAmount(s.currentIncomeText),
                            newIncome = parseAmount(s.newIncomeText),
                            effectiveFrom = s.effectiveFrom,
                            currentExpense = parseAmount(s.currentExpenseText),
                            extraSpendRatio = percent / 100.0,
                            yearlyRaisePct = 0.0,
                            yearlyInflationPct = 0.0,
                            months = SIMULATION_MONTHS,
                            goals = goals,
                        ),
                    )
                }
                _state.update { it.copy(working = false, projection = projection) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(working = false, errorRes = e.errorMessageRes()) }
            }
        }
    }
}
