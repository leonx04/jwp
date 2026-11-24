package com.jwp.app.ui.components.timefield

import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Dạng `HH:MM` lưu trong cài đặt. */
private val STORAGE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** Đọc `HH:MM`; sai định dạng thì `null`. */
fun parseTimeOrNull(text: String?): LocalTime? = runCatching { LocalTime.parse(text, STORAGE_FORMAT) }.getOrNull()

fun LocalTime.toStorage(): String = format(STORAGE_FORMAT)

/** Ô chọn giờ trong ngày. Chạm vào thì mở hộp chọn giờ 24 giờ của hệ thống; giá trị dạng `HH:MM`. */
@Composable
fun TimeField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val colors = JwpTheme.colors
    val current = parseTimeOrNull(value) ?: LocalTime.of(0, 0)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        JwpText(text = label, style = JwpTheme.type.caption, color = colors.textMuted)
        Box(
            Modifier
                .fillMaxWidth()
                .background(colors.surfaceAlt, RoundedCornerShape(14.dp))
                .clickable(role = Role.Button) {
                    TimePickerDialog(
                        context,
                        { _, hour, minute -> onChange(LocalTime.of(hour, minute).toStorage()) },
                        current.hour,
                        current.minute,
                        true,
                    ).show()
                }
                .defaultMinSize(minHeight = Dimens.MinTouchTarget)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            JwpText(text = current.toStorage(), style = JwpTheme.type.body)
        }
    }
}
