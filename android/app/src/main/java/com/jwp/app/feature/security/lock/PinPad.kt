package com.jwp.app.feature.security.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.feature.security.pin.PIN_LENGTH
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme

private val KEY_SIZE = 72.dp
private val DOT_SIZE = 14.dp
private const val BACKSPACE = "⌫"

/** Hàng chấm tròn hiện số chữ số đã nhập. */
@Composable
fun PinDots(filled: Int, error: Boolean, modifier: Modifier = Modifier) {
    val colors = JwpTheme.colors
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(PIN_LENGTH) { index ->
            val color = when {
                error -> colors.expense
                index < filled -> colors.accent
                else -> colors.surfaceAlt
            }
            Box(Modifier.size(DOT_SIZE).background(color, CircleShape))
        }
    }
}

/**
 * Bàn phím số 3×4. Ô trái dưới là nút phụ (`extra`, vd vân tay); trống thì chừa chỗ để các số không bị lệch.
 */
@Composable
fun PinPad(
    enabled: Boolean,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    modifier: Modifier = Modifier,
    extra: (@Composable () -> Unit)? = null,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        listOf("123", "456", "789").forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                row.forEach { digit -> Key(digit.toString(), enabled) { onDigit(digit) } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Box(Modifier.size(KEY_SIZE), contentAlignment = Alignment.Center) { extra?.invoke() }
            Key("0", enabled) { onDigit('0') }
            Key(BACKSPACE, enabled, description = stringResource(R.string.lock_backspace), onClick = onBackspace)
        }
    }
}

@Composable
private fun Key(label: String, enabled: Boolean, description: String? = null, onClick: () -> Unit) {
    val colors = JwpTheme.colors
    Box(
        Modifier
            .size(KEY_SIZE)
            .background(colors.surfaceAlt, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { if (description != null) contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        JwpText(text = label, style = JwpTheme.type.title, color = if (enabled) colors.text else colors.textMuted)
    }
}
