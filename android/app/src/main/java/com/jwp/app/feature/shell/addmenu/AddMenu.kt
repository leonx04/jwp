package com.jwp.app.feature.shell.addmenu

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.ui.components.money.moneyString
import uniffi.jwp_core.FrequentEntry
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme

/** Số khoản hay dùng hiện trong menu. */
private const val MENU_FREQUENT = 3

/**
 * Menu hai lựa chọn mở ra từ nút "+": dán ảnh biên lai từ bộ nhớ tạm (đọc ngay, khỏi chọn lại ảnh) hoặc thêm
 * giao dịch bình thường. Chạm ra ngoài để đóng.
 */
@Composable
fun AddMenu(
    onPasteReceipt: () -> Unit,
    onAddManually: () -> Unit,
    onDismiss: () -> Unit,
    frequent: List<FrequentEntry> = emptyList(),
    onFrequent: (FrequentEntry) -> Unit = {},
) {
    Box(
        Modifier
            .fillMaxSize()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 22.dp, bottom = 166.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Khoản hay dùng: mở form điền sẵn để soát rồi lưu (ghi một chạm nằm ở thẻ "Ghi nhanh")
            frequent.take(MENU_FREQUENT).forEach { entry ->
                MenuItem(text = entry.title + " · " + moneyString(entry.amount), onClick = { onFrequent(entry) })
            }
            MenuItem(text = stringResource(R.string.add_menu_paste_receipt), onClick = onPasteReceipt)
            MenuItem(text = stringResource(R.string.add_menu_manual), onClick = onAddManually)
        }
    }
}

@Composable
private fun MenuItem(text: String, onClick: () -> Unit) {
    // Nền đặc (không dùng kính trong suốt) để chữ không lẫn với nội dung phía sau
    val shape = RoundedCornerShape(22.dp)
    JwpText(
        text = text,
        style = JwpTheme.type.body,
        color = JwpTheme.colors.text,
        modifier = Modifier
            .shadow(8.dp, shape)
            .background(JwpTheme.colors.surface, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
    )
}
