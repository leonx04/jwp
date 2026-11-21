package com.jwp.app.feature.settings.preferences

import com.jwp.app.core.data.CoreGateway
import com.jwp.app.feature.settings.currency.CurrencyOption
import com.jwp.app.ui.theme.mode.ThemeMode

/** Đọc/ghi tuỳ chọn giao diện trong DB. Ghi cài đặt không làm các màn hình số liệu tải lại. */
class PreferencesRepository(private val gateway: CoreGateway) {

    suspend fun load(): Preferences = gateway.query { core ->
        Preferences(
            theme = ThemeMode.fromStorage(core.getSetting(SettingKey.THEME.key)),
            hideBalance = core.getSetting(SettingKey.HIDE_BALANCE.key) == FLAG_ON,
            currency = CurrencyOption.fromStorage(core.getSetting(SettingKey.CURRENCY.key)),
            accent = core.getSetting(SettingKey.ACCENT.key)?.takeIf { it.isNotEmpty() },
            loaded = true,
        )
    }

    suspend fun saveTheme(mode: ThemeMode) {
        gateway.mutate(notify = false) { it.setSetting(SettingKey.THEME.key, mode.storageValue) }
    }

    suspend fun saveAccent(hex: String?) {
        gateway.mutate(notify = false) { it.setSetting(SettingKey.ACCENT.key, hex.orEmpty()) }
    }

    suspend fun saveCurrency(option: CurrencyOption) {
        gateway.mutate(notify = false) { it.setSetting(SettingKey.CURRENCY.key, option.storage) }
    }

    suspend fun saveHideBalance(hidden: Boolean) {
        gateway.mutate(notify = false) {
            it.setSetting(SettingKey.HIDE_BALANCE.key, if (hidden) FLAG_ON else FLAG_OFF)
        }
    }
}
