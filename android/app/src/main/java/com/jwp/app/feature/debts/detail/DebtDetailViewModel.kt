package com.jwp.app.feature.debts.detail

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.R
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.data.DataChanges
import com.jwp.app.core.error.errorMessageRes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uniffi.jwp_core.Account
import uniffi.jwp_core.AppException
import uniffi.jwp_core.DebtDetail
import uniffi.jwp_core.DebtRecordInput
import uniffi.jwp_core.DebtRecordType
import uniffi.jwp_core.JwpCore
import uniffi.jwp_core.parseAmount

/** Trạng thái bảng chi tiết khoản nợ. */
@Immutable
data class DebtDetailState(
    val detail: DebtDetail? = null,
    val accounts: List<Account> = emptyList(),
    /** Loại lần ghi đang soạn. */
    val kind: DebtRecordType = DebtRecordType.REPAY,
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
                val (detail, accounts) = gateway.query { it.getDebt(debtId) to it.listAccounts(includeArchived = false) }
                _state.update {
                    it.copy(
                        detail = detail,
                        accounts = accounts,
                        // Mặc định tiền trả bằng số còn nợ để trả một lần là xong
                        amountText = if (it.amountText.isEmpty() && it.kind == DebtRecordType.REPAY) {
                            detail.view.outstanding.takeIf { v -> v > 0 }?.toString().orEmpty()
                        } else {
                            it.amountText
                        },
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

    fun setKind(value: DebtRecordType) = _state.update { it.copy(kind = value, errorRes = null) }
    fun setAmount(value: String) = _state.update { it.copy(amountText = value, errorRes = null) }
    fun setAccount(id: Long?) = _state.update { it.copy(accountId = id) }

    /** Ghi một lần trả bớt / vay thêm / cộng lãi. */
    fun addRecord() {
        val s = _state.value
        act {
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
        _state.update { it.copy(amountText = "") }
    }

    fun deleteRecord(recordId: Long) = act { it.deleteDebtRecord(recordId) }

    fun deleteDebt() {
        val s = _state.value
        if (s.working) return
        if (!s.confirmingDelete) {
            _state.update { it.copy(confirmingDelete = true) }
            return
        }
        act(afterDelete = true) { it.deleteDebt(debtId) }
    }

    private fun act(afterDelete: Boolean = false, block: (JwpCore) -> Unit) {
        if (_state.value.working) return
        _state.update { it.copy(working = true, errorRes = null) }
        viewModelScope.launch {
            try {
                gateway.mutate(block = block)
                if (afterDelete) {
                    _state.update { it.copy(working = false, deleted = true) }
                } else {
                    _state.update { it.copy(working = false, confirmingDelete = false) }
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
