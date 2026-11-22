package com.jwp.app.ui.components.textfield

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.input.VisualTransformation
import com.jwp.app.ui.components.formatters.LocalGroupingSeparator
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.dimension.Dimens
import com.jwp.app.ui.theme.JwpTheme

/** Ô nhập có nhãn phía trên và gợi ý khi trống. */
@Composable
fun JwpTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    /** Ô nhập số tiền: tự chèn dấu ngăn cách hàng nghìn khi gõ số thuần. */
    isAmount: Boolean = false,
    /** Cách hiển thị chữ (vd che mã PIN); bỏ qua khi `isAmount`. */
    visualTransformation: VisualTransformation = VisualTransformation.None,
    textStyle: TextStyle = JwpTheme.type.body,
    singleLine: Boolean = true,
    minHeight: androidx.compose.ui.unit.Dp = Dimens.MinTouchTarget,
) {
    val colors = JwpTheme.colors
    val separator = LocalGroupingSeparator.current
    val amountTransformation = remember(separator) { AmountVisualTransformation(separator) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        JwpText(text = label, style = JwpTheme.type.caption, color = colors.textMuted)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            visualTransformation = if (isAmount) amountTransformation else visualTransformation,
            textStyle = textStyle.copy(color = colors.text),
            cursorBrush = SolidColor(colors.accent),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.surfaceAlt, RoundedCornerShape(14.dp))
                        .defaultMinSize(minHeight = minHeight)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = androidx.compose.ui.Alignment.CenterStart,
                ) {
                    if (value.isEmpty() && placeholder != null) {
                        // Gợi ý luôn cỡ chữ thường, kể cả khi ô nhập dùng chữ số lớn
                        JwpText(text = placeholder, style = JwpTheme.type.body, color = colors.textMuted)
                    }
                    inner()
                }
            },
        )
    }
}
