package com.jwp.app.feature.security.lock

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal

/**
 * Vân tay / khuôn mặt qua API sinh trắc học có sẵn của hệ thống (không cần thư viện ngoài).
 * Chỉ dùng loại mạnh (BIOMETRIC_STRONG); có PIN của app làm đường dự phòng.
 */
object BiometricAuth {
    private const val AUTHENTICATORS = BiometricManager.Authenticators.BIOMETRIC_STRONG

    /** Máy có sinh trắc học mạnh và đã đăng ký ít nhất một dấu vân tay / khuôn mặt. */
    fun isAvailable(context: Context): Boolean {
        val manager = context.getSystemService(BiometricManager::class.java) ?: return false
        return manager.canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS
    }

    /** Hiện hộp xác thực của hệ thống. `onSuccess` chạy khi xác thực đúng; huỷ / lỗi thì không gọi gì (dùng PIN). */
    fun prompt(context: Context, title: String, negativeText: String, onSuccess: () -> Unit) {
        val prompt = BiometricPrompt.Builder(context)
            .setTitle(title)
            .setNegativeButton(negativeText, context.mainExecutor) { _, _ -> }
            .setAllowedAuthenticators(AUTHENTICATORS)
            .build()
        prompt.authenticate(
            CancellationSignal(),
            context.mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
            },
        )
    }
}
