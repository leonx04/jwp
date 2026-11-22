package com.jwp.app.feature.settings.preferences

import androidx.compose.runtime.Immutable
import com.jwp.app.feature.settings.currency.CurrencyOption
import com.jwp.app.feature.settings.notifications.NotificationPrefs
import com.jwp.app.ui.theme.mode.ThemeMode

/** Tuỳ chọn giao diện của người dùng. `loaded = false` khi chưa đọc xong từ DB. */
@Immutable
data class Preferences(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val hideBalance: Boolean = false,
    val currency: CurrencyOption = CurrencyOption.Default,
    /** Màu chủ đạo `#rrggbb`; `null` dùng màu mặc định của chủ đề. */
    val accent: String? = null,
    val notifications: NotificationPrefs = NotificationPrefs(),
    val loaded: Boolean = false,
)
