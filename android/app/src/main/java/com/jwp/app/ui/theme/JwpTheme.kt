package com.jwp.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.jwp.app.ui.theme.accent.withAccent
import com.jwp.app.ui.theme.color.colorsFor
import com.jwp.app.ui.theme.color.DarkColors
import com.jwp.app.ui.theme.color.JwpColors
import com.jwp.app.ui.theme.mode.ThemeMode
import com.jwp.app.ui.theme.typography.JwpTypography

private val LocalColors = staticCompositionLocalOf { DarkColors }
private val LocalTypography = staticCompositionLocalOf { JwpTypography() }

/** Truy cập chủ đề hiện tại: `JwpTheme.colors`, `JwpTheme.type`. */
object JwpTheme {
    val colors: JwpColors
        @Composable @ReadOnlyComposable get() = LocalColors.current

    val type: JwpTypography
        @Composable @ReadOnlyComposable get() = LocalTypography.current
}

@Composable
fun JwpTheme(mode: ThemeMode, accent: Color? = null, content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val colors = remember(mode, systemDark, accent) { colorsFor(mode, systemDark).withAccent(accent) }
    val typography = remember { JwpTypography() }
    CompositionLocalProvider(
        LocalColors provides colors,
        LocalTypography provides typography,
        content = content,
    )
}
