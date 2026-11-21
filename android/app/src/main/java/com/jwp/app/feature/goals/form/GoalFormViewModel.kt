package com.jwp.app.feature.goals.form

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
import uniffi.jwp_core.Account
import uniffi.jwp_core.AppException
import uniffi.jwp_core.GoalInput
import uniffi.jwp_core.JwpCore
import uniffi.jwp_core.parseAmount

/** Số ngày mặc định từ hôm nay đến hạn khi người dùng bật "đặt hạn". */
private const val DEFAULT_DEADLINE_DAYS = 180L

/** Trạng thái form tạo / sửa mục tiêu. */
@Immutable
data class GoalFormState(
    val editing: Boolean,
    val name: String = "",
    val targetText: String = "",
    /** Số đã góp tay (chỉ khi không gắn ví). */
    val savedText: String = "",
    val accountId: Long? = null,
    val hasDeadline: Boolean = false,
    val deadline: String = todayVn().plusDays(DEFAULT_DEADLINE_DAYS).toIso(),
    val color: String? = null,
    /** Số tiền góp / rút nhập trong phần "góp thêm". */
    val contributeText: String = "",
    val accounts: List<Account> = emptyList(),
    val loading: Boolean = true,
    val saving: Boolean = false,
    val confirmingDelete: Boolean = false,
    @StringRes val errorRes: Int? = null,
    val done: Boolean = false,
)

class GoalFormViewModel(
    private val gateway: CoreGateway,
    private val goalId: Long?,
) : ViewModel() {

    private val _state = MutableStateFlow(GoalFormState(editing = goalId != null))
    val state: StateFlow<GoalFormState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val (accounts, view) = gateway.query { core ->
                    core.listAccounts(includeArchived = false) to goalId?.let { id -> core.listGoals().first { it.goal.id == id } }
                }
                _state.update {
                    val goal = view?.goal
                    it.copy(
                        loading = false,
                        accounts = accounts,
                        name = goal?.name ?: it.name,
                        targetText = goal?.targetAmount?.toString() ?: it.targetText,
                        savedText = goal?.savedAmount?.takeIf { s -> s > 0 }?.toString().orEmpty(),
                        accountId = goal?.accountId,
                        hasDeadline = goal?.deadline != null,
                        deadline = goal?.deadline ?: it.deadline,
                        color = goal?.color,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, errorRes = e.errorMessageRes()) }
            }
        }
    }

    fun setName(value: String) = _state.update { it.copy(name = value, errorRes = null) }
    fun setTarget(value: String) = _state.update { it.copy(targetText = value, errorRes = null) }
    fun setSaved(value: String) = _state.update { it.copy(savedText = value, errorRes = null) }
    fun setAccount(id: Long?) = _state.update { it.copy(accountId = id) }
    fun setHasDeadline(value: Boolean) = _state.update { it.copy(hasDeadline = value) }
    fun setDeadline(value: String) = _state.update { it.copy(deadline = value) }
    fun setColor(value: String) = _state.update { it.copy(color = value) }
    fun setContribute(value: String) = _state.update { it.copy(contributeText = value, errorRes = null) }

    fun save() {
        val s = _state.value
        write(s) { core ->
            val input = GoalInput(
                name = s.name,
                targetAmount = parseAmount(s.targetText),
                accountId = s.accountId,
                savedAmount = if (s.accountId == null) s.savedText.trim().takeIf { it.isNotEmpty() }?.let(::parseAmount) ?: 0L else 0L,
                deadline = if (s.hasDeadline) s.deadline else null,
                icon = null,
                color = s.color,
                note = null,
            )
            if (goalId == null) core.createGoal(input) else core.updateGoal(goalId, input)
        }
    }

    /** Góp thêm (`sign = 1`) hoặc rút bớt (`sign = -1`) số đã góp tay. */
    fun contribute(sign: Int) {
        val id = goalId ?: return
        val s = _state.value
        write(s) { core -> core.contributeGoal(id, parseAmount(s.contributeText) * sign) }
    }

    /** Lần bấm đầu chỉ hỏi lại; lần hai mới xoá. */
    fun delete() {
        val id = goalId ?: return
        val s = _state.value
        if (s.saving) return
        if (!s.confirmingDelete) {
            _state.update { it.copy(confirmingDelete = true) }
            return
        }
        write(s) { it.deleteGoal(id) }
    }

    private fun write(current: GoalFormState, block: (JwpCore) -> Unit) {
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
