package com.jwp.app.core.images

/** Hình vuông cắt ở giữa ảnh: góc trên trái và cạnh. */
data class SquareCrop(val x: Int, val y: Int, val side: Int)

/** Cắt hình vuông lớn nhất ở chính giữa ảnh `width` × `height`. */
fun centerSquare(width: Int, height: Int): SquareCrop {
    val side = minOf(width, height)
    return SquareCrop(x = (width - side) / 2, y = (height - side) / 2, side = side)
}

/**
 * Hệ số thu nhỏ (luỹ thừa của 2) khi giải mã để ảnh vẫn không nhỏ hơn `target` ở cạnh ngắn:
 * tiết kiệm bộ nhớ với ảnh chụp lớn mà vẫn đủ nét sau khi thu về `target`.
 */
fun sampleSizeFor(width: Int, height: Int, target: Int): Int {
    var sample = 1
    val shortSide = minOf(width, height)
    while (shortSide / (sample * 2) >= target) sample *= 2
    return sample
}
