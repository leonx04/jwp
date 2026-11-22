package com.jwp.app.feature.security.lock

import com.jwp.app.core.data.CoreGateway
import com.jwp.app.feature.security.pin.PinHasher
import com.jwp.app.feature.settings.preferences.FLAG_OFF
import com.jwp.app.feature.settings.preferences.FLAG_ON
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Khoá lưu trong `app_settings`. Cố ý KHÔNG nằm trong danh sách hồ sơ cài đặt nên không bao giờ bị xuất ra file. */
private const val KEY_PIN = "app_lock_pin"
private const val KEY_BIOMETRIC = "app_lock_biometric"

/** Cấu hình khoá app đã lưu. */
data class LockConfig(val pinHash: String? = null, val biometric: Boolean = false) {
    val enabled: Boolean get() = pinHash != null
}

class LockRepository(private val gateway: CoreGateway) {

    suspend fun load(): LockConfig = gateway.query { core ->
        LockConfig(
            pinHash = core.getSetting(KEY_PIN)?.takeIf { it.isNotEmpty() },
            biometric = core.getSetting(KEY_BIOMETRIC) == FLAG_ON,
        )
    }

    /** Băm PIN (chậm có chủ đích) ở luồng nền rồi lưu. Trả về chuỗi băm đã lưu. */
    suspend fun savePin(pin: String): String {
        val hash = withContext(Dispatchers.Default) { PinHasher.hash(pin) }
        gateway.mutate(notify = false) { it.setSetting(KEY_PIN, hash) }
        return hash
    }

    /** Tắt khoá: xoá PIN và tuỳ chọn sinh trắc học. */
    suspend fun clear() {
        gateway.mutate(notify = false) {
            it.setSetting(KEY_PIN, "")
            it.setSetting(KEY_BIOMETRIC, FLAG_OFF)
        }
    }

    suspend fun saveBiometric(on: Boolean) {
        gateway.mutate(notify = false) { it.setSetting(KEY_BIOMETRIC, if (on) FLAG_ON else FLAG_OFF) }
    }
}
