package com.jwp.app.ui.components.layout

import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import com.jwp.app.ui.theme.dimension.Dimens

/** Chừa đáy ngắn hơn cho màn phủ toàn màn (không có thanh tab nổi ở dưới). */
val OVERLAY_BOTTOM_INSET: Dp = 24.dp

/**
 * Khoảng đệm cho vùng cuộn: chừa chỗ cho thanh trạng thái, thanh tiêu đề kính ở trên
 * và thanh tab kính ở dưới, để nội dung cuộn được tới sát mà không bị che mất.
 * `bottomInset` mặc định chừa chỗ cho thanh tab; màn phủ toàn màn truyền [OVERLAY_BOTTOM_INSET].
 */
@Composable
fun rememberContentPadding(bottomInset: Dp = Dimens.ContentBottomInset): PaddingValues {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return PaddingValues(
        start = Dimens.ScreenPadding,
        end = Dimens.ScreenPadding,
        top = top + Dimens.ContentTopInset,
        bottom = bottom + bottomInset,
    )
}
