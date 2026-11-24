package com.jwp.app.feature.ask

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.error.errorMessageRes
import com.jwp.app.feature.lookup.data.Lookups
import com.jwp.app.feature.lookup.data.loadLookups
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uniffi.jwp_core.Answer

/** Số câu hỏi gần nhất giữ lại trên màn hình. */
private const val HISTORY_SIZE = 6

/** Một câu hỏi và câu trả lời của nó. */
@Immutable
data class AskEntry(val question: String, val answer: Answer)

@Immutable
data class AskState(
    val input: String = "",
    val history: List<AskEntry> = emptyList(),
    val lookups: Lookups = Lookups.Empty,
    val working: Boolean = false,
    @StringRes val errorRes: Int? = null,
)

/** Hỏi đáp tiếng Việt: gõ câu hỏi, lõi Rust hiểu bằng luật và trả lời từ dữ liệu trên máy. */
class AskViewModel(private val gateway: CoreGateway) : ViewModel() {

    private val _state = MutableStateFlow(AskState())
    val state: StateFlow<AskState> = _state.asStateFlow()

    fun setInput(value: String) = _state.update { it.copy(input = value, errorRes = null) }

    /** Điền sẵn một câu mẫu rồi hỏi luôn. */
    fun askExample(question: String) {
        _state.update { it.copy(input = question) }
        ask()
    }

    fun ask() {
        val question = _state.value.input.trim()
        if (question.isEmpty() || _state.value.working) return
        _state.update { it.copy(working = true, errorRes = null) }
        viewModelScope.launch {
            try {
                val (answer, lookups) = gateway.query { it.ask(question) to it.loadLookups() }
                _state.update {
                    it.copy(
                        input = "",
                        history = (listOf(AskEntry(question, answer)) + it.history).take(HISTORY_SIZE),
                        lookups = lookups,
                        working = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(working = false, errorRes = e.errorMessageRes()) }
            }
        }
    }
}
