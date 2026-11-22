package com.jwp.app.ui.components.monthswitcher

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.jwp.app.R
import com.jwp.app.ui.components.icon.JwpIcon
import com.jwp.app.ui.components.icon.JwpIconView
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens

/**
 * Thanh chọn tháng: mũi tên lùi, tên tháng ở giữa, mũi tên tiến (ẩn khi đã ở tháng mới nhất).
 * `onLabelClick` (nếu có) cho phép chạm vào tên tháng, vd để chuyển sang "tất cả thời gian".
 */
@Composable
fun MonthSwitcher(
    label: String,
    canGoNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    onLabelClick: (() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        ArrowButton(JwpIcon.BACK, R.string.stats_prev_month, onPrevious)
        val labelModifier = if (onLabelClick != null) {
            Modifier.clickable(role = Role.Button, onClick = onLabelClick)
        } else {
            Modifier
        }
        JwpText(text = label, style = JwpTheme.type.heading, modifier = labelModifier)
        Box(Modifier.size(Dimens.MinTouchTarget)) {
            if (canGoNext) ArrowButton(JwpIcon.CHEVRON_RIGHT, R.string.stats_next_month, onNext)
        }
    }
}

@Composable
private fun ArrowButton(icon: JwpIcon, descriptionRes: Int, onClick: () -> Unit) {
    Box(
        Modifier
            .size(Dimens.MinTouchTarget)
            .background(JwpTheme.colors.surface, CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        JwpIconView(icon = icon, tint = JwpTheme.colors.text, contentDescription = stringResource(descriptionRes))
    }
}
