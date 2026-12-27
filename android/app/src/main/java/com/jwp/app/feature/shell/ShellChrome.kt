package com.jwp.app.feature.shell

import android.app.Activity
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.jwp.app.R
import com.jwp.app.ui.components.icon.JwpIcon
import com.jwp.app.ui.components.icon.JwpIconView
import com.jwp.app.ui.glass.button.GlassButton
import com.jwp.app.ui.theme.JwpTheme

@Composable
internal fun AddButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    GlassButton(onClick = onClick, modifier = modifier.size(56.dp)) {
        JwpIconView(
            icon = JwpIcon.PLUS,
            tint = JwpTheme.colors.accent,
            size = 26.dp,
            contentDescription = stringResource(R.string.a11y_add_transaction),
        )
    }
}

/** Đổi màu biểu tượng thanh trạng thái/điều hướng theo chủ đề của app (không theo hệ thống). */
@Composable
internal fun SystemBarIcons(lightIcons: Boolean) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = lightIcons
                isAppearanceLightNavigationBars = lightIcons
            }
        }
    }
}
