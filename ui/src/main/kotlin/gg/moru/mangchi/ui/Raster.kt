package gg.moru.mangchi.ui

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Makes pixels of outlines. For every edge it notes in each line of pixels how much more is covered than one
 * pixel further left; the sum from the left is then how much of a pixel is inside.
 */
internal class Raster(val width: Int, val height: Int) {
    // An edge on the right border is noted up to two pixels behind it.
    private val stride = width + 2
    private val steps = FloatArray(stride * height)

    fun line(x0: Float, y0: Float, x1: Float, y1: Float) {
        if (y0 == y1) return
        val sign = if (y0 < y1) 1f else -1f
        val topX = if (y0 < y1) x0 else x1
        val top = min(y0, y1)
        val bottom = max(y0, y1)
        val slope = (x1 - x0) / (y1 - y0)
        for (y in max(0, floor(top).toInt()) until min(height, ceil(bottom).toInt())) {
            val from = max(top, y.toFloat())
            val to = min(bottom, y + 1f)
            val a = (topX + (from - top) * slope).coerceIn(0f, width.toFloat())
            val b = (topX + (to - top) * slope).coerceIn(0f, width.toFloat())
            step(y * stride, min(a, b), max(a, b), (to - from) * sign)
        }
    }

    /** An edge between [left] and [right] in one line of pixels, over [tall] of its height. */
    private fun step(row: Int, left: Float, right: Float, tall: Float) {
        val run = right - left
        var before = 0f
        var beside = 0f
        for (x in left.toInt()..ceil(right).toInt()) {
            val edge = x + 1f
            // What lies right of the edge and left of this place.
            val until = when {
                edge <= left -> 0f
                edge < right -> tall * (edge - left) * (edge - left) / (2 * run)
                else -> tall * (edge - right + run / 2)
            }
            val here = until - before
            steps[row + x] += here - beside
            before = until
            beside = here
        }
    }

    fun curve(x0: Float, y0: Float, viaX: Float, viaY: Float, x1: Float, y1: Float) {
        // So many straight pieces that none is off by more than a tenth of a pixel.
        val bend = hypot(x0 - 2 * viaX + x1, y0 - 2 * viaY + y1)
        val pieces = ceil(sqrt(bend * 2.5f)).toInt().coerceIn(1, 32)
        var x = x0
        var y = y0
        for (i in 1..pieces) {
            val t = i / pieces.toFloat()
            val s = 1 - t
            val nextX = s * s * x0 + 2 * s * t * viaX + t * t * x1
            val nextY = s * s * y0 + 2 * s * t * viaY + t * t * y1
            line(x, y, nextX, nextY)
            x = nextX
            y = nextY
        }
    }

    /** White, as opaque as it is covered. */
    fun into(colors: IntArray, at: Int, across: Int) {
        for (y in 0 until height) {
            var sum = 0f
            for (x in 0 until width) {
                sum += steps[y * stride + x]
                val alpha = (min(abs(sum), 1f) * 255 + 0.5f).toInt()
                colors[at + y * across + x] = (alpha shl 24) or 0xFFFFFF
            }
        }
    }
}
