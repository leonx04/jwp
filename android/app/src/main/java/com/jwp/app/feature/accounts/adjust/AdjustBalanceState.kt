package com.jwp.app.feature.accounts.adjust

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import uniffi.jwp_core.Account

/** Trạng thái form điều chỉnh số dư của một ví. */
@Immutable
data class AdjustBalanceState(
    val account: Account? = null,
    /** Số dư thực tế người dùng gõ (cho phép số âm). */
    val targetText: String = "",
    val loading: Boolean = true,
    val saving: Boolean = false,
    /** Số dư đã khớp nên không cần ghi thêm gì. */
    val alreadyMatches: Boolean = false,
    @StringRes val errorRes: Int? = null,
    val done: Boolean = false,
)
