package com.jwp.app.feature.budgets.form

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.R
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.error.errorMessageRes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uniffi.jwp_core.Account
import uniffi.jwp_core.AppException
import uniffi.jwp_core.BudgetInput
import uniffi.jwp_core.Category
import uniffi.jwp_core.Flow
import uniffi.jwp_core.JwpCore
import uniffi.jwp_core.WeekendRule
import uniffi.jwp_core.parseAmount

/** Trạng thái form tạo / sửa ngân sách. */
@Immutable
data class BudgetFormState(
    val editing: Boolean,
    val name: String = "",
    /** Hạn mức người dùng gõ (`3tr`...); Rust đọc ra số đồng khi lưu. */
    val amountText: String = "",
    val startDayText: String = "",
    val weekendRule: WeekendRule = WeekendRule.NONE,
    val categoryIds: Set<Long> = emptySet(),
    val accountIds: Set<Long> = emptySet(),
    /** Chỉ danh mục chi mới có ý nghĩa với ngân sách. */
    val categories: List<Category> = emptyList(),
    val accounts: List<Account> = emptyList(),
    val loading: Boolean = true,
    val saving: Boolean = false,
    val confirmingDelete: Boolean = false,
    @StringRes val errorRes: Int? = null,
    val done: Boolean = false,
)

/** Tạo ngân sách mới (`budgetId == null`) hoặc sửa ngân sách có sẵn. */
class BudgetFormViewModel(
    private val gateway: CoreGateway,
    private val budgetId: Long?,
) : ViewModel() {

    private val _state = MutableStateFlow(BudgetFormState(editing = budgetId != null))
    val state: StateFlow<BudgetFormState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val data = gateway.query { core ->
                    Loaded(
                        categories = core.listCategories(includeArchived = false).filter { it.kind == Flow.EXPENSE },
                        accounts = core.listAccounts(includeArchived = false),
                        budget = budgetId?.let { id -> core.listBudgets().first { it.id == id } },
                    )
                }
                _state.update {
                    val b = data.budget
                    it.copy(
                        loading = false,
                        categories = data.categories,
                        accounts = data.accounts,
                        name = b?.name ?: it.name,
                        amountText = b?.amount?.toString() ?: it.amountText,
                        startDayText = b?.startDay?.toString().orEmpty(),
                        weekendRule = b?.weekendRule ?: it.weekendRule,
                        categoryIds = b?.categoryIds?.toSet() ?: it.categoryIds,
                        accountIds = b?.accountIds?.toSet() ?: it.accountIds,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, errorRes = e.errorMessageRes()) }
            }
        }
    }

    private class Loaded(
        val categories: List<Category>,
        val accounts: List<Account>,
        val budget: uniffi.jwp_core.Budget?,
    )

    fun setName(value: String) = _state.update { it.copy(name = value, errorRes = null) }

    fun setAmount(value: String) = _state.update { it.copy(amountText = value, errorRes = null) }

    fun setStartDay(value: String) = _state.update { it.copy(startDayText = value, errorRes = null) }

    fun setWeekendRule(value: WeekendRule) = _state.update { it.copy(weekendRule = value) }

    fun toggleCategory(id: Long) = _state.update {
        it.copy(categoryIds = if (id in it.categoryIds) it.categoryIds - id else it.categoryIds + id)
    }

    fun toggleAccount(id: Long) = _state.update {
        it.copy(accountIds = if (id in it.accountIds) it.accountIds - id else it.accountIds + id)
    }

    fun save() {
        val s = _state.value
        val startDay: UInt? = s.startDayText.trim().takeIf { it.isNotEmpty() }?.let { text ->
            text.toUIntOrNull() ?: run {
                _state.update { it.copy(errorRes = R.string.error_invalid_input) }
                return
            }
        }
        write(s) { core ->
            val input = BudgetInput(
                name = s.name,
                amount = parseAmount(s.amountText),
                startDay = startDay,
                weekendRule = s.weekendRule,
                categoryIds = s.categoryIds.toList(),
                accountIds = s.accountIds.toList(),
            )
            if (budgetId == null) core.createBudget(input) else core.updateBudget(budgetId, input)
        }
    }

    /** Lần bấm đầu chỉ hỏi lại; lần hai mới xoá (chống bấm nhầm). */
    fun delete() {
        val id = budgetId ?: return
        val s = _state.value
        if (s.saving) return
        if (!s.confirmingDelete) {
            _state.update { it.copy(confirmingDelete = true) }
            return
        }
        write(s) { it.deleteBudget(id) }
    }

    private fun write(current: BudgetFormState, block: (JwpCore) -> Unit) {
        if (current.saving) return
        _state.update { it.copy(saving = true, errorRes = null) }
        viewModelScope.launch {
            try {
                gateway.mutate(block = block)
                _state.update { it.copy(saving = false, done = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AppException.InvalidInput) {
                _state.update { it.copy(saving = false, confirmingDelete = false, errorRes = R.string.tx_invalid_amount) }
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, confirmingDelete = false, errorRes = e.errorMessageRes()) }
            }
        }
    }
}
