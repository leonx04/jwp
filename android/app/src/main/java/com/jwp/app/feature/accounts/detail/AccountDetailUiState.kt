package com.jwp.app.feature.accounts.detail

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.jwp.app.core.timeline.DayGroup
import com.jwp.app.feature.lookup.data.Lookups
import uniffi.jwp_core.Account
import uniffi.jwp_core.CreditStatus

/** Số dòng lịch sử hiển thị trong chi tiết ví. */
const val ACCOUNT_HISTORY_LIMIT = 100

/** Trạng thái màn chi tiết ví. */
sealed interface AccountDetailUiState {
    data object Loading : AccountDetailUiState

    @Immutable
    data class Ready(
        val account: Account,
        /** Hạn mức còn lại của ví trả sau (hạn mức + số dư âm); `null` nếu không có hạn mức. */
        val availableCredit: Long?,
        /** Tình trạng sao kê của ví trả sau; `null` nếu không phải ví trả sau. */
        val credit: CreditStatus?,
        val groups: List<DayGroup>,
        val lookups: Lookups,
    ) : AccountDetailUiState

    data class Failure(@StringRes val messageRes: Int) : AccountDetailUiState
}
