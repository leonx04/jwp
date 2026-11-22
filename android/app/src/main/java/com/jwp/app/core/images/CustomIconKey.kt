package com.jwp.app.core.images

import kotlin.random.Random

/**
 * Khoá biểu tượng ví do người dùng nhập ảnh: `img:<mã>`. Mã chỉ gồm chữ thường và số để qua được
 * kiểm tra khoá biểu tượng ở lõi Rust (chữ thường, số, `-`, `_`, `:`; tối đa 40 ký tự).
 */
object CustomIconKey {
    const val PREFIX = "img:"
    private const val ID_RADIX = 36
    private const val RANDOM_PART = 100_000

    private val ID_PATTERN = Regex("^[a-z0-9]{4,32}$")

    /** Khoá là ảnh tự nhập (không kiểm tra file còn tồn tại). */
    fun isCustom(icon: String?): Boolean = idOf(icon) != null

    /** Mã ảnh nếu khoá đúng dạng `img:<mã>`; ngược lại `null`. */
    fun idOf(icon: String?): String? =
        icon?.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX)?.takeIf { ID_PATTERN.matches(it) }

    /** Khoá mới, duy nhất theo thời gian cộng số ngẫu nhiên. */
    fun create(nowMs: Long = System.currentTimeMillis(), random: Random = Random.Default): String =
        PREFIX + nowMs.toString(ID_RADIX) + random.nextInt(RANDOM_PART).toString(ID_RADIX)
}
