package com.jwp.app.feature.receipt.clipboard

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri

private const val IMAGE_MIME = "image/*"

/**
 * Lấy ảnh đang nằm trong bộ nhớ tạm (clipboard), ví dụ ảnh chụp màn hình vừa được bàn phím hoặc Gallery sao chép.
 * Trả về `null` nếu clipboard trống hoặc không phải ảnh. Hệ thống cấp quyền đọc tạm cho đường dẫn này nên có thể
 * đưa thẳng cho bộ nhận dạng chữ.
 */
fun readClipboardImage(context: Context): Uri? {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    if (!manager.hasPrimaryClip()) return null
    if (manager.primaryClipDescription?.hasMimeType(IMAGE_MIME) != true) return null
    val clip = manager.primaryClip ?: return null
    for (index in 0 until clip.itemCount) {
        clip.getItemAt(index).uri?.let { return it }
    }
    return null
}
