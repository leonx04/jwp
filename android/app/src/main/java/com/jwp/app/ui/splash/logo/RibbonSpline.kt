package com.jwp.app.ui.splash.logo

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.util.lerp
import kotlin.math.hypot

/** Một điểm trên đường cong chữ J: vị trí, tiếp tuyến (t), pháp tuyến (n), tỉ lệ độ dài đã đi (u). */
class SplinePoint(
    val x: Float,
    val y: Float,
    val tx: Float,
    val ty: Float,
    val nx: Float,
    val ny: Float,
    val u: Float,
    val dist: Float,
)

/** Đường cong đã lấy mẫu thành nhiều đoạn thẳng nhỏ, tính sẵn độ dài để vẽ dần theo tiến độ. */
class RibbonSpline(private val pts: List<SplinePoint>, private val totalLen: Float) {
    /** Các điểm từ đầu đường cong đến vị trí chiếm `progress` (0..1) tổng chiều dài. */
    fun sample(progress: Float): List<SplinePoint> {
        val target = totalLen * progress.coerceIn(0f, 1f)
        val out = ArrayList<SplinePoint>(pts.size)
        for (i in pts.indices) {
            val cur = pts[i]
            if (cur.dist <= target) {
                out += cur
                continue
            }
            val prev = pts[maxOf(0, i - 1)]
            val seg = cur.dist - prev.dist
            val f = if (seg > MIN_SEGMENT) (target - prev.dist) / seg else 0f
            out += SplinePoint(
                x = lerp(prev.x, cur.x, f), y = lerp(prev.y, cur.y, f),
                tx = lerp(prev.tx, cur.tx, f), ty = lerp(prev.ty, cur.ty, f),
                nx = lerp(prev.nx, cur.nx, f), ny = lerp(prev.ny, cur.ny, f),
                u = lerp(prev.u, cur.u, f), dist = target,
            )
            break
        }
        return out
    }

    companion object {
        /** Đoạn ngắn hơn mức này coi như trùng điểm, tránh chia cho 0. */
        private const val MIN_SEGMENT = 1e-5f

        /** Dựng từ các đoạn Bézier bậc ba, mỗi đoạn là 4 điểm (đầu, 2 điểm điều khiển, cuối). */
        fun fromCubics(segments: List<List<Offset>>, stepsPerSegment: Int): RibbonSpline {
            val raw = ArrayList<Offset>()
            for ((s, seg) in segments.withIndex()) {
                val first = if (s == 0) 0 else 1
                for (i in first..stepsPerSegment) raw += cubic(seg, i / stepsPerSegment.toFloat())
            }
            val dist = FloatArray(raw.size)
            for (i in 1 until raw.size) {
                dist[i] = dist[i - 1] + hypot(raw[i].x - raw[i - 1].x, raw[i].y - raw[i - 1].y)
            }
            val total = dist.last()
            val pts = raw.indices.map { i ->
                val a = raw[maxOf(0, i - 1)]
                val b = raw[minOf(raw.size - 1, i + 1)]
                val dx = b.x - a.x
                val dy = b.y - a.y
                val len = hypot(dx, dy).takeIf { it > 0f } ?: 1f
                val tx = dx / len
                val ty = dy / len
                SplinePoint(raw[i].x, raw[i].y, tx, ty, -ty, tx, if (total > 0f) dist[i] / total else 0f, dist[i])
            }
            return RibbonSpline(pts, total)
        }

        private fun cubic(p: List<Offset>, t: Float): Offset {
            val u = 1f - t
            val a = u * u * u
            val b = 3f * u * u * t
            val c = 3f * u * t * t
            val d = t * t * t
            return Offset(
                a * p[0].x + b * p[1].x + c * p[2].x + d * p[3].x,
                a * p[0].y + b * p[1].y + c * p[2].y + d * p[3].y,
            )
        }
    }
}
