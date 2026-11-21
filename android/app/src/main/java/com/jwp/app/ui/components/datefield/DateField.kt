package com.jwp.app.ui.components.datefield

import android.app.DatePickerDialog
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
import com.jwp.app.core.time.parseIso
import com.jwp.app.core.time.toIso
import com.jwp.app.core.time.todayVn
import com.jwp.app.ui.components.formatters.LocalDateFormatter
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import java.time.LocalDate

/** Ô chọn một ngày (không có giờ). Giá trị là `YYYY-MM-DD`. */
@Composable
fun DateField(
    label: String,
    isoDate: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = JwpTheme.colors
    val formatter = LocalDateFormatter.current
    val current: LocalDate = parseIso(isoDate) ?: todayVn()

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        JwpText(text = label, style = JwpTheme.type.caption, color = colors.textMuted)
        Box(
            Modifier
                .fillMaxWidth()
                .background(colors.surfaceAlt, RoundedCornerShape(14.dp))
                .clickable(role = Role.Button) {
                    DatePickerDialog(
                        context,
                        { _, year, month, day -> onChange(LocalDate.of(year, month + 1, day).toIso()) },
                        current.year,
                        current.monthValue - 1,
                        current.dayOfMonth,
                    ).show()
                }
                .defaultMinSize(minHeight = Dimens.MinTouchTarget)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            JwpText(text = formatter.day(current))
        }
    }
}
