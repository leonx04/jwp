package com.jwp.app.feature.security.pin

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Mã PIN gồm đúng bấy nhiêu chữ số. */
const val PIN_LENGTH = 6

private const val ALGORITHM = "PBKDF2WithHmacSHA256"
private const val ITERATIONS = 120_000
private const val SALT_BYTES = 16
private const val HASH_BITS = 256
private const val SEPARATOR = "$"
private const val FORMAT_TAG = "pbkdf2"

/**
 * Băm và kiểm tra mã PIN. Không bao giờ lưu PIN thật: chỉ lưu `pbkdf2$vòng$muối$băm` (base64),
 * mỗi lần băm dùng muối ngẫu nhiên riêng nên hai máy cùng PIN cho kết quả khác nhau.
 */
object PinHasher {
    private val random = SecureRandom()

    /** PIN hợp lệ: đúng [PIN_LENGTH] chữ số. */
    fun isValid(pin: String): Boolean = pin.length == PIN_LENGTH && pin.all { it in '0'..'9' }

    fun hash(pin: String, iterations: Int = ITERATIONS): String {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val encoder = Base64.getEncoder()
        return listOf(
            FORMAT_TAG,
            iterations.toString(),
            encoder.encodeToString(salt),
            encoder.encodeToString(derive(pin, salt, iterations)),
        ).joinToString(SEPARATOR)
    }

    /** `stored` sai định dạng thì luôn `false` (coi như không khớp, không ném lỗi). */
    fun verify(pin: String, stored: String): Boolean {
        val parts = stored.split(SEPARATOR)
        if (parts.size != 4 || parts[0] != FORMAT_TAG) return false
        val iterations = parts[1].toIntOrNull()?.takeIf { it > 0 } ?: return false
        val decoder = Base64.getDecoder()
        return runCatching {
            val salt = decoder.decode(parts[2])
            val expected = decoder.decode(parts[3])
            // So sánh thời gian cố định để không lộ PIN qua độ trễ
            MessageDigest.isEqual(derive(pin, salt, iterations), expected)
        }.getOrDefault(false)
    }

    private fun derive(pin: String, salt: ByteArray, iterations: Int): ByteArray =
        SecretKeyFactory.getInstance(ALGORITHM)
            .generateSecret(PBEKeySpec(pin.toCharArray(), salt, iterations, HASH_BITS))
            .encoded
}
