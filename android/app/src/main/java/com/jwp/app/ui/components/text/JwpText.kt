package com.jwp.app.ui.components.text

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import com.jwp.app.ui.theme.JwpTheme

/** Chữ theo chủ đề: màu mặc định là màu chữ chính. */
@Composable
fun JwpText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = JwpTheme.type.body,
    color: Color = JwpTheme.colors.text,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(color = color, textAlign = textAlign ?: TextAlign.Unspecified),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}
