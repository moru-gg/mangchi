package gg.moru.mangchi.core

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.util.BitSet
import kotlin.math.max
import kotlin.math.min

/**
 * What a font can be varied in, when one file has all its weights.
 *
 * @property weights those its makers have a name for
 */
internal class Axes private constructor(private val tags: List<String>, private val ranges: List<FloatArray>, val weights: List<Int>) {
    /**
     * Where a weight is on each axis, from -1 to 1; 0 is what the glyphs in the file are.
     *
     * @param bends says for each axis how far something is along the way; null when that is even
     */
    fun at(weight: Int, bends: ByteBuffer?): FloatArray {
        val places = FloatArray(tags.size)
        val axis = tags.indexOf(WEIGHT)
        val (least, usual, most) = ranges[axis]
        val value = weight.toFloat().coerceIn(least, most)
        places[axis] = if (value < usual) (value - usual) / (usual - least) else if (value > usual) (value - usual) / (most - usual) else 0f
        if (bends != null) places[axis] = bent(places[axis], axis, bends)
        return places
    }

    private fun bent(value: Float, axis: Int, bends: ByteBuffer): Float {
        var at = 8
        repeat(axis) { at += 2 + 4 * bends.u16(at) }
        val count = bends.u16(at)
        fun from(i: Int) = bends.part(at + 2 + 4 * i)
        fun to(i: Int) = bends.part(at + 4 + 4 * i)
        val next = (1 until count).firstOrNull { value <= from(it) } ?: return value
        val width = from(next) - from(next - 1)
        return if (width == 0f) to(next) else to(next - 1) + (value - from(next - 1)) / width * (to(next) - to(next - 1))
    }

    companion object {
        private const val WEIGHT = "wght"

        /** Null for a font without weights. */
        fun read(table: ByteBuffer): Axes? {
            val first = table.u16(4)
            val count = table.u16(8)
            val size = table.u16(10)
            val tags = List(count) { String(table.array(), first + size * it, 4, Charsets.ISO_8859_1) }
            val ranges = List(count) { axis -> FloatArray(3) { table.getInt(first + size * axis + 4 + 4 * it) / 65536f } }
            val weight = tags.indexOf(WEIGHT)
            if (weight < 0) return null
            val named = first + size * count
            val weights = (0 until table.u16(12)).map { table.getInt(named + table.u16(14) * it + 4 + 4 * weight) / 65536f }
            return Axes(tags, ranges, (weights + ranges[weight][1]).map { Math.round(it) }.distinct().sorted())
        }
    }
}

/** A number from -2 to 2 in two bytes. */
private fun ByteBuffer.part(at: Int) = s16(at) / 16384f

/**
 * The glyphs of a `.ttf` file in another weight than they are drawn in: it says how far each point goes for that. None of them is made of
 * others any more.
 *
 * @param of how far the points go; null when they stay where they are
 */
