package com.jwp.app.feature.checkup.list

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
import uniffi.jwp_core.WalletBalance
import uniffi.jwp_core.parseAmount

/** Một ví đang đối chiếu: số trong app và chữ người dùng gõ (rỗng = coi như khớp). */
@Immutable
data class CheckupRow(val account: Account, val text: String = "", val real: Long? = null, val invalid: Boolean = false) {
    /** Chênh lệch thật − app; `null` nếu chưa nhập số. */
    val diff: Long? get() = real?.let { it - account.balance }
}

@Immutable
data class CheckupState(
    val rows: List<CheckupRow> = emptyList(),
    val daysSince: Int? = null,
    val loading: Boolean = true,
    val saving: Boolean = false,
    @StringRes val errorRes: Int? = null,
    /** Đã chốt: số ví được điều chỉnh. */
    val adjusted: Int? = null,
) {
    val changedCount: Int get() = rows.count { (it.diff ?: 0L) != 0L }
    val canConfirm: Boolean get() = !loading && !saving && adjusted == null && rows.isNotEmpty() && rows.none { it.invalid }
}

/** Số dư thật cần gửi xuống lõi: chỉ những ví đã nhập và khác số trong app. */
fun balancesToConfirm(rows: List<CheckupRow>): List<WalletBalance> =
    rows.filter { (it.diff ?: 0L) != 0L }.mapNotNull { row -> row.real?.let { WalletBalance(row.account.id, it) } }

/**
 * Đọc số dư người dùng gõ: nhận `0`, số âm (ví nợ) và kiểu gõ tắt `1,5tr`. `parse` đọc phần số dương.
 * Trả `null` nếu không hiểu.
 */
fun readBalance(text: String, parse: (String) -> Long): Long? {
    val trimmed = text.trim()
    val negative = trimmed.startsWith('-')
    val body = trimmed.removePrefix("-").trim()
    if (body.isEmpty()) return null
    if (body.all { it == '0' }) return 0L
    return runCatching { parse(body) }.getOrNull()?.let { if (negative) -it else it }
}

class CheckupViewModel(private val gateway: CoreGateway) : ViewModel() {

    private val _state = MutableStateFlow(CheckupState())
    val state: StateFlow<CheckupState> = _state.asStateFlow()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        try {
            val (accounts, status) = gateway.query { it.listAccounts(includeArchived = false) to it.checkupStatus() }
            _state.value = CheckupState(rows = accounts.map { CheckupRow(it) }, daysSince = status.daysSince?.toInt(), loading = false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(loading = false, errorRes = e.errorMessageRes()) }
        }
    }

    fun setBalance(accountId: Long, text: String) = _state.update { current ->
        val real = readBalance(text, ::parseAmount)
        current.copy(
            errorRes = null,
            rows = current.rows.map {
                if (it.account.id != accountId) it else it.copy(text = text, real = real, invalid = text.isNotBlank() && real == null)
            },
        )
    }

    fun confirm() {
        val current = _state.value
        if (!current.canConfirm) return
        _state.update { it.copy(saving = true, errorRes = null) }
        viewModelScope.launch {
            try {
                val adjusted = gateway.mutate { it.confirmCheckup(balancesToConfirm(current.rows)) }
                _state.update { it.copy(saving = false, adjusted = adjusted.toInt()) }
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
