package com.jwp.app.ui.glass.surface

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp

/** Thông số độ mờ và khúc xạ của một lớp kính. */
@Immutable
data class GlassStyle(
    val blur: Dp,
    /** Độ dày vùng khúc xạ ở mép kính. */
    val lensHeight: Dp,
    /** Độ bẻ cong ở mép kính. */
    val lensAmount: Dp,
)

object GlassStyles {
    /** Thanh tab và nút tròn nổi. */
    val Floating = GlassStyle(blur = 8.dp, lensHeight = 24.dp, lensAmount = 24.dp)

    /** Thanh tiêu đề: mờ nhiều hơn, khúc xạ nhẹ để không làm méo chữ cuộn phía sau. */
    val Bar = GlassStyle(blur = 14.dp, lensHeight = 12.dp, lensAmount = 12.dp)

    /** Bảng trượt: lớn nên mờ mạnh, gần như không khúc xạ. */
    val Sheet = GlassStyle(blur = 20.dp, lensHeight = 8.dp, lensAmount = 8.dp)
}
