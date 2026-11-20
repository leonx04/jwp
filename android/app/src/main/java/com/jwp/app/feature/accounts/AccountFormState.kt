package com.jwp.app.feature.accounts

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import uniffi.jwp_core.AccountKind

/** Trạng thái form tạo ví. */
@Immutable
data class AccountFormState(
    val name: String = "",
    val kind: AccountKind = AccountKind.CASH,
    /** Số dư ban đầu người dùng gõ (cho phép `-`, `k`, `tr`...); trống nghĩa là 0. */
    val balanceText: String = "",
    val includeInTotal: Boolean = true,
    val saving: Boolean = false,
    @StringRes val errorRes: Int? = null,
    /** `true` sau khi lưu xong; màn hình đóng form. */
    val done: Boolean = false,
)
