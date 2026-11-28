package com.jwp.app.core.launch

/** Số ảnh tối đa quét trong một lần. */
const val MAX_BATCH_IMAGES = 10

private const val CONTENT_SCHEME = "content://"

/**
 * Lọc đường dẫn ảnh nhận từ app khác. Chỉ nhận `content://` (được hệ thống cấp quyền đọc tạm); loại `file://` và
 * mọi nguồn thuộc chính app này, để app lạ không thể nhờ app đọc file riêng của mình. Bỏ trùng, tối đa
 * [MAX_BATCH_IMAGES].
 */
fun usableImageUris(uris: List<String>, ownPackage: String): List<String> = uris
    .filter { uri ->
        if (!uri.startsWith(CONTENT_SCHEME)) return@filter false
        val authority = uri.removePrefix(CONTENT_SCHEME).substringBefore('/').substringAfter('@').lowercase()
        val own = ownPackage.lowercase()
        authority.isNotEmpty() && authority != own && !authority.startsWith("$own.")
    }
    .distinct()
    .take(MAX_BATCH_IMAGES)
