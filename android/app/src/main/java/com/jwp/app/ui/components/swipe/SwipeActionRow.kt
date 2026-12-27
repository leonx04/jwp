package com.jwp.app.ui.components.swipe

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Một nút lộ ra khi vuốt dòng: nhãn, màu nền và việc làm khi bấm. */
class SwipeAction(val label: String, val background: Color, val onClick: () -> Unit)

private val ACTION_WIDTH = 88.dp

/**
 * Dòng vuốt được: vuốt sang phải lộ [startAction], sang trái lộ [endAction]. Nút nằm yên đến khi người dùng
 * bấm nó (bước bấm thứ hai là xác nhận) hoặc vuốt ngược lại / bấm vào dòng để đóng.
 * Truyền `null` cho phía nào không cần.
 */
@Composable
fun SwipeActionRow(
    startAction: SwipeAction?,
    endAction: SwipeAction?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val width = with(density) { ACTION_WIDTH.toPx() }
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val minOffset = if (endAction != null) -width else 0f
    val maxOffset = if (startAction != null) width else 0f

    fun settle(target: Float) = scope.launch { offset.animateTo(target, spring(stiffness = 600f)) }

    // Đổi nội dung (danh sách làm mới) thì đóng lại, tránh nút còn mở trên dòng khác
    LaunchedEffect(startAction == null, endAction == null) { offset.snapTo(0f) }

    Box(modifier) {
        if (startAction != null) {
            ActionBox(startAction, Alignment.CenterStart) {
                settle(0f)
                startAction.onClick()
            }
        }
        if (endAction != null) {
            ActionBox(endAction, Alignment.CenterEnd) {
                settle(0f)
                endAction.onClick()
            }
        }
        Box(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .fillMaxWidth()
                .background(JwpTheme.colors.surface)
                .pointerInput(minOffset, maxOffset) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val value = offset.value
                            val target = when {
                                value > width / 2 -> maxOffset
                                value < -width / 2 -> minOffset
                                else -> 0f
                            }
                            if (target != 0f) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            settle(target)
                        },
                        onDragCancel = { settle(0f) },
                    ) { change, drag ->
                        change.consume()
                        scope.launch { offset.snapTo((offset.value + drag).coerceIn(minOffset, maxOffset)) }
                    }
                },
        ) {
            // Đang mở: chạm vào dòng chỉ để đóng, không mở form
            if (offset.value != 0f) {
                content()
                Box(
                    Modifier
                        .matchParentSize()
                        .clickable(indication = null, interactionSource = null, role = Role.Button) { settle(0f) },
                )
            } else {
                content()
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.ActionBox(
    action: SwipeAction,
    align: Alignment,
    onClick: () -> Unit,
) {
    // Hộp phủ kín dòng (matchParentSize) để nút luôn cao bằng dòng, kể cả trong LazyColumn
    Box(Modifier.matchParentSize()) {
        Box(
            Modifier
                .align(align)
                .fillMaxHeight()
                .width(ACTION_WIDTH)
                .background(action.background)
                .clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            JwpText(text = action.label, style = JwpTheme.type.label, color = Color.White)
        }
    }
}
