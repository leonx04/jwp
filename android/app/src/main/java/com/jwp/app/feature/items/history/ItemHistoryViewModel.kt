package com.jwp.app.feature.items.history

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.error.attempt
import com.jwp.app.core.error.errorMessageRes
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
            attempt {
                val purchases = gateway.query { it.itemHistory(nameKey) }
                _state.update { it.copy(purchases = purchases) }
            }.onFailure { e ->
                _state.update { it.copy(errorRes = e.errorMessageRes()) }
            }
        }
    }

    fun rename(newName: String) {
        if (_state.value.saving || newName.isBlank()) return
        _state.update { it.copy(saving = true, errorRes = null) }
        viewModelScope.launch {
            attempt {
                gateway.mutate { it.renameItem(nameKey, newName.trim()) }
                _state.update { it.copy(saving = false, renamed = true) }
            }.onFailure { e ->
                _state.update { it.copy(saving = false, errorRes = e.errorMessageRes()) }
            }
        }
    }
}
