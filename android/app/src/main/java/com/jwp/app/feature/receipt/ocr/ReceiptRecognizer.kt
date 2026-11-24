package com.jwp.app.feature.receipt.ocr

import android.content.Context
import android.graphics.ImageDecoder
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Cạnh dài tối đa (px) khi đưa ảnh vào bộ nhận dạng chữ. */
private const val MAX_SIDE = 3000

/**
 * Nhận dạng chữ trên ảnh bằng ML Kit (mô hình Latin đóng gói sẵn trong app, chạy hoàn toàn trên máy, không cần mạng).
 * Tiếng Việt viết bằng chữ Latin nên đọc được; dấu hay bị mất hoặc sai, phần lõi Rust đã chịu được điều đó.
 */
object ReceiptRecognizer {

    /** Đọc ảnh tại `uri` (tự xoay đúng chiều theo EXIF) và trả về các dòng chữ kèm toạ độ. */
    suspend fun recognize(context: Context, uri: Uri): List<OcrLine> {
        // Giải mã ảnh bằng ImageDecoder: tự xoay theo EXIF và đọc được mọi loại đường dẫn (bộ chọn ảnh, clipboard,
        // file chụp). Ảnh quá lớn được thu nhỏ để không tràn bộ nhớ; chữ vẫn đủ rõ để đọc.
        val bitmap = withContext(Dispatchers.IO) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > MAX_SIDE) {
                    val scale = MAX_SIDE.toFloat() / longest
                    decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
                }
            }
        }
        val image = InputImage.fromBitmap(bitmap, 0)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            suspendCancellableCoroutine { continuation ->
                recognizer.process(image)
                    .addOnSuccessListener { text ->
                        val lines = text.textBlocks.flatMap { it.lines }.mapNotNull { line ->
                            line.boundingBox?.let { box -> OcrLine(line.text, box.left, box.top, box.right, box.bottom) }
                        }
                        continuation.resume(lines)
                    }
                    .addOnFailureListener { continuation.resumeWithException(it) }
            }
        } finally {
            recognizer.close()
        }
    }
}
