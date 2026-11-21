package com.jwp.app.feature.backup.files

import java.io.ByteArrayInputStream
import java.nio.charset.Charset
import java.util.zip.ZipInputStream

/** Hai byte đầu của file zip (`PK`). */
private const val ZIP_MAGIC_0 = 0x50.toByte()
private const val ZIP_MAGIC_1 = 0x4B.toByte()

/** Ivy Wallet xuất file `.zip` chứa một file `.json`, có thể mã hoá UTF-8 hoặc UTF-16. */
object IvyFileReader {

    /** Lấy nội dung văn bản JSON từ file Ivy (zip hoặc JSON đã giải nén), mọi kiểu mã hoá thường gặp. */
    fun readText(bytes: ByteArray): String = decode(extractJson(bytes))

    /** Nếu là zip thì lấy file `.json` lớn nhất bên trong; không phải zip thì giữ nguyên. */
    fun extractJson(bytes: ByteArray): ByteArray {
        if (bytes.size < 2 || bytes[0] != ZIP_MAGIC_0 || bytes[1] != ZIP_MAGIC_1) return bytes
        var best: ByteArray? = null
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory && entry.name.endsWith(".json", ignoreCase = true)) {
                    val data = zip.readBytes()
                    if (best == null || data.size > best!!.size) best = data
                }
            }
        }
        return best ?: throw IllegalArgumentException("no json in zip")
    }

    /** Đoán mã hoá theo BOM, không có BOM thì theo vị trí byte 0 (ký tự `{` của UTF-16 có một byte 0). */
    fun decode(bytes: ByteArray): String {
        val (charset, skip) = when {
            bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() ->
                Charsets.UTF_8 to 3
            bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> Charsets.UTF_16BE to 2
            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> Charsets.UTF_16LE to 2
            bytes.size >= 2 && bytes[0] == 0.toByte() && bytes[1] != 0.toByte() -> Charsets.UTF_16BE to 0
            bytes.size >= 2 && bytes[1] == 0.toByte() && bytes[0] != 0.toByte() -> Charsets.UTF_16LE to 0
            else -> Charsets.UTF_8 to 0
        }
        return String(bytes, skip, bytes.size - skip, charset as Charset)
    }
}
