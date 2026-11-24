package com.jwp.app.feature.today.nudge

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens

/** Lời nhắc bật tự sao lưu: dữ liệu chỉ nằm trên máy nên mất máy là mất hết. */
@Composable
fun BackupNudgeCard(onEnable: () -> Unit, onLater: () -> Unit) {
    val colors = JwpTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(Dimens.RadiusLarge))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        JwpText(text = stringResource(R.string.nudge_backup_title), style = JwpTheme.type.bodyStrong)
        JwpText(text = stringResource(R.string.nudge_backup_hint), style = JwpTheme.type.caption, color = colors.textMuted)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            JwpButton(text = stringResource(R.string.nudge_backup_enable), onClick = onEnable, kind = ButtonKind.TONAL)
            JwpButton(text = stringResource(R.string.nudge_backup_later), onClick = onLater, kind = ButtonKind.TONAL)
        }
    }
}
