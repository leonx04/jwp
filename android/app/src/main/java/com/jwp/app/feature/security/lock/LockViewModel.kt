package com.jwp.app.feature.security.lock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.feature.security.pin.PinHasher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Trạng thái khoá app. `loaded = false` là lúc đang đọc cấu hình: giao diện chưa nên hiện nội dung. */
data class LockUiState(
    val loaded: Boolean = false,
    val enabled: Boolean = false,
    val biometric: Boolean = false,
    val locked: Boolean = false,
    val failedAttempts: Int = 0,
    val lastFailureAt: Long = 0L,
    /** Đang kiểm tra PIN (băm chậm) nên bỏ qua thao tác nhập thêm. */
    val checking: Boolean = false,
)

/**
 * Giữ trạng thái khoá. Mở nguội: bật khoá thì khoá ngay. Rời app từ [LOCK_GRACE_MS] trở lên rồi quay về thì khoá lại.
 * Sai PIN [MAX_ATTEMPTS] lần liên tiếp thì tạm khoá ô nhập [LOCKOUT_MS].
 */
class LockViewModel(private val repository: LockRepository) : ViewModel() {

    private val _state = MutableStateFlow(LockUiState())
    val state: StateFlow<LockUiState> = _state.asStateFlow()

    private var pinHash: String? = null
    private var backgroundedAt: Long? = null

    init {
        viewModelScope.launch {
            val config = runCatching { repository.load() }.getOrDefault(LockConfig())
            pinHash = config.pinHash
            _state.value = LockUiState(
                loaded = true,
                enabled = config.enabled,
                biometric = config.biometric,
                locked = config.enabled,
            )
        }
    }

    /** App ra nền. */
    fun onBackground(now: Long = System.currentTimeMillis()) {
        backgroundedAt = now
    }

    /** App trở lại: khoá lại nếu đã rời đủ lâu. */
    fun onForeground(now: Long = System.currentTimeMillis()) {
        val current = _state.value
        if (LockPolicy.shouldRelock(current.enabled, backgroundedAt, now)) {
            _state.update { it.copy(locked = true) }
        }
        backgroundedAt = null
    }

    /** Còn phải chờ bao lâu trước khi nhập lại (mili-giây); 0 = được nhập. */
    fun lockoutRemaining(now: Long = System.currentTimeMillis()): Long {
        val s = _state.value
        return LockPolicy.lockoutRemaining(s.failedAttempts, s.lastFailureAt, now)
    }

    /** Thử mở khoá bằng PIN. Gọi khi người dùng đã nhập đủ chữ số. */
    fun unlock(pin: String, now: Long = System.currentTimeMillis()) {
        val stored = pinHash ?: return
        if (_state.value.checking || lockoutRemaining(now) > 0) return
        _state.update { it.copy(checking = true) }
        viewModelScope.launch {
            val ok = withContext(Dispatchers.Default) { PinHasher.verify(pin, stored) }
            _state.update {
                if (ok) {
                    it.copy(locked = false, failedAttempts = 0, checking = false)
                } else {
                    it.copy(failedAttempts = it.failedAttempts + 1, lastFailureAt = now, checking = false)
                }
            }
        }
    }

    /** Mở khoá bằng vân tay / khuôn mặt đã được hệ thống xác thực. */
    fun unlockWithBiometric() {
        _state.update { it.copy(locked = false, failedAttempts = 0) }
    }

    /** Bật khoá với PIN mới. Đang dùng app nên không khoá ngay. */
    fun enable(pin: String) {
        if (!PinHasher.isValid(pin)) return
        viewModelScope.launch {
            pinHash = repository.savePin(pin)
            _state.update { it.copy(enabled = true, locked = false, failedAttempts = 0) }
        }
    }

    /** Tắt khoá. Chỉ gọi được khi đã mở khoá (màn Cài đặt chỉ hiện sau khi mở khoá). */
    fun disable() {
        viewModelScope.launch {
            repository.clear()
            pinHash = null
            _state.update { it.copy(enabled = false, biometric = false, locked = false) }
        }
    }

    fun setBiometric(on: Boolean) {
        _state.update { it.copy(biometric = on) }
        viewModelScope.launch { runCatching { repository.saveBiometric(on) } }
    }
}
