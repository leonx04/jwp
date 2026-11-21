package com.jwp.app.feature.reconcile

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
import uniffi.jwp_core.ReconcileResult
import uniffi.jwp_core.parseAmountSigned

/** Trạng thái bảng đối chiếu số dư. */
@Immutable
data class ReconcileState(
    val accountName: String = "",
    /** Số dư thật người dùng gõ; Rust đọc ra số đồng. */
    val realText: String = "",
    val result: ReconcileResult? = null,
    val working: Boolean = false,
    @StringRes val errorRes: Int? = null,
    val done: Boolean = false,
)

class ReconcileViewModel(
    private val gateway: CoreGateway,
    private val accountId: Long,
) : ViewModel() {

    private val _state = MutableStateFlow(ReconcileState())
    val state: StateFlow<ReconcileState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            runCatching { gateway.query { it.getAccount(accountId).name } }
                .onSuccess { name -> _state.update { it.copy(accountName = name) } }
        }
    }

    fun setReal(value: String) = _state.update { it.copy(realText = value, result = null, errorRes = null) }

    fun check() {
        val s = _state.value
        if (s.working) return
        _state.update { it.copy(working = true, errorRes = null) }
        viewModelScope.launch {
            try {
                val result = gateway.query { it.reconcileAccount(accountId, parseAmountSigned(s.realText)) }
                _state.update { it.copy(working = false, result = result) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AppException.InvalidInput) {
                _state.update { it.copy(working = false, errorRes = R.string.tx_invalid_amount) }
            } catch (e: Exception) {
                _state.update { it.copy(working = false, errorRes = e.errorMessageRes()) }
            }
        }
    }

    /** Ghi khoản điều chỉnh để số dư trong app bằng số dư thật. */
    fun adjust() {
        val result = _state.value.result ?: return
        if (_state.value.working) return
        _state.update { it.copy(working = true) }
        viewModelScope.launch {
            try {
                gateway.mutate { it.adjustBalance(accountId, result.realBalance, System.currentTimeMillis()) }
                _state.update { it.copy(working = false, done = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(working = false, errorRes = e.errorMessageRes()) }
            }
        }
    }
}
