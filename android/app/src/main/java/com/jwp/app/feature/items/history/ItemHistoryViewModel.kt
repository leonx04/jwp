package com.jwp.app.feature.items.history

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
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
import uniffi.jwp_core.ItemPurchase

@Immutable
data class ItemHistoryState(
    val purchases: List<ItemPurchase> = emptyList(),
    val saving: Boolean = false,
    val renamed: Boolean = false,
    @StringRes val errorRes: Int? = null,
)

class ItemHistoryViewModel(private val gateway: CoreGateway, private val nameKey: String) : ViewModel() {

    private val _state = MutableStateFlow(ItemHistoryState())
    val state: StateFlow<ItemHistoryState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val purchases = gateway.query { it.itemHistory(nameKey) }
                _state.update { it.copy(purchases = purchases) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(errorRes = e.errorMessageRes()) }
            }
        }
    }

    fun rename(newName: String) {
        if (_state.value.saving || newName.isBlank()) return
        _state.update { it.copy(saving = true, errorRes = null) }
        viewModelScope.launch {
            try {
                gateway.mutate { it.renameItem(nameKey, newName.trim()) }
                _state.update { it.copy(saving = false, renamed = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, errorRes = e.errorMessageRes()) }
            }
        }
    }
}
