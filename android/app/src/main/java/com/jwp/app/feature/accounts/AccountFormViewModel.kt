package com.jwp.app.feature.accounts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.error.errorMessageRes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uniffi.jwp_core.AccountInput
import uniffi.jwp_core.AccountKind
import uniffi.jwp_core.parseAmountSigned

class AccountFormViewModel(private val gateway: CoreGateway) : ViewModel() {

    private val _state = MutableStateFlow(AccountFormState())
    val state: StateFlow<AccountFormState> = _state.asStateFlow()

    fun setName(value: String) = _state.update { it.copy(name = value, errorRes = null) }

    fun setKind(value: AccountKind) = _state.update { it.copy(kind = value) }

    fun setBalance(value: String) = _state.update { it.copy(balanceText = value, errorRes = null) }

    fun setIncludeInTotal(value: Boolean) = _state.update { it.copy(includeInTotal = value) }

    fun save() {
        val current = _state.value
        if (current.saving) return
        _state.update { it.copy(saving = true, errorRes = null) }
        viewModelScope.launch {
            try {
                gateway.mutate { core ->
                    val balance = current.balanceText.trim().ifEmpty { null }?.let(::parseAmountSigned) ?: 0L
                    core.createAccount(
                        AccountInput(
                            name = current.name,
                            kind = current.kind,
                            initialBalance = balance,
                            includeInTotal = current.includeInTotal,
                        ),
                    )
                }
                _state.update { it.copy(saving = false, done = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, errorRes = e.errorMessageRes()) }
            }
        }
    }
}
