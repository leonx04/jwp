package com.jwp.app.ui.theme.accent

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.jwp.app.ui.theme.color.JwpColors

/** Màu chữ / biểu tượng trên nền màu chủ đạo: sáng quá thì dùng chữ tối, còn lại chữ trắng. */
private val DARK_CONTENT = Color(0xFF0B0D2A)
private val LIGHT_CONTENT = Color(0xFFFFFFFF)

/** Nền sáng hơn ngưỡng này thì chữ trên đó phải tối (độ chói tương đối 0–1). */
private const val LUMINANCE_THRESHOLD = 0.55f

/** Mức pha trắng khi dùng màu chủ đạo ở giao diện tối để đủ nổi trên nền tối. */
private const val DARK_MODE_LIGHTEN = 0.3f

/** Màu chữ đọc được trên nền `background`. */
fun contentColorOn(background: Color): Color =
    if (background.luminance() > LUMINANCE_THRESHOLD) DARK_CONTENT else LIGHT_CONTENT

/**
 * Áp màu chủ đạo người chọn lên bộ màu của chủ đề. `accent == null` là dùng màu mặc định của chủ đề.
 * Giao diện tối thì pha trắng một chút để màu không chìm.
 */
fun JwpColors.withAccent(accent: Color?): JwpColors {
    accent ?: return this
    val shown = if (isDark) lerp(accent, Color.White, DARK_MODE_LIGHTEN) else accent
    return copy(accent = shown, onAccent = contentColorOn(shown))
}