internal class VariedGlyphs(
    private val glyphs: ByteBuffer, private val places: IntArray, of: ByteBuffer?, private val at: FloatArray, private val advances: IntArray,
) : Glyphs {
    private class Points(val xs: FloatArray, val ys: FloatArray, val on: BooleanArray, val ends: IntArray)

    private val changes = of ?: ByteBuffer.allocate(20)
    private val shared = changes.getInt(8)
    private val list = changes.getInt(16)
    private val isLong = changes.u16(14) and 1 == 1
    private val count = changes.u16(12)

    override fun pack(wanted: BitSet): Packed {
        val out = ByteArrayOutputStream()
        val starts = IntArray(places.size)
        val shape = Shape()
        for (glyph in 0 until places.size - 1) {
            starts[glyph] = out.size()
            if (wanted[glyph]) {
                shape.clear()
                try {
                    val points = points(glyph, 0, true)
                    var first = 0
                    for (end in points.ends) {
                        for (i in first..end) shape.add(Math.round(points.xs[i]), Math.round(points.ys[i]), points.on[i])
                        shape.close()
                        first = end + 1
                    }
                    if (shape.contours > 0) shape.write(out)
                } catch (damaged: IndexOutOfBoundsException) {
                    // The game has that letter too.
                } catch (damaged: IOException) {
                    // As above.
                }
            }
            while (out.size() % 4 != 0) out.write(0)
        }
        starts[places.size - 1] = out.size()
        return Packed(ByteBuffer.wrap(out.toByteArray()), starts, areLeftsNew = true)
    }

    /** @param isLetter then it says how wide the letter is */
    private fun points(glyph: Int, depth: Int, isLetter: Boolean): Points {
        if (depth > DEEPEST) throw IOException("a glyph is made of itself")
        val start = places[glyph]
        val end = places[glyph + 1]
        if (start < 0 || start >= end || end > glyphs.capacity()) return Points(FloatArray(0), FloatArray(0), BooleanArray(0), IntArray(0))
        val contours = glyphs.s16(start)
        return if (contours < 0) joined(glyph, start + 10, depth, isLetter) else single(glyph, start + 10, contours, isLetter)
    }

    private fun single(glyph: Int, start: Int, contours: Int, isLetter: Boolean): Points {
        val ends = IntArray(contours) { glyphs.u16(start + 2 * it) }
        for (i in 1 until contours) if (ends[i] <= ends[i - 1]) throw IOException("contours in no order")
        val size = if (contours == 0) 0 else ends.last() + 1
        var at = start + 2 * contours
        at += 2 + glyphs.u16(at)
        val flags = IntArray(size)
        var i = 0
        while (i < size) {
            val flag = glyphs.u8(at++)
            repeat(if (flag and 0x08 != 0) glyphs.u8(at++) + 1 else 1) { flags[i++] = flag }
        }
        fun read(short: Int, same: Int): FloatArray {
            var place = 0
            return FloatArray(size) {
                val flag = flags[it]
                if (flag and short != 0) {
                    val step = glyphs.u8(at++)
                    place += if (flag and same != 0) step else -step
                } else if (flag and same == 0) {
                    place += glyphs.s16(at)
                    at += 2
                }
                place.toFloat()
            }
        }
        val xs = read(0x02, 0x10)
        val ys = read(0x04, 0x20)
        change(glyph, xs, ys, ends, isLetter)
        return Points(xs, ys, BooleanArray(size) { flags[it] and 1 != 0 }, ends)
    }

    /** One that is made of others: each of them is moved, and it may be of another size. */
    private fun joined(glyph: Int, start: Int, depth: Int, isLetter: Boolean): Points {
        val parts = ArrayList<Int>()
        var at = start
        do {
            parts += at
            val flags = glyphs.u16(at)
            if (flags and 0x02 == 0) throw IOException("joined by their points")
            at += if (flags and 0x01 != 0) 8 else 6
            at += if (flags and 0x08 != 0) 2 else if (flags and 0x40 != 0) 4 else if (flags and 0x80 != 0) 8 else 0
        } while (flags and 0x20 != 0)
        fun isWide(part: Int) = glyphs.u16(part) and 0x01 != 0
        val xs = FloatArray(parts.size) { i -> parts[i].let { if (isWide(it)) glyphs.s16(it + 4) else glyphs.get(it + 4).toInt() }.toFloat() }
        val ys = FloatArray(parts.size) { i -> parts[i].let { if (isWide(it)) glyphs.s16(it + 6) else glyphs.get(it + 5).toInt() }.toFloat() }
        change(glyph, xs, ys, null, isLetter)

        val all = parts.map { points(glyphs.u16(it + 2), depth + 1, false) }
        var points = 0
        val ends = ArrayList<Int>()
        for (one in all) {
            one.ends.mapTo(ends) { it + points }
            points += one.xs.size
        }
        val allX = FloatArray(points)
        val allY = FloatArray(points)
        val on = BooleanArray(points)
        var next = 0
        for ((i, one) in all.withIndex()) {
            val part = parts[i]
            val flags = glyphs.u16(part)
            val sizes = part + if (isWide(part)) 8 else 6
            val xx = if (flags and 0xC8 != 0) glyphs.part(sizes) else 1f
            val xy = if (flags and 0x80 != 0) glyphs.part(sizes + 2) else 0f
            val yx = if (flags and 0x80 != 0) glyphs.part(sizes + 4) else 0f
            val yy = if (flags and 0x40 != 0) glyphs.part(sizes + 2) else if (flags and 0x80 != 0) glyphs.part(sizes + 6) else xx
            for (point in one.xs.indices) {
                allX[next] = one.xs[point] * xx + one.ys[point] * yx + xs[i]
                allY[next] = one.xs[point] * xy + one.ys[point] * yy + ys[i]
                on[next++] = one.on[point]
            }
        }
        return Points(allX, allY, on, ends.toIntArray())
    }

    /**
     * Moves the points of a glyph, and behind them the four that say how large it is: the second of those is where the next letter begins.
     *
     * @param ends null when the points are the places of other glyphs, which have nothing to do with each other
     */
    private fun change(glyph: Int, xs: FloatArray, ys: FloatArray, ends: IntArray?, isLetter: Boolean) {
        if (glyph >= count) return
        fun place(i: Int) = if (isLong) changes.getInt(20 + 4 * i) else 2 * changes.u16(20 + 2 * i)
        val start = list + place(glyph)
        if (place(glyph + 1) == place(glyph)) return
        val size = xs.size + 4
        val tuples = changes.u16(start)
        var header = start + 4
        var data = start + changes.u16(start + 2)
        var usual: IntArray? = null
        if (tuples and 0x8000 != 0) {
            val reader = Reader(data)
            usual = reader.points()
            data = reader.at
        }
        val sumX = FloatArray(size)
        val sumY = FloatArray(size)
        repeat(tuples and 0x0FFF) {
            val length = changes.u16(header)
            val index = changes.u16(header + 2)
            header += 4
            val peak = if (index and 0x8000 != 0) header.also { header += 2 * at.size } else shared + 2 * at.size * (index and 0x0FFF)
            val range = if (index and 0x4000 != 0) header.also { header += 4 * at.size } else -1
            val share = share(peak, range)
            if (share != 0f) {
                val reader = Reader(data)
                val points = if (index and 0x2000 != 0) reader.points() else usual
                val steps = points?.size ?: size
                val dx = reader.steps(steps)
                val dy = reader.steps(steps)
                if (points == null) {
                    for (i in 0 until size) {
                        sumX[i] += dx[i] * share
                        sumY[i] += dy[i] * share
                    }
                } else {
                    spread(points, dx, xs, ends, share, sumX)
                    spread(points, dy, ys, ends, share, sumY)
                }
            }
            data += length
        }
        for (i in xs.indices) {
            xs[i] += sumX[i]
            ys[i] += sumY[i]
        }
        if (isLetter) advances[glyph] = max(0, Math.round(advances[glyph] + sumX[size - 3] - sumX[size - 4]))
    }

    /** How much of a change is wanted where we are. */
    private fun share(peak: Int, range: Int): Float {
        var share = 1f
        for (axis in at.indices) {
            val top = changes.part(peak + 2 * axis)
            val here = at[axis]
            if (top == 0f || here == top) continue
            val from = if (range < 0) min(0f, top) else changes.part(range + 2 * axis)
            val until = if (range < 0) max(0f, top) else changes.part(range + 2 * at.size + 2 * axis)
            if (here <= from || here >= until) return 0f
            share *= if (here < top) (here - from) / (top - from) else (until - here) / (until - top)
        }
        return share
    }

    /** Points that nothing is said of go with those next to them on their contour. */
    private fun spread(points: IntArray, steps: FloatArray, from: FloatArray, ends: IntArray?, share: Float, into: FloatArray) {
        val known = BooleanArray(into.size)
        val own = FloatArray(into.size)
        for ((i, point) in points.withIndex()) if (point < own.size) {
            known[point] = true
            own[point] = steps[i]
        }
        var first = 0
        for (end in ends ?: IntArray(0)) {
            val told = (first..end).filter { known[it] }
            for ((i, one) in told.withIndex()) {
                val next = told[(i + 1) % told.size]
                var point = if (one == end) first else one + 1
                while (point != next) {
                    own[point] = between(from[point], from[one], from[next], own[one], own[next])
                    point = if (point == end) first else point + 1
                }
            }
            first = end + 1
        }
        for (i in into.indices) into[i] += own[i] * share
    }

    private fun between(at: Float, one: Float, other: Float, step: Float, otherStep: Float): Float = when {
        one == other -> if (step == otherStep) step else 0f
        at <= min(one, other) -> if (one < other) step else otherStep
        at >= max(one, other) -> if (one > other) step else otherStep
        else -> step + (at - one) / (other - one) * (otherStep - step)
    }

    /** Reads numbers that are written with as few bytes as can be. */
    private inner class Reader(var at: Int) {
        /** Null for all there are. */
        fun points(): IntArray? {
            var size = changes.u8(at++)
            if (size == 0) return null
            if (size and 0x80 != 0) size = (size and 0x7F) shl 8 or changes.u8(at++)
            val points = IntArray(size)
            var i = 0
            var point = 0
            while (i < size) {
                val run = changes.u8(at++)
                repeat((run and 0x7F) + 1) {
                    point += if (run and 0x80 != 0) changes.u16(at).also { at += 2 } else changes.u8(at++)
                    points[i++] = point
                }
            }
            return points
        }

        fun steps(size: Int): FloatArray {
            val steps = FloatArray(size)
            var i = 0
            while (i < size) {
                val run = changes.u8(at++)
                repeat((run and 0x3F) + 1) {
                    steps[i++] = when {
                        run and 0x80 != 0 -> 0f
                        run and 0x40 != 0 -> changes.s16(at).toFloat().also { at += 2 }
                        else -> changes.get(at++).toFloat()
                    }
                }
            }
            return steps
        }
    }

    private companion object {
        const val DEEPEST = 6
    }
}
