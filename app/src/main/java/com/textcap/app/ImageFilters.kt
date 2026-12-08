package com.textcap.app

/**
 * Pixel-level clean-up before text recognition (plain Kotlin, works on ARGB int arrays).
 *
 * [cleanDocument] turns a photo of a printed page into crisp black text on white:
 *  - adaptive threshold: each pixel is compared with its neighbourhood, so grey
 *    highlighter / shading, shadows and uneven light disappear while text stays black
 *  - long thin horizontal lines (underlines, strike-throughs, table rules) are erased,
 *    but only where they are thin, so the letters they touch are kept
 */
object ImageFilters {

    /** Returns new ARGB pixels: black ink on white. */
    fun cleanDocument(argb: IntArray, w: Int, h: Int): IntArray {
        val grey = IntArray(w * h)
        for (i in argb.indices) {
            val c = argb[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            grey[i] = (r * 299 + g * 587 + b * 114) / 1000
        }
        val window = (maxOf(w, h) / 40).coerceIn(15, 151) or 1
        val ink = adaptiveThreshold(grey, w, h, window, k = 0.18f)
        removeHorizontalLines(ink, w, h, minLen = maxOf(w / 30, 40), maxThick = maxOf(4, w / 500))
        return IntArray(w * h) { if (ink[it]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
    }

    /** Pixel is ink if clearly darker than the average of its surroundings. */
    fun adaptiveThreshold(grey: IntArray, w: Int, h: Int, window: Int, k: Float): BooleanArray {
        // Integral image for fast local means
        val stride = w + 1
        val integral = LongArray(stride * (h + 1))
        for (y in 0 until h) {
            var rowSum = 0L
            for (x in 0 until w) {
                rowSum += grey[y * w + x]
                integral[(y + 1) * stride + (x + 1)] = integral[y * stride + (x + 1)] + rowSum
            }
        }
        val half = window / 2
        val out = BooleanArray(w * h)
        for (y in 0 until h) {
            val y0 = maxOf(0, y - half)
            val y1 = minOf(h - 1, y + half)
            for (x in 0 until w) {
                val x0 = maxOf(0, x - half)
                val x1 = minOf(w - 1, x + half)
                val count = (x1 - x0 + 1) * (y1 - y0 + 1)
                val sum = integral[(y1 + 1) * stride + (x1 + 1)] - integral[y0 * stride + (x1 + 1)] -
                    integral[(y1 + 1) * stride + x0] + integral[y0 * stride + x0]
                val mean = sum.toFloat() / count
                val g = grey[y * w + x]
                out[y * w + x] = g < mean * (1f - k) && g < 200
            }
        }
        return out
    }

    /**
     * Erases long, thin, roughly horizontal lines (underlines, strike-throughs).
     * Each line is traced pixel by pixel from left to right, following a gentle slant (photos),
     * jumping gaps of up to 3 px. Only the thin part of each column is erased, so a letter
     * touching the line keeps its shape.
     */
    fun removeHorizontalLines(ink: BooleanArray, w: Int, h: Int, minLen: Int, maxThick: Int) {
        val visited = BooleanArray(w * h)
        val clear = BooleanArray(w * h)
        val pathX = IntArray(w)
        val pathY = IntArray(w)

        // ink segment (top..bottom) through (x, y); returns height
        fun segment(x: Int, y: Int, out: IntArray): Int {
            var top = y
            while (top - 1 >= 0 && ink[(top - 1) * w + x] && y - top <= maxThick) top--
            var bot = y
            while (bot + 1 < h && ink[(bot + 1) * w + x] && bot - y <= maxThick) bot++
            out[0] = top; out[1] = bot
            return bot - top + 1
        }

        val seg = IntArray(2)
        for (y0 in 0 until h) {
            for (x0 in 0 until w) {
                val i0 = y0 * w + x0
                if (!ink[i0] || visited[i0]) continue
                // trace to the right
                var n = 0
                var cy = y0
                var x = x0
                var gap = 0
                var thin = 0
                while (x < w && gap <= 3) {
                    var found = -1
                    for (d in intArrayOf(0, -1, 1)) {
                        val yy = cy + d
                        if (yy in 0 until h && ink[yy * w + x]) { found = yy; break }
                    }
                    if (found >= 0) {
                        cy = found
                        visited[cy * w + x] = true
                        pathX[n] = x; pathY[n] = cy; n++
                        if (segment(x, cy, seg) <= maxThick) thin++
                        gap = 0
                    } else gap++
                    x++
                }
                if (n >= minLen && thin >= n * 0.8f) {
                    for (k in 0 until n) {
                        if (segment(pathX[k], pathY[k], seg) <= maxThick) {
                            for (r in seg[0]..seg[1]) clear[r * w + pathX[k]] = true
                        }
                    }
                }
            }
        }
        for (i in clear.indices) if (clear[i]) ink[i] = false
    }
}
