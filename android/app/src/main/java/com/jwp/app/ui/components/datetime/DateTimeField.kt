package com.jwp.app.ui.components.datetime

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jwp.app.ui.components.formatters.LocalDateFormatter
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.dimension.Dimens
import com.jwp.app.ui.theme.JwpTheme
import java.time.Instant
import java.time.ZonedDateTime
import java.time.ZoneId

/**
 * Ô chọn ngày và giờ. Chạm vào thì mở hộp chọn ngày của hệ thống, rồi hộp chọn giờ.
 * Giá trị là mili-giây UTC; hiển thị và chọn theo múi giờ của máy.
 */
@Composable
fun DateTimeField(
    label: String,
    valueMs: Long,
    onChange: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = JwpTheme.colors
    val formatter = LocalDateFormatter.current
    val zone = ZoneId.systemDefault()

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        JwpText(text = label, style = JwpTheme.type.caption, color = colors.textMuted)
        androidx.compose.foundation.layout.Box(
            Modifier
                .fillMaxWidth()
                .background(colors.surfaceAlt, RoundedCornerShape(14.dp))
                .clickable(role = Role.Button) {
                    val current = Instant.ofEpochMilli(valueMs).atZone(zone)
                    DatePickerDialog(
                        context,
                        { _, year, month, day ->
                            TimePickerDialog(
                                context,
                                { _, hour, minute ->
                                    val picked = ZonedDateTime.of(year, month + 1, day, hour, minute, 0, 0, zone)
                                    onChange(picked.toInstant().toEpochMilli())
                                },
                                current.hour,
                                current.minute,
                                true,
                            ).show()
                        },
                        current.year,
                        current.monthValue - 1,
                        current.dayOfMonth,
                    ).show()
                }
                .defaultMinSize(minHeight = Dimens.MinTouchTarget)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            JwpText(text = formatter.dateTime(valueMs))
        }
    }
}
