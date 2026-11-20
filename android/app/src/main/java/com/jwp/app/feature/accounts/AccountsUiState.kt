package com.jwp.app.feature.accounts

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import uniffi.jwp_core.Account

/** Trạng thái màn Ví. */
sealed interface AccountsUiState {
    data object Loading : AccountsUiState

    @Immutable
    data class Ready(val accounts: List<Account>, val total: Long) : AccountsUiState

    data class Failure(@StringRes val messageRes: Int) : AccountsUiState
}
