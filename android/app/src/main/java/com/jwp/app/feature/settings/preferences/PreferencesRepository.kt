package com.jwp.app.feature.settings.preferences

import com.jwp.app.core.data.CoreGateway
import com.jwp.app.feature.settings.currency.CurrencyOption
import com.jwp.app.feature.settings.notifications.NotificationPrefs
import com.jwp.app.feature.settings.notifications.readNotificationPrefs
import com.jwp.app.ui.theme.mode.ThemeMode

/** Đọc/ghi tuỳ chọn giao diện trong DB. Ghi cài đặt không làm các màn hình số liệu tải lại. */
class PreferencesRepository(private val gateway: CoreGateway) {

    suspend fun load(): Preferences = gateway.query { core ->
        Preferences(
            theme = ThemeMode.fromStorage(core.getSetting(SettingKey.THEME.key)),
            hideBalance = core.getSetting(SettingKey.HIDE_BALANCE.key) == FLAG_ON,
            currency = CurrencyOption.fromStorage(core.getSetting(SettingKey.CURRENCY.key)),
            accent = core.getSetting(SettingKey.ACCENT.key)?.takeIf { it.isNotEmpty() },
            notifications = readNotificationPrefs(core),
            loaded = true,
        )
    }

    suspend fun saveTheme(mode: ThemeMode) {
        gateway.mutate(notify = false) { it.setSetting(SettingKey.THEME.key, mode.storageValue) }
    }

    suspend fun saveAccent(hex: String?) {
        gateway.mutate(notify = false) { it.setSetting(SettingKey.ACCENT.key, hex.orEmpty()) }
    }

    suspend fun saveNotifications(prefs: NotificationPrefs) {
        gateway.mutate(notify = false) {
            it.setSetting(SettingKey.NOTIFY_ENABLED.key, NotificationPrefs.store(prefs.enabled))
            it.setSetting(SettingKey.NOTIFY_PAYMENTS.key, NotificationPrefs.store(prefs.payments))
            it.setSetting(SettingKey.NOTIFY_INCOME.key, NotificationPrefs.store(prefs.income))
            it.setSetting(SettingKey.NOTIFY_OVERDUE.key, NotificationPrefs.store(prefs.overdue))
            it.setSetting(SettingKey.NOTIFY_MORNING.key, NotificationPrefs.store(prefs.morning))
            it.setSetting(SettingKey.NOTIFY_MORNING_TIME.key, prefs.morningTime)
            it.setSetting(SettingKey.NOTIFY_QUIET.key, NotificationPrefs.store(prefs.quiet))
            it.setSetting(SettingKey.NOTIFY_QUIET_START.key, prefs.quietStart)
            it.setSetting(SettingKey.NOTIFY_QUIET_END.key, prefs.quietEnd)
            it.setSetting(SettingKey.NOTIFY_RECONCILE.key, NotificationPrefs.store(prefs.reconcile))
        }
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
