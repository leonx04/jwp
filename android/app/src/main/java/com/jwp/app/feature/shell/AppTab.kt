package com.jwp.app.feature.shell

import androidx.annotation.StringRes
import com.jwp.app.R
import com.jwp.app.ui.components.JwpIcon

/** Các tab chính, theo thứ tự hiển thị trên thanh tab. */
enum class AppTab(@StringRes val titleRes: Int, val icon: JwpIcon) {
    TODAY(R.string.tab_today, JwpIcon.HOME),
    TRANSACTIONS(R.string.tab_transactions, JwpIcon.LIST),
    ACCOUNTS(R.string.tab_accounts, JwpIcon.WALLET),
    SETTINGS(R.string.tab_settings, JwpIcon.SETTINGS),
}
