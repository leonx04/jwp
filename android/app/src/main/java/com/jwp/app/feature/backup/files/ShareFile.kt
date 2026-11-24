package com.jwp.app.feature.backup.files

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SHARE_DIR = "share"

/**
 * Ghi `text` vào file tạm trong thư mục cache rồi mở bảng chia sẻ của hệ thống (Gmail, Drive, Zalo...).
 * File nằm trong `cache/share/` (xem `share_paths.xml`) nên không lộ phần còn lại của dữ liệu app.
 */
suspend fun Context.shareTextFile(fileName: String, mimeType: String, text: String, chooserTitle: String) {
    val file = withContext(Dispatchers.IO) {
        File(cacheDir, SHARE_DIR).apply { mkdirs() }.let { File(it, fileName) }.also { it.writeText(text) }
    }
    val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    startActivity(Intent.createChooser(send, chooserTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
