package com.jwp.app.feature.accounts.form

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
import uniffi.jwp_core.Account
import uniffi.jwp_core.AccountInput
import uniffi.jwp_core.AccountKind
import uniffi.jwp_core.AppException
import uniffi.jwp_core.parseAmount
import uniffi.jwp_core.parseAmountSigned

/** Form tạo ví (`accountId == null`) hoặc sửa ví có sẵn. */
class AccountFormViewModel(
    private val gateway: CoreGateway,
    private val accountId: Long?,
) : ViewModel() {

    private val _state = MutableStateFlow(AccountFormState(editing = accountId != null))
    val state: StateFlow<AccountFormState> = _state.asStateFlow()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        try {
            val (account, others) = gateway.query { core ->
                core.run {
                    (accountId?.let(::getAccount)) to listAccounts(includeArchived = false).filter { it.id != accountId }
                }
            }
            _state.update { it.fillFrom(account, others) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(loading = false, errorRes = e.errorMessageRes()) }
        }
    }

    private fun AccountFormState.fillFrom(account: Account?, others: List<Account>): AccountFormState {
        val base = copy(otherAccounts = others, loading = false)
        account ?: return base
        return base.copy(
            name = account.name,
            kind = account.kind,
            balanceText = if (account.initialBalance != 0L) account.initialBalance.toString() else "",
            includeInTotal = account.includeInTotal,
            color = account.color,
            icon = account.icon,
            limitText = account.creditLimit?.toString().orEmpty(),
            statementDayText = account.statementDay?.toString().orEmpty(),
            dueDayText = account.dueDay?.toString().orEmpty(),
            paymentAccountId = account.paymentAccountId,
            archived = account.archived,
        )
    }

    fun setName(value: String) = _state.update { it.copy(name = value, errorRes = null) }

    fun setKind(value: AccountKind) = _state.update { it.copy(kind = value) }

    fun setBalance(value: String) = _state.update { it.copy(balanceText = value, errorRes = null) }

    fun setIncludeInTotal(value: Boolean) = _state.update { it.copy(includeInTotal = value) }

    fun setColor(value: String) = _state.update { it.copy(color = value) }

    fun setIcon(value: String?) = _state.update { it.copy(icon = value) }

    fun setLimit(value: String) = _state.update { it.copy(limitText = value, errorRes = null) }

    fun setStatementDay(value: String) =
        _state.update { it.copy(statementDayText = value.filter(Char::isDigit).take(2), errorRes = null) }

    fun setDueDay(value: String) =
        _state.update { it.copy(dueDayText = value.filter(Char::isDigit).take(2), errorRes = null) }

    fun setPaymentAccount(id: Long?) = _state.update { it.copy(paymentAccountId = id) }

    fun save() {
        val current = _state.value
        if (current.saving) return
        _state.update { it.copy(saving = true, errorRes = null) }
        viewModelScope.launch {
            try {
                gateway.mutate { core ->
                    val input = AccountInput(
                        name = current.name,
                        kind = current.kind,
                        initialBalance = current.balanceText.trim().ifEmpty { null }?.let(::parseAmountSigned) ?: 0L,
                        color = current.color,
                        icon = current.icon,
                        includeInTotal = current.includeInTotal,
                        creditLimit = if (current.isCredit) current.limitText.trim().ifEmpty { null }?.let(::parseAmount) else null,
                        statementDay = if (current.isCredit) current.statementDayText.toLongOrNull() else null,
                        dueDay = if (current.isCredit) current.dueDayText.toLongOrNull() else null,
                        paymentAccountId = if (current.isCredit) current.paymentAccountId else null,
                    )
                    if (accountId == null) core.createAccount(input) else core.updateAccount(accountId, input)
                }
                _state.update { it.copy(saving = false, done = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AppException.InvalidInput) {
                _state.update { it.copy(saving = false, errorRes = R.string.accounts_invalid_input) }
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, errorRes = e.errorMessageRes()) }
            }
        }
    }

    /** Lưu trữ hoặc bỏ lưu trữ ví đang sửa (không xoá để giữ lịch sử giao dịch). */
    fun toggleArchive() {
        val id = accountId ?: return
        val current = _state.value
        if (current.saving) return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                gateway.mutate { it.archiveAccount(id, !current.archived) }
                _state.update { it.copy(saving = false, done = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, errorRes = e.errorMessageRes()) }
            }
        }
    }
}
