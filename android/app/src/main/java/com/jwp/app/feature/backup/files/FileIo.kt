package com.jwp.app.feature.backup.files

import android.content.ContentResolver
import android.net.Uri
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** File lớn hơn mức này bị từ chối (tránh đọc nhầm file khổng lồ vào bộ nhớ). */
private const val MAX_READ_BYTES = 64L * 1024 * 1024

/** Đọc toàn bộ một file văn bản UTF-8 qua trình chọn file của hệ thống. */
suspend fun ContentResolver.readText(uri: Uri): String = withContext(Dispatchers.IO) {
    val stream = openInputStream(uri) ?: throw IOException("cannot open $uri")
    stream.use { input ->
        val bytes = input.readNBytes((MAX_READ_BYTES + 1).toInt())
        if (bytes.size > MAX_READ_BYTES) throw IOException("file too large")
        bytes.toString(Charsets.UTF_8)
    }
}

/** Ghi đè một file văn bản UTF-8 (file do người dùng vừa tạo bằng trình chọn file). */
suspend fun ContentResolver.writeText(uri: Uri, text: String) = withContext(Dispatchers.IO) {
    val stream = openOutputStream(uri, "wt") ?: throw IOException("cannot open $uri")
    stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
}

/** Đọc toàn bộ file dạng byte (file zip, file mã hoá UTF-16...), giới hạn kích thước như [readText]. */
suspend fun ContentResolver.readBytes(uri: Uri): ByteArray = withContext(Dispatchers.IO) {
    val stream = openInputStream(uri) ?: throw IOException("cannot open $uri")
    stream.use { input ->
        val bytes = input.readNBytes((MAX_READ_BYTES + 1).toInt())
        if (bytes.size > MAX_READ_BYTES) throw IOException("file too large")
        bytes
    }
}
