package com.jwp.app.feature.tet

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
import uniffi.jwp_core.TetPlan
import uniffi.jwp_core.TetSpend
import uniffi.jwp_core.parseAmount

/** Trạng thái màn Quỹ Tết. */
@Immutable
data class TetState(
    val expectedSpendText: String = "",
    val bonusText: String = "",
    val countBonus: Boolean = false,
    val savedText: String = "",
    /** Tết trước chi thêm bao nhiêu; `null` nếu chưa đủ lịch sử. */
    val lastExtra: TetSpend? = null,
    val plan: TetPlan? = null,
    val working: Boolean = false,
    @StringRes val errorRes: Int? = null,
)

class TetViewModel(private val gateway: CoreGateway) : ViewModel() {

    private val _state = MutableStateFlow(TetState())
    val state: StateFlow<TetState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            runCatching { gateway.query { it.lastTetExtraSpend() } }
                .onSuccess { extra ->
                    _state.update {
                        // Gợi ý sẵn số chi dự kiến bằng mức chi thêm của Tết trước (làm tròn nghìn)
                        it.copy(
                            lastExtra = extra,
                            expectedSpendText = if (it.expectedSpendText.isEmpty() && extra != null && extra.extra > 0) {
                                ((extra.extra + ROUND_TO / 2) / ROUND_TO * ROUND_TO).toString()
                            } else {
                                it.expectedSpendText
                            },
                        )
                    }
                }
        }
    }

    private fun edit(change: (TetState) -> TetState) = _state.update { change(it).copy(plan = null, errorRes = null) }

    fun setExpectedSpend(value: String) = edit { it.copy(expectedSpendText = value) }
    fun setBonus(value: String) = edit { it.copy(bonusText = value) }
    fun setCountBonus(value: Boolean) = edit { it.copy(countBonus = value) }
    fun setSaved(value: String) = edit { it.copy(savedText = value) }

    fun calculate() {
        val s = _state.value
        _state.update { it.copy(working = true, errorRes = null) }
        viewModelScope.launch {
            try {
                val plan = gateway.query { core ->
                    core.tetPlan(
                        expectedSpend = parseAmount(s.expectedSpendText),
                        expectedBonus = s.bonusText.trim().takeIf { it.isNotEmpty() }?.let(::parseAmount) ?: 0L,
                        countBonus = s.countBonus,
                        saved = s.savedText.trim().takeIf { it.isNotEmpty() }?.let(::parseAmount) ?: 0L,
                    )
                }
                _state.update { it.copy(working = false, plan = plan) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(working = false, errorRes = e.errorMessageRes()) }
            }
        }
    }

    private companion object {
        /** Làm tròn số gợi ý đến hàng nghìn. */
        const val ROUND_TO = 1_000L
    }
}
