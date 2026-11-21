package com.jwp.app.feature.debts.list

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import uniffi.jwp_core.DebtSummary
import uniffi.jwp_core.DebtView

/** Trạng thái màn Sổ nợ. */
sealed interface DebtsUiState {
    data object Loading : DebtsUiState

    @Immutable
    data class Ready(
        val summary: DebtSummary,
        val debts: List<DebtView>,
    ) : DebtsUiState

    data class Failure(@StringRes val messageRes: Int) : DebtsUiState
}
