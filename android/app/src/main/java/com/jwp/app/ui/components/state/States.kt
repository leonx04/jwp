package com.jwp.app.ui.components.state

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.dimension.Dimens
import com.jwp.app.ui.theme.JwpTheme

@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        JwpText(
            text = stringResource(R.string.state_loading),
            color = JwpTheme.colors.textMuted,
        )
    }
}

@Composable
fun ErrorState(@StringRes messageRes: Int, onRetry: (() -> Unit)?, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        JwpText(
            text = stringResource(messageRes),
            color = JwpTheme.colors.expense,
            textAlign = TextAlign.Center,
        )
        if (onRetry != null) {
            JwpButton(
                text = stringResource(R.string.action_retry),
                onClick = onRetry,
                kind = ButtonKind.TONAL,
            )
        }
    }
}

/** Màn trống có tiêu đề, gợi ý và (tuỳ chọn) một nút hành động. */
@Composable
fun EmptyState(
    title: String,
    modifier: Modifier = Modifier,
    hint: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(JwpTheme.colors.surface, RoundedCornerShape(Dimens.RadiusLarge))
            .padding(horizontal = 20.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        JwpText(text = title, style = JwpTheme.type.heading, textAlign = TextAlign.Center)
        if (hint != null) {
            JwpText(
                text = hint,
                color = JwpTheme.colors.textMuted,
                textAlign = TextAlign.Center,
            )
        }
        action?.invoke()
    }
}
