package com.jwp.app.ui.components.iconpicker

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.core.images.bank.BankLogo
import com.jwp.app.core.images.bank.BankLogos
import com.jwp.app.ui.components.iconbadge.CustomIconImage
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme

private val LOGO_SIZE = 48.dp

/** Lưới logo ngân hàng và ví điện tử; `query` lọc theo tên hoặc mã. Chạm logo đang chọn để bỏ chọn. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BankLogoGrid(query: String, selected: String?, onSelect: (String?) -> Unit) {
    val colors = JwpTheme.colors
    val logos = remember(query) { BankLogos.all.filter { it.matches(query) } }
    if (logos.isEmpty()) return
    JwpText(text = stringResource(R.string.icon_bank_logos), style = JwpTheme.type.caption, color = colors.textMuted)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        logos.forEach { logo ->
            val isSelected = logo.key == selected
            CustomIconImage(
                bitmap = ImageBitmap.imageResource(logo.resId),
                size = LOGO_SIZE,
                contentDescription = logo.name,
                modifier = Modifier
                    .then(if (isSelected) Modifier.border(3.dp, colors.accent, CircleShape) else Modifier)
                    .clickable(role = Role.RadioButton) { onSelect(if (isSelected) null else logo.key) },
            )
        }
    }
}

private fun BankLogo.matches(query: String): Boolean {
    val q = query.trim().lowercase()
    return q.isEmpty() || name.lowercase().contains(q) || code.contains(q)
}
