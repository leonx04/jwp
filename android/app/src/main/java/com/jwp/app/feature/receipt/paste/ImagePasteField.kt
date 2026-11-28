package com.jwp.app.feature.receipt.paste

import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.content.MediaType
import androidx.compose.foundation.content.ReceiveContentListener
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.content.hasMediaType
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme

private val FIELD_HEIGHT = 72.dp

/**
 * Ô nhận ảnh dán từ bàn phím. Bàn phím (vd Gboard) giữ ảnh chụp màn hình trong bộ nhớ riêng, **không** đưa vào
 * clipboard của hệ thống, và chỉ chèn được ảnh vào một ô nhập báo là nhận ảnh. Ô này nhận cả ảnh chèn từ gợi ý /
 * bảng nhớ tạm của bàn phím lẫn lệnh "Dán" khi chạm giữ. Chữ gõ vào bị bỏ qua.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ImagePasteField(focusRequester: FocusRequester, onImage: (Uri) -> Unit, modifier: Modifier = Modifier) {
    val colors = JwpTheme.colors
    val currentOnImage by rememberUpdatedState(onImage)
    val state = rememberTextFieldState()
    val listener = remember {
        ReceiveContentListener { content ->
            if (!content.hasMediaType(MediaType.Image)) {
                content
            } else {
                // Chỉ lấy ảnh đầu tiên; phần không phải ảnh (nếu có) trả lại cho ô nhập
                var taken = false
                content.consume { item ->
                    val uri = item.uri
                    if (uri != null && !taken) {
                        taken = true
                        currentOnImage(uri)
                        true
                    } else {
                        false
                    }
                }
            }
        }
    }
    val hint = stringResource(R.string.receipt_keyboard_paste_hint)
    val shape = RoundedCornerShape(16.dp)
    BasicTextField(
        state = state,
        inputTransformation = InputTransformation { revertAllChanges() },
        // Ô chỉ nhận ảnh nên ẩn con trỏ, tránh đè lên chữ hướng dẫn
        cursorBrush = SolidColor(Color.Transparent),
        modifier = modifier
            .fillMaxWidth()
            .contentReceiver(listener)
            .focusRequester(focusRequester)
            .semantics { contentDescription = hint },
        decorator = { inner ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceAlt, shape)
                    .border(1.dp, colors.accent.copy(alpha = 0.5f), shape)
                    .defaultMinSize(minHeight = FIELD_HEIGHT)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                JwpText(text = hint, style = JwpTheme.type.caption, color = colors.textMuted)
                inner()
            }
        },
    )
}
