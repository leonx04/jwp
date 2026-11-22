package com.jwp.app.core.images

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Cạnh ảnh biểu tượng sau khi thu nhỏ (px). Đủ nét cho ô 48dp ở màn hình mật độ cao. */
private const val ICON_SIZE_PX = 192
private const val ICON_DIR = "icons"
private const val CACHE_ENTRIES = 48
private const val PNG_QUALITY = 100

/**
 * Lưu ảnh biểu tượng ví người dùng chọn: cắt vuông ở giữa, thu về 192px, ghi PNG vào thư mục riêng của app
 * (không cần quyền truy cập bộ nhớ). Khoá `img:<mã>` được lưu ở cột biểu tượng của ví.
 */
object CustomIconStore {
    private val cache = LruCache<String, ImageBitmap>(CACHE_ENTRIES)

    private fun file(context: Context, id: String) = File(File(context.filesDir, ICON_DIR), "$id.png")

    /** Đọc ảnh người dùng chọn, xử lý và lưu. Trả về khoá mới; ném lỗi nếu không đọc được ảnh. */
    suspend fun save(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "not an image" }

        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, ICON_SIZE_PX)
        }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: error("cannot decode image")
        val crop = centerSquare(decoded.width, decoded.height)
        val square = Bitmap.createBitmap(decoded, crop.x, crop.y, crop.side, crop.side)
        val scaled = Bitmap.createScaledBitmap(square, ICON_SIZE_PX, ICON_SIZE_PX, true)

        val key = CustomIconKey.create()
        val id = checkNotNull(CustomIconKey.idOf(key))
        val target = file(context, id)
        target.parentFile?.mkdirs()
        target.outputStream().use { scaled.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, it) }
        key
    }

    /** Ảnh của một khoá; `null` nếu khoá không phải ảnh hoặc file đã mất (vd sau khi khôi phục sang máy khác). */
    suspend fun load(context: Context, key: String?): ImageBitmap? {
        val id = CustomIconKey.idOf(key) ?: return null
        cache.get(id)?.let { return it }
        return withContext(Dispatchers.IO) {
            val source = file(context, id).takeIf { it.exists() } ?: return@withContext null
            BitmapFactory.decodeFile(source.absolutePath)?.asImageBitmap()?.also { cache.put(id, it) }
        }
    }

    /** Xoá file ảnh của khoá (nếu có). */
    suspend fun delete(context: Context, key: String?) {
        val id = CustomIconKey.idOf(key) ?: return
        cache.remove(id)
        withContext(Dispatchers.IO) { file(context, id).delete() }
    }
}
