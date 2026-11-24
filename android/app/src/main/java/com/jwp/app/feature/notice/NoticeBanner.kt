package com.jwp.app.feature.notice

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.core.notice.Notice
import com.jwp.app.ui.components.money.moneyString
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import kotlinx.coroutines.delay
import uniffi.jwp_core.BudgetAlert
import uniffi.jwp_core.BudgetState

/** Thông báo tự tắt sau khoảng này (mili-giây). */
private const val AUTO_DISMISS_MS = 6_000L

/**
 * Dải thông báo ngắn ở đầu màn hình: tự tắt sau vài giây, chạm để tắt ngay. `notice == null` thì ẩn.
 */
@Composable
fun NoticeBanner(notice: Notice?, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(notice) {
        if (notice != null) {
            delay(AUTO_DISMISS_MS)
            onDismiss()
        }
    }
    AnimatedVisibility(
        visible = notice != null,
        enter = fadeIn() + slideInVertically { -it },
        exit = fadeOut() + slideOutVertically { -it },
        modifier = modifier,
    ) {
        // Giữ nội dung cuối khi đang chạy hiệu ứng ẩn đi
        val shown = notice ?: return@AnimatedVisibility
        val colors = JwpTheme.colors
        Column(
            Modifier
                .fillMaxWidth()
                .background(colors.surface, RoundedCornerShape(Dimens.RadiusLarge))
                .clickable(role = Role.Button, onClick = onDismiss)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            when (shown) {
                is Notice.BudgetAlerts -> shown.alerts.forEach { AlertLine(it) }
            }
        }
    }
}

@Composable
private fun AlertLine(alert: BudgetAlert) {
    val over = alert.state == BudgetState.OVER
    JwpText(
        text = stringResource(
            if (over) R.string.budget_alert_over else R.string.budget_alert_warning,
            alert.name,
            moneyString(kotlin.math.abs(alert.remaining)),
        ),
        style = JwpTheme.type.bodyMedium,
        color = if (over) JwpTheme.colors.expense else JwpTheme.colors.text,
    )
}
