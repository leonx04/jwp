package com.jwp.app.ui.components.sheet

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.ui.components.icon.JwpIcon
import com.jwp.app.ui.components.icon.JwpIconView
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.glass.surface.glass
import com.jwp.app.ui.glass.surface.GlassStyles
import com.jwp.app.ui.theme.JwpTheme

/** Độ đục của nền bảng trượt (0 = trong suốt, 1 = đặc). */
private const val SHEET_TINT_ALPHA = 0.96f

/**
 * Bảng trượt từ dưới lên, nền kính. Vẽ ngay trong cây giao diện (không mở cửa sổ riêng)
 * nên lấy được ảnh nền phía sau để làm mờ. Nút Back và chạm ra ngoài đều đóng được.
 */
@Composable
fun JwpSheet(
    title: String,
    onClose: () -> Unit,
    /** Thanh hành động dính đáy (nút Lưu...), luôn thấy dù nội dung cuộn dài. */
    bottomBar: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    BackHandler(onBack = onClose)

    val colors = JwpTheme.colors
    val shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)

    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(colors.scrim)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClose,
                    ),
            )
        }
        AnimatedVisibility(
            visible = visible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(spring(dampingRatio = 0.8f, stiffness = 400f)) { it },
            exit = slideOutVertically { it },
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 640.dp)
                    // Chặn chạm xuyên xuống lớp phủ (không đóng khi chạm vào bảng)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    // Đục hơn kính thường: nội dung form phải đọc rõ, không để thứ phía sau lộ ra
                    .glass(shape, GlassStyles.Sheet, tint = colors.surface.copy(alpha = SHEET_TINT_ALPHA))
                    .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 10.dp)
                        .size(width = 40.dp, height = 5.dp)
                        .background(colors.textMuted.copy(alpha = 0.45f), CircleShape),
                )
                Row(
                    Modifier.fillMaxWidth().padding(start = 22.dp, end = 12.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    JwpText(text = title, style = JwpTheme.type.heading)
                    Box(
                        Modifier
                            .size(40.dp)
                            .background(colors.glassLens, CircleShape)
                            .clickable(role = Role.Button, onClick = onClose),
                        contentAlignment = Alignment.Center,
                    ) {
                        JwpIconView(
                            icon = JwpIcon.CLOSE,
                            tint = colors.text,
                            contentDescription = stringResource(R.string.action_close),
                        )
                    }
                }
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    content()
                }
                bottomBar?.let {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) { it() }
                }
            }
        }
    }
}
