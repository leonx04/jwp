package com.jwp.app.feature.goals.list

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import uniffi.jwp_core.GoalView

/** Trạng thái màn Mục tiêu tiết kiệm. */
sealed interface GoalsUiState {
    data object Loading : GoalsUiState

    @Immutable
    data class Ready(val goals: List<GoalView>) : GoalsUiState

    data class Failure(@StringRes val messageRes: Int) : GoalsUiState
}
