package com.jwp.app.feature.accounts.common

import androidx.annotation.StringRes
import com.jwp.app.R
import uniffi.jwp_core.AccountKind

/** Thứ tự các loại ví trong danh sách chọn. */
val ACCOUNT_KINDS: List<AccountKind> = listOf(
    AccountKind.CASH,
    AccountKind.BANK,
    AccountKind.EWALLET,
    AccountKind.CREDIT,
    AccountKind.OTHER,
)

@StringRes
fun AccountKind.labelRes(): Int = when (this) {
    AccountKind.CASH -> R.string.account_kind_cash
    AccountKind.BANK -> R.string.account_kind_bank
    AccountKind.EWALLET -> R.string.account_kind_ewallet
    AccountKind.CREDIT -> R.string.account_kind_credit
    AccountKind.OTHER -> R.string.account_kind_other
}
