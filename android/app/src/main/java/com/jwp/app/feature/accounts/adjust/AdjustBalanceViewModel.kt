package com.jwp.app.feature.accounts.adjust

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.error.errorMessageRes
import com.jwp.app.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uniffi.jwp_core.AppException
import uniffi.jwp_core.parseAmountSigned

/**
 * Đưa số dư ví về đúng số thực tế bằng một giao dịch thu/chi bù chênh lệch
 * (được đánh dấu là điều chỉnh nên không tính vào thống kê thu/chi).
 */
class AdjustBalanceViewModel(
    private val gateway: CoreGateway,
    private val accountId: Long,
) : ViewModel() {

    private val _state = MutableStateFlow(AdjustBalanceState())
    val state: StateFlow<AdjustBalanceState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val account = gateway.query { it.getAccount(accountId) }
                _state.update { it.copy(account = account, loading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, errorRes = e.errorMessageRes()) }
            }
        }
    }

    fun setTarget(value: String) =
        _state.update { it.copy(targetText = value, errorRes = null, alreadyMatches = false) }

    fun save() {
        val current = _state.value
        if (current.saving) return
        _state.update { it.copy(saving = true, errorRes = null) }
        viewModelScope.launch {
            try {
                val created = gateway.mutate { core ->
                    core.adjustBalance(accountId, parseAmountSigned(current.targetText), System.currentTimeMillis())
                }
                _state.update {
                    if (created == null) it.copy(saving = false, alreadyMatches = true)
                    else it.copy(saving = false, done = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AppException.InvalidInput) {
                _state.update { it.copy(saving = false, errorRes = R.string.tx_invalid_amount) }
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, errorRes = e.errorMessageRes()) }
            }
        }
    }
}
