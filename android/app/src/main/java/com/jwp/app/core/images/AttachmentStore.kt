package com.jwp.app.core.images

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Cạnh dài nhất của ảnh đính kèm sau khi thu nhỏ (px): đủ đọc chữ trên hoá đơn mà không nặng máy. */
private const val MAX_SIDE_PX = 1600
private const val THUMB_SIDE_PX = 256
private const val JPEG_QUALITY = 85
private const val DIR = "attachments"

/** File mới hơn mức này chưa bị dọn, vì có thể vừa được sao chép mà dòng DB chưa kịp ghi. */
private const val SWEEP_GRACE_MS = 24L * 60 * 60 * 1000

/**
 * Nơi giữ ảnh đính kèm giao dịch trong thư mục riêng của app (không cần quyền bộ nhớ). Lõi chỉ lưu tên file;
 * ảnh được đọc đúng chiều (EXIF), thu nhỏ và ghi JPEG. Ảnh không nằm trong file sao lưu JSON.
 */
class AttachmentStore(private val context: Context) {
    private val dir get() = File(context.filesDir, DIR)

    fun file(name: String): File = File(dir, name)

    /** Sao chép ảnh người dùng chọn vào thư mục riêng; trả về tên file mới. Ném lỗi nếu không đọc được ảnh. */
    suspend fun import(uri: Uri): String = withContext(Dispatchers.IO) {
        val bitmap = decode(uri, MAX_SIDE_PX)
        val name = UUID.randomUUID().toString().replace("-", "") + ".jpg"
        dir.mkdirs()
        file(name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        name
    }

    suspend fun delete(name: String) {
        withContext(Dispatchers.IO) { file(name).delete() }
    }

    /** Xoá các file không còn được dòng nào dùng (giao dịch đã bị xoá), trừ file vừa tạo. */
    suspend fun sweep(keep: Set<String>) = withContext(Dispatchers.IO) {
        val limit = System.currentTimeMillis() - SWEEP_GRACE_MS
        dir.listFiles()?.filter { it.name !in keep && it.lastModified() < limit }?.forEach { it.delete() }
    }

    /** Địa chỉ để mở ảnh đã lưu bằng app xem ảnh của máy. */
    fun viewUri(name: String): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file(name))

    /** Ảnh nhỏ để hiện trong form: từ file đã lưu. */
    suspend fun thumbnail(name: String): ImageBitmap? = thumbnailOf(Uri.fromFile(file(name)))

    /** Ảnh nhỏ của ảnh vừa chọn (chưa lưu). */
    suspend fun thumbnail(uri: Uri): ImageBitmap? = thumbnailOf(uri)

    private suspend fun thumbnailOf(uri: Uri): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching { decode(uri, THUMB_SIDE_PX).asImageBitmap() }.getOrNull()
    }

    private fun decode(uri: Uri, maxSide: Int): Bitmap {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val longest = max(info.size.width, info.size.height)
            if (longest > maxSide) {
                val scale = maxSide.toFloat() / longest
                decoder.setTargetSize(
                    max(1, (info.size.width * scale).toInt()),
                    max(1, (info.size.height * scale).toInt()),
                )
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }
}
