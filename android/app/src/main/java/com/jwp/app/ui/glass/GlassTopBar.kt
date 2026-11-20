package com.jwp.app.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.ui.components.JwpIcon
import com.jwp.app.ui.components.JwpIconView
import com.jwp.app.ui.components.JwpText
import com.jwp.app.ui.theme.Dimens
import com.jwp.app.ui.theme.JwpTheme

/** Thanh tiêu đề nổi bằng kính, kèm nút ẩn/hiện số dư. */
@Composable
fun GlassTopBar(
    title: String,
    hideBalance: Boolean,
    onToggleHideBalance: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = JwpTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(Dimens.TopBarHeight)
            .glass(RoundedCornerShape(Dimens.TopBarHeight / 2), GlassStyles.Bar)
            .padding(start = 20.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        JwpText(text = title, style = JwpTheme.type.heading, maxLines = 1)
        Box(
            Modifier
                .size(40.dp)
                .background(colors.glassLens, CircleShape)
                .clickable(role = Role.Button, onClick = onToggleHideBalance),
            contentAlignment = Alignment.Center,
        ) {
            JwpIconView(
                icon = if (hideBalance) JwpIcon.EYE_OFF else JwpIcon.EYE,
                tint = colors.text,
                contentDescription = stringResource(
                    if (hideBalance) R.string.a11y_show_balance else R.string.a11y_hide_balance,
                ),
            )
        }
    }
}
