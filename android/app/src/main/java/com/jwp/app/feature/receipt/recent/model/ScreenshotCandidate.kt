package com.jwp.app.feature.receipt.recent.model

/** Một ảnh trong thư viện máy, đủ thông tin để quyết định có gợi ý quét hay không. */
data class ScreenshotCandidate(
    /** Mã ảnh trong thư viện (MediaStore). */
    val id: Long,
    val name: String,
    /** Thư mục tương đối, ví dụ `Pictures/Screenshots/`. */
    val folder: String,
    /** Lúc ảnh được thêm vào máy, UTC ms. */
    val addedAtMs: Long,
)
