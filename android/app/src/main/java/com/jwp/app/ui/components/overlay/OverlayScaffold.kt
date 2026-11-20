package com.jwp.app.ui.components.overlay

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.ui.components.icon.JwpIcon
import com.jwp.app.ui.components.icon.JwpIconView
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.glass.aurora.Aurora
import com.jwp.app.ui.glass.button.GlassButton
import com.jwp.app.ui.glass.surface.glass
import com.jwp.app.ui.glass.surface.GlassHost
import com.jwp.app.ui.glass.surface.GlassStyles
import com.jwp.app.ui.theme.dimension.Dimens
import com.jwp.app.ui.theme.JwpTheme

/**
 * Khung cho màn hình phủ toàn màn: nền loang riêng, thanh tiêu đề kính có nút Back.
 * `content` được vẽ trong lớp nền của kính nên cuộn qua dưới thanh tiêu đề thì được làm mờ.
 * Chạm không xuyên xuống tab phía dưới; nút Back của hệ thống cũng đóng được.
 */
@Composable
fun OverlayScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    BackHandler(onBack = onBack)
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(initialOffsetX = { it / 3 }) + fadeIn(),
    ) {
        GlassHost(modifier.fillMaxSize()) { backdropModifier ->
            Box(
                Modifier
                    .fillMaxSize()
                    .background(JwpTheme.colors.background)
                    // Chặn chạm xuyên xuống lớp dưới
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Box(backdropModifier.fillMaxSize()) {
                    Aurora()
                    content()
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = Dimens.TopBarMargin, start = Dimens.TopBarMargin, end = Dimens.TopBarMargin)
                        .fillMaxWidth()
                        .height(Dimens.TopBarHeight)
                        .glass(RoundedCornerShape(Dimens.TopBarHeight / 2), GlassStyles.Bar)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GlassButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                        JwpIconView(
                            icon = JwpIcon.BACK,
                            tint = JwpTheme.colors.text,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                    JwpText(
                        text = title,
                        style = JwpTheme.type.heading,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    actions()
                }
            }
        }
    }
}
