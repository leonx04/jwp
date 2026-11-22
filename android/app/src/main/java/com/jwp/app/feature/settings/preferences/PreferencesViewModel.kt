package com.jwp.app.feature.settings.preferences

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.feature.settings.currency.CurrencyOption
import com.jwp.app.feature.settings.notifications.NotificationPrefs
import com.jwp.app.ui.theme.mode.ThemeMode
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Giữ tuỳ chọn giao diện. Đổi giá trị là có hiệu lực ngay (cập nhật state trước),
 * việc ghi DB chạy nền sau đó nên bấm liên tục vẫn mượt.
 */
class PreferencesViewModel(private val repository: PreferencesRepository) : ViewModel() {

    private val _state = MutableStateFlow(Preferences())
    val state: StateFlow<Preferences> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            runCatching { repository.load() }
                .onSuccess { loaded -> _state.value = loaded }
                .onFailure { _state.update { it.copy(loaded = true) } } // dùng mặc định, không chặn app
        }
    }

    /** Đọc lại từ DB (sau khi nhập hồ sơ cài đặt). */
    fun reload() {
        viewModelScope.launch { runCatching { repository.load() }.onSuccess { loaded -> _state.value = loaded } }
    }

    fun setTheme(mode: ThemeMode) {
        _state.update { it.copy(theme = mode) }
        viewModelScope.launch { runCatching { repository.saveTheme(mode) } }
    }

    fun setAccent(hex: String?) {
        _state.update { it.copy(accent = hex) }
        viewModelScope.launch { runCatching { repository.saveAccent(hex) } }
    }

    fun setNotifications(prefs: NotificationPrefs) {
        _state.update { it.copy(notifications = prefs) }
        viewModelScope.launch { runCatching { repository.saveNotifications(prefs) } }
    }

    fun setCurrency(option: CurrencyOption) {
        _state.update { it.copy(currency = option) }
        viewModelScope.launch { runCatching { repository.saveCurrency(option) } }
    }

    fun setHideBalance(hidden: Boolean) {
        _state.update { it.copy(hideBalance = hidden) }
        viewModelScope.launch { runCatching { repository.saveHideBalance(hidden) } }
    }
}
