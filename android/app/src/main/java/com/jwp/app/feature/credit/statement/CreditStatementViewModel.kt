package com.jwp.app.feature.credit.statement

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
import uniffi.jwp_core.AppException
import uniffi.jwp_core.CreditStatus
import uniffi.jwp_core.parseAmount

/** Trạng thái bảng sửa số phải trả của kỳ sao kê. */
@Immutable
data class CreditStatementState(
    val status: CreditStatus? = null,
    val amountText: String = "",
    val working: Boolean = false,
    @StringRes val errorRes: Int? = null,
    val done: Boolean = false,
) {
    val canSave: Boolean
        get() = status != null && !working && amountText.isNotBlank() &&
            amountText != status.statementAmount.toString()
}

class CreditStatementViewModel(
    private val gateway: CoreGateway,
    private val accountId: Long,
) : ViewModel() {

    private val _state = MutableStateFlow(CreditStatementState())
    val state: StateFlow<CreditStatementState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val status = gateway.query { core -> core.creditStatuses().firstOrNull { it.accountId == accountId } }
                _state.update {
                    it.copy(
                        status = status,
                        amountText = status?.statementAmount?.toString().orEmpty(),
                        errorRes = if (status == null) R.string.error_not_found else null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(errorRes = e.errorMessageRes()) }
            }
        }
    }

    fun setAmount(value: String) = _state.update { it.copy(amountText = value, errorRes = null) }

    fun save() = submit { parseAmount(_state.value.amountText) }

    /** Bỏ số tự nhập, quay về số tính từ các giao dịch trong kỳ. */
    fun useComputed() = submit { null }

    private fun submit(amount: () -> Long?) {
        if (_state.value.working) return
        _state.update { it.copy(working = true, errorRes = null) }
        viewModelScope.launch {
            try {
                gateway.mutate { core -> core.setCreditStatementAmount(accountId, amount()) }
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
