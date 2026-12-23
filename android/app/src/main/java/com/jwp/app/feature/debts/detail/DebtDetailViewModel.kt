package com.jwp.app.feature.debts.detail

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.R
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.data.DataChanges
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
import uniffi.jwp_core.DebtDetail
import uniffi.jwp_core.DebtPlan
import uniffi.jwp_core.DebtPlanInput
import uniffi.jwp_core.DebtRecordInput
import uniffi.jwp_core.DebtRecordType
import uniffi.jwp_core.JwpCore
import uniffi.jwp_core.parseAmount

/** Ô nhập kế hoạch trả góp. */
@Immutable
data class PlanFormState(
    val installmentsText: String = "",
    val firstDue: String = todayVn().plusMonths(1).toIso(),
    val amountEachText: String = "",
)

/** Trạng thái bảng chi tiết khoản nợ. */
@Immutable
data class DebtDetailState(
    val detail: DebtDetail? = null,
    val plan: DebtPlan? = null,
    /** Đang soạn kế hoạch trả góp. */
    val planForm: PlanFormState? = null,
    val accounts: List<Account> = emptyList(),
    /** Loại lần ghi đang soạn. */
    val kind: DebtRecordType = DebtRecordType.REPAY,
    /** Đang mở ô nhập một lần ghi (sau khi chọn Trả bớt / Vay thêm / Cộng lãi). */
    val composing: Boolean = false,
    /** Lần ghi vừa bấm xoá một lần; bấm lần hai mới xoá thật. */
    val confirmingRecordId: Long? = null,
    val amountText: String = "",
    val accountId: Long? = null,
    val loading: Boolean = true,
    val working: Boolean = false,
    /** Đã bấm xoá khoản nợ một lần; lần hai mới xoá thật. */
    val confirmingDelete: Boolean = false,
    @StringRes val errorRes: Int? = null,
    /** Khoản nợ đã bị xoá: đóng bảng. */
    val deleted: Boolean = false,
)

class DebtDetailViewModel(
    private val gateway: CoreGateway,
    private val changes: DataChanges,
    private val debtId: Long,
) : ViewModel() {

    private val _state = MutableStateFlow(DebtDetailState())
    val state: StateFlow<DebtDetailState> = _state.asStateFlow()

    init {
        reload()
    }

    private fun reload() {
        viewModelScope.launch {
            try {
                val loaded = gateway.query { Triple(it.getDebt(debtId), it.listAccounts(includeArchived = false), it.getDebtPlan(debtId)) }
                val (detail, accounts, plan) = loaded
                _state.update {
                    it.copy(
                        detail = detail,
                        plan = plan,
                        accounts = accounts,
                        loading = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, errorRes = e.errorMessageRes()) }
            }
        }
    }

    /** Mở ô nhập cho một loại lần ghi; số tiền luôn bắt đầu trống để không ghi nhầm cả khoản. */
    fun startRecord(value: DebtRecordType) =
        _state.update { it.copy(kind = value, composing = true, amountText = "", errorRes = null) }

    fun cancelRecord() = _state.update { it.copy(composing = false, amountText = "", errorRes = null) }

    fun setAmount(value: String) = _state.update { it.copy(amountText = value, errorRes = null) }
    fun setAccount(id: Long?) = _state.update { it.copy(accountId = id) }

    /** Ghi một lần trả bớt / vay thêm / cộng lãi. */
    fun addRecord() {
        val s = _state.value
        act(onDone = { _state.update { it.copy(composing = false, amountText = "") } }) {
            it.addDebtRecord(
                DebtRecordInput(
                    debtId = debtId,
                    kind = s.kind,
                    amount = parseAmount(s.amountText),
                    occurredAt = System.currentTimeMillis(),
                    note = null,
                    accountId = s.accountId,
                ),
            )
        }
    }

    /** Mở ô soạn kế hoạch trả góp; có sẵn kế hoạch thì điền lại giá trị cũ. */
    fun startPlan() = _state.update { s ->
        val plan = s.plan
        s.copy(
            planForm = if (plan != null) {
                PlanFormState(plan.installments.toString(), plan.firstDue, plan.amountEach.toString())
            } else {
                PlanFormState(amountEachText = s.detail?.view?.outstanding?.takeIf { it > 0 }?.toString().orEmpty())
            },
            errorRes = null,
        )
    }

    fun cancelPlan() = _state.update { it.copy(planForm = null) }

    fun setPlanInstallments(value: String) = editPlan { it.copy(installmentsText = value.filter(Char::isDigit)) }

    fun setPlanFirstDue(value: String) = editPlan { it.copy(firstDue = value) }

    fun setPlanAmountEach(value: String) = editPlan { it.copy(amountEachText = value) }

    private fun editPlan(change: (PlanFormState) -> PlanFormState) =
        _state.update { s -> s.planForm?.let { s.copy(planForm = change(it), errorRes = null) } ?: s }

    /** Lưu kế hoạch trả góp từ ô đang soạn. */
    fun savePlan() {
        val form = _state.value.planForm ?: return
        val installments = form.installmentsText.toUIntOrNull()
        if (installments == null) {
            _state.update { it.copy(errorRes = R.string.error_invalid_input) }
            return
        }
        act {
            it.setDebtPlan(
                DebtPlanInput(
                    debtId = debtId,
                    installments = installments,
                    firstDue = form.firstDue,
                    amountEach = parseAmount(form.amountEachText),
                ),
            )
        }
        _state.update { it.copy(planForm = null) }
    }

    fun clearPlan() = act { it.clearDebtPlan(debtId) }

    /** Xoá một lần ghi cần chạm hai lần để khỏi xoá nhầm. */
    fun deleteRecord(recordId: Long) {
        if (_state.value.confirmingRecordId != recordId) {
            _state.update { it.copy(confirmingRecordId = recordId) }
            return
        }
        act { it.deleteDebtRecord(recordId) }
    }

    fun deleteDebt() {
        val s = _state.value
        if (s.working) return
        if (!s.confirmingDelete) {
            _state.update { it.copy(confirmingDelete = true) }
            return
        }
        act(afterDelete = true) { it.deleteDebt(debtId) }
    }

    private fun act(afterDelete: Boolean = false, onDone: (() -> Unit)? = null, block: (JwpCore) -> Unit) {
        if (_state.value.working) return
        _state.update { it.copy(working = true, errorRes = null) }
        viewModelScope.launch {
            try {
                gateway.mutate(block = block)
                if (afterDelete) {
                    _state.update { it.copy(working = false, deleted = true) }
                } else {
                    _state.update { it.copy(working = false, confirmingDelete = false, confirmingRecordId = null) }
                    onDone?.invoke()
                    reload()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AppException.InvalidInput) {
                _state.update { it.copy(working = false, errorRes = R.string.tx_invalid_amount) }
            } catch (e: Exception) {
                _state.update { it.copy(working = false, confirmingDelete = false, errorRes = e.errorMessageRes()) }
            }
        }
    }
}
