package com.jwp.app.feature.receipt.recent.logic

import com.jwp.app.feature.receipt.recent.model.ScreenshotCandidate

/** Chỉ gợi ý ảnh chụp trong khoảng này: quá cũ thì nhiều khả năng không phải biên lai đang muốn nhập. */
const val SUGGESTION_WINDOW_MS = 10 * 60_000L

/** Đồng hồ ghi file có thể lệch vài giây so với đồng hồ đọc. */
private const val CLOCK_SKEW_MS = 60_000L

private val SCREENSHOT_MARKERS = listOf("screenshot", "screen_shot", "anh chup man hinh", "ảnh chụp màn hình")

/** Là ảnh chụp màn hình (xét tên file và thư mục, các hãng đặt khác nhau). */
fun ScreenshotCandidate.isScreenshot(): Boolean {
    val haystack = "$folder/$name".lowercase()
    return SCREENSHOT_MARKERS.any(haystack::contains)
}

/**
 * Ảnh chụp màn hình đáng gợi ý nhất: mới nhất, còn trong [SUGGESTION_WINDOW_MS], chưa dùng / bỏ qua
 * (`handledId` và mọi ảnh cũ hơn nó), và không phải ảnh chụp chính app này (`ownPackage`: một số máy ghi tên gói
 * vào tên file, dấu chấm đổi thành gạch dưới).
 */
fun pickSuggestion(
    candidates: List<ScreenshotCandidate>,
    nowMs: Long,
    handledId: Long,
    ownPackage: String,
): ScreenshotCandidate? {
    val ownMarker = ownPackage.replace('.', '_').lowercase() + "_"
    val newest = candidates
        .filter { it.isScreenshot() }
        .filter { nowMs - it.addedAtMs <= SUGGESTION_WINDOW_MS && it.addedAtMs - nowMs <= CLOCK_SKEW_MS }
        .filterNot { it.name.lowercase().contains(ownMarker) }
        .maxWithOrNull(compareBy<ScreenshotCandidate>({ it.addedAtMs }, { it.id }))
    // Mã ảnh tăng dần: đã xử lý ảnh này thì không lùi về gợi ý ảnh cũ hơn
    return newest?.takeIf { it.id > handledId }
}
