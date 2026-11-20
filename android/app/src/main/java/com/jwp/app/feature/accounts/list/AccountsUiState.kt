package com.jwp.app.feature.accounts.list

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import uniffi.jwp_core.Account

/** Trạng thái màn Ví. */
sealed interface AccountsUiState {
    data object Loading : AccountsUiState

    @Immutable
    data class Ready(
        /** Mọi ví, kể cả đã lưu trữ, theo thứ tự hiển thị. */
        val accounts: List<Account>,
        val total: Long,
    ) : AccountsUiState {
        val active: List<Account> get() = accounts.filter { !it.archived }
        val archived: List<Account> get() = accounts.filter { it.archived }
    }

    data class Failure(@StringRes val messageRes: Int) : AccountsUiState
}
