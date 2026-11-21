package com.jwp.app.feature.settings.preferences

import androidx.compose.runtime.Immutable
import com.jwp.app.feature.settings.currency.CurrencyOption
import com.jwp.app.ui.theme.mode.ThemeMode

/** Tuỳ chọn giao diện của người dùng. `loaded = false` khi chưa đọc xong từ DB. */
@Immutable
data class Preferences(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val hideBalance: Boolean = false,
    val currency: CurrencyOption = CurrencyOption.Default,
    val loaded: Boolean = false,
)
