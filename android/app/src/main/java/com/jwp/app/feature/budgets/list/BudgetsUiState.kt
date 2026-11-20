package com.jwp.app.feature.budgets.list

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import uniffi.jwp_core.BudgetProgress

/** Trạng thái màn danh sách ngân sách. */
sealed interface BudgetsUiState {
    data object Loading : BudgetsUiState

    @Immutable
    data class Ready(val budgets: List<BudgetProgress>) : BudgetsUiState

    data class Failure(@StringRes val messageRes: Int) : BudgetsUiState
}

/** Ngày bắt đầu kỳ chung cho ngân sách không tự đặt: mùng 1. */
const val DEFAULT_CYCLE_START_DAY = 1u
