package com.example.autodraw

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PointF
import android.graphics.RectF
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

object EdgeProcessor {
    // Beshi hole detail beshi, kintu draw e beshi shomoy lagbe
    const val WORK = 200

    fun fit(bw: Int, bh: Int, w: Int, h: Int): RectF {
        val s = minOf(w.toFloat() / bw, h.toFloat() / bh)
        val dw = bw * s
        val dh = bh * s
        val l = (w - dw) / 2f
        val t = (h - dh) / 2f
        return RectF(l, t, l + dw, t + dh)
    }

    fun toStrokes(src: Bitmap, area: RectF): List<List<PointF>> {
        val fr = fit(src.width, src.height, area.width().toInt(), area.height().toInt())
        val sc = WORK.toFloat() / max(src.width, src.height)
        val w = max(8, (src.width * sc).toInt())
        val h = max(8, (src.height * sc).toInt())
        val small = Bitmap.createScaledBitmap(src, w, h, true)
        val px = IntArray(w * h)
        small.getPixels(px, 0, w, 0, 0, w, h)

        val g = FloatArray(w * h) {
            val c = px[it]
            if (Color.alpha(c) < 128) 255f
            else 0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)
        }

        // 3x3 blur
        val b = g.copyOf()
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            var s = 0f
            for (dy in -1..1) for (dx in -1..1) s += g[(y + dy) * w + (x + dx)]
            b[y * w + x] = s / 9f
        }

        // Sobel
        val gx = FloatArray(w * h)
        val gy = FloatArray(w * h)
        val mag = FloatArray(w * h)
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            val a = b[i - w - 1]; val bb = b[i - w]; val c = b[i - w + 1]
            val d = b[i - 1]; val f = b[i + 1]
            val gg = b[i + w - 1]; val hh = b[i + w]; val ii = b[i + w + 1]
            val sx = (c + 2 * f + ii) - (a + 2 * d + gg)
            val sy = (gg + 2 * hh + ii) - (a + 2 * bb + c)
            gx[i] = sx
            gy[i] = sy
            mag[i] = sqrt(sx * sx + sy * sy)
        }

        val sorted = mag.copyOf().also { it.sort() }
        val thr = max(30f, sorted[(sorted.size * 0.88f).toInt()])

        // threshold + non-max suppression (pondoo line)
        val edge = BooleanArray(w * h)
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            val m = mag[i]
            if (m < thr) continue
            val horiz = abs(gx[i]) > abs(gy[i])
            val m1 = if (horiz) mag[i - 1] else mag[i - w]
            val m2 = if (horiz) mag[i + 1] else mag[i + w]
            if (m >= m1 && m >= m2) edge[i] = true
        }

        val visited = BooleanArray(w * h)
        val out = ArrayList<List<PointF>>()
        val ox = area.left + fr.left
        val oy = area.top + fr.top
        val k = fr.width() / w

        fun next(cur: Int): Int {
            for (dy in -1..1) for (dx in -1..1) {
                if (dx == 0 && dy == 0) continue
                val n = cur + dy * w + dx
                if (n in 0 until w * h && edge[n] && !visited[n]) return n
            }
            return -1
        }

        for (start in 0 until w * h) {
            if (!edge[start] || visited[start]) continue
            val pts = ArrayList<PointF>()
            var cur = start
            while (cur >= 0) {
                visited[cur] = true
                pts.add(PointF(ox + (cur % w + 0.5f) * k, oy + (cur / w + 0.5f) * k))
                cur = next(cur)
            }
            if (pts.size >= 4) {
                out.add(pts.filterIndexed { i, _ -> i % 2 == 0 || i == pts.lastIndex })
            }
        }
        return out
    }
}
