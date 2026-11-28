package com.jwp.app.feature.receipt.clipboard

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri

private const val IMAGE_PREFIX = "image/"

/**
 * Lấy ảnh đang nằm trong bộ nhớ tạm (clipboard) của hệ thống, ví dụ ảnh vừa được "Sao chép" trong Thư viện hoặc
 * trình duyệt. Trả về `null` nếu clipboard trống hoặc không phải ảnh. Chỉ đọc được khi cửa sổ app đang được chọn.
 *
 * Ảnh chụp màn hình mà bàn phím gợi ý thường không nằm ở đây: dùng ô dán của bàn phím (`ImagePasteField`).
 */
fun readClipboardImage(context: Context): Uri? {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    val clip = manager.primaryClip ?: return null
    val declaredImage = clip.description.hasMimeType("$IMAGE_PREFIX*")
    for (index in 0 until clip.itemCount) {
        val uri = clip.getItemAt(index).uri ?: continue
        // Có app sao chép ảnh nhưng chỉ khai kiểu "danh sách đường dẫn": hỏi lại nguồn xem đó có phải ảnh không
        if (declaredImage || isImage(context, uri)) return uri
    }
    return null
}

private fun isImage(context: Context, uri: Uri): Boolean =
    runCatching { context.contentResolver.getType(uri)?.startsWith(IMAGE_PREFIX) == true }.getOrDefault(false)
