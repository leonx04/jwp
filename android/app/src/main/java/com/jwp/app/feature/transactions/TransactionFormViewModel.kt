package com.jwp.app.feature.transactions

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
import uniffi.jwp_core.Flow
import uniffi.jwp_core.TransactionInput
import uniffi.jwp_core.parseAmount

class TransactionFormViewModel(
    private val gateway: CoreGateway,
    initialKind: Flow,
) : ViewModel() {

    private val _state = MutableStateFlow(TransactionFormState(kind = initialKind))
    val state: StateFlow<TransactionFormState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val (accounts, categories) = gateway.query { core ->
                    core.listAccounts(includeArchived = false) to core.listCategories(includeArchived = false)
                }
                _state.update { it.copy(accounts = accounts, categories = categories, loading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, errorRes = e.errorMessageRes()) }
            }
        }
    }

    fun setKind(value: Flow) = _state.update { it.copy(kind = value) }

    fun setAmount(value: String) = _state.update { it.copy(amountText = value, errorRes = null) }

    fun setAccount(id: Long) = _state.update { it.copy(accountId = id) }

    fun setCategory(id: Long?) = _state.update { it.copy(categoryId = id) }

    fun setNote(value: String) = _state.update { it.copy(note = value) }

    fun save() {
        val current = _state.value
        val accountId = current.effectiveAccountId ?: return
        if (current.saving) return
        _state.update { it.copy(saving = true, errorRes = null) }
        viewModelScope.launch {
            try {
                gateway.mutate { core ->
                    core.createTransaction(
                        TransactionInput(
                            accountId = accountId,
                            categoryId = current.effectiveCategoryId,
                            kind = current.kind,
                            amount = parseAmount(current.amountText),
                            note = current.note.trim().ifEmpty { null },
                            occurredAt = System.currentTimeMillis(),
                        ),
                    )
                }
                _state.update { it.copy(saving = false, done = true) }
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
