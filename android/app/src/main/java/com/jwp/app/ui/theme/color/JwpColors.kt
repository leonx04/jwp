package com.jwp.app.ui.theme.color

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.jwp.app.ui.theme.mode.ThemeMode

/** Toàn bộ màu của app. Component chỉ lấy màu từ đây, không dùng màu cứng. */
@Immutable
data class JwpColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    /** Nền lõm: ô nhập, chip, rãnh nút chọn. */
    val surfaceAlt: Color,
    val text: Color,
    val textMuted: Color,
    val border: Color,
    val income: Color,
    val expense: Color,
    val accent: Color,
    val accentSecondary: Color,
    val onAccent: Color,
    /** Độ đậm của hai quầng màu loang ở nền (0–1). */
    val glow: Float,
    /** Màu phủ lên kính. */
    val glassTint: Color,
    /** Màu của viên chọn (thấu kính) trong thanh tab. */
    val glassLens: Color,
    /** Màn phủ mờ phía sau bảng trượt. */
    val scrim: Color,
)

val LightColors = JwpColors(
    isDark = false,
    background = Color(0xFFF4F6FA),
    surface = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFEDF0F6),
    text = Color(0xFF0E1320),
    textMuted = Color(0xFF5F687C),
    border = Color(0xFFE3E7EF),
    income = Color(0xFF13803F),
    expense = Color(0xFFC9372C),
    accent = Color(0xFF4F46E5),
    accentSecondary = Color(0xFF0EA5E9),
    onAccent = Color(0xFFFFFFFF),
    glow = 0.16f,
    glassTint = Color(0x85FFFFFF),
    glassLens = Color(0xC7FFFFFF),
    scrim = Color(0x610E1320),
)

val DarkColors = JwpColors(
    isDark = true,
    background = Color(0xFF060A12),
    surface = Color(0xFF0E1522),
    surfaceAlt = Color(0xFF151E30),
    text = Color(0xFFE9EDF5),
    textMuted = Color(0xFF8C97AD),
    border = Color(0xFF1C2639),
    income = Color(0xFF2FD27A),
    expense = Color(0xFFFF6B57),
    accent = Color(0xFF8B93FF),
    accentSecondary = Color(0xFF38BDF8),
    onAccent = Color(0xFF0B0D2A),
    glow = 0.26f,
    glassTint = Color(0x75162034),
    glassLens = Color(0x477890C8),
    scrim = Color(0x8C000000),
)

/** Đen tuyền: điểm ảnh OLED tắt hẳn nên tiết kiệm pin. */
val AmoledColors = DarkColors.copy(
    background = Color(0xFF000000),
    surface = Color(0xFF0B0F17),
    surfaceAlt = Color(0xFF131926),
    border = Color(0xFF1A2130),
    glow = 0.18f,
    glassTint = Color(0x800A0E18),
    scrim = Color(0xB3000000),
)

fun colorsFor(mode: ThemeMode, systemDark: Boolean): JwpColors = when (mode) {
    ThemeMode.LIGHT -> LightColors
    ThemeMode.DARK -> DarkColors
    ThemeMode.AMOLED -> AmoledColors
    ThemeMode.SYSTEM -> if (systemDark) DarkColors else LightColors
}
