package gg.moru.mangchi.core

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.util.BitSet
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.ceil
import kotlin.math.hypot

/** The outline of one glyph: points it goes through, and between them points that it only bends to. */
internal class Shape {
    var xs = IntArray(128)
        private set
    var ys = IntArray(128)
        private set
    private var on = BooleanArray(128)
    var points = 0
        private set

    /** The last point of each contour. */
    var ends = IntArray(16)
        private set
    var contours = 0
        private set

    fun clear() {
        points = 0
        contours = 0
    }

    fun add(x: Int, y: Int, isOn: Boolean) {
        if (points == xs.size) {
            xs = xs.copyOf(2 * points)
            ys = ys.copyOf(2 * points)
            on = on.copyOf(2 * points)
        }
        xs[points] = x
        ys[points] = y
        on[points++] = isOn
    }

    /** Ends a contour, which goes back to where it began by itself. */
    fun close() {
        val first = if (contours == 0) 0 else ends[contours - 1] + 1
        if (points > first + 1 && on[points - 1] && xs[points - 1] == xs[first] && ys[points - 1] == ys[first]) points--
        // A point or a line has no inside.
        if (points < first + 3) {
            points = first
            return
        }
        if (contours == ends.size) ends = ends.copyOf(2 * contours)
        ends[contours++] = points - 1
    }

    /** As a TrueType file has it, without hints. */
    fun write(into: ByteArrayOutputStream) {
        fun number(value: Int) {
            into.write(value shr 8)
            into.write(value)
        }
        fun least(of: IntArray) = (0 until points).minOf { of[it] }
        fun most(of: IntArray) = (0 until points).maxOf { of[it] }
        number(contours)
        number(least(xs))
        number(least(ys))
        number(most(xs))
        number(most(ys))
        for (contour in 0 until contours) number(ends[contour])
        number(0)
        for (point in 0 until points) into.write((if (on[point]) 1 else 0) or flag(step(xs, point), 0x02, 0x10) or flag(step(ys, point), 0x04, 0x20))
        for (of in listOf(xs, ys)) {
            for (point in 0 until points) {
                val step = step(of, point)
                if (step != 0) if (abs(step) < 256) into.write(abs(step)) else number(step)
            }
        }
    }

    private fun step(of: IntArray, point: Int) = if (point == 0) of[0] else of[point] - of[point - 1]

    /** How a step is written: not at all, as one byte whose sign is here, or as two. */
    private fun flag(step: Int, short: Int, sameOrUp: Int) =
        if (step == 0) sameOrUp else if (abs(step) >= 256) 0 else if (step > 0) short or sameOrUp else short
}

/**
 * The glyphs of an `.otf` file. They are small programs that draw curves of a kind that not every version of the game takes, so they
 * run here, and what they draw is made of the simple curves of a `.ttf`.
 */
internal class CurvedGlyphs(private val data: ByteBuffer, private val square: Int, private val size: Int) : Glyphs {
    private val glyphs: Index
    private val shared: Index

    /** The parts of programs that only some glyphs have, by the group of a glyph. */
    private val own: List<Index?>

    /** Where it stands which group a glyph is in; 0 when there is only one. */
    private val groups: Int

    private val stack = FloatArray(MOST_VALUES)
    private var count = 0
    private var hints = 0
    private var left = 0
    private var isDone = false
    private var x = 0f
    private var y = 0f
    private val shape = Shape()

    /** A list of pieces of the file. */
    private inner class Index(at: Int) {
        val size = data.u16(at)
        private val wide = if (size == 0) 0 else data.u8(at + 2)
        private val places = at + 3
        private val pieces = places + (size + 1) * wide - 1
        val end = if (size == 0) at + 2 else place(size)
        private val bias = if (size < 1240) 107 else if (size < 33900) 1131 else 32768

        private fun place(i: Int): Int {
            var place = 0
            for (at in places + i * wide until places + (i + 1) * wide) place = place shl 8 or data.u8(at)
            return pieces + place
        }

        fun range(i: Int): IntRange {
            if (i !in 0 until size) throw IOException("there is no part $i")
            return place(i) until place(i + 1)
        }

        /** The one that a program means with [number]: they count from the middle, so that most numbers are short. */
        fun called(number: Int) = range(number + bias)
    }

    init {
        val names = Index(data.u8(2))
        val fonts = Index(names.end)
        val font = facts(fonts.range(0))
        shared = Index(Index(fonts.end).end)
        glyphs = Index(font[GLYPHS]?.firstOrNull() ?: throw IOException("it has no glyphs"))
        val several = font[ALL_GROUPS]?.firstOrNull()
        groups = if (several == null) 0 else font[GROUPS]?.firstOrNull() ?: throw IOException("nobody knows the groups of its glyphs")
        own = if (several == null) listOf(ownOf(font)) else Index(several).let { all -> List(all.size) { ownOf(facts(all.range(it))) } }
    }

    private fun ownOf(font: Map<Int, List<Int>>): Index? {
        val (size, at) = font[PRIVATE] ?: return null
        return facts(at until at + size)[PARTS]?.firstOrNull()?.let { Index(at + it) }
    }

    /** What stands between two places about a font: numbers, and behind them what they say. */
    private fun facts(range: IntRange): Map<Int, List<Int>> {
        val facts = HashMap<Int, List<Int>>()
        var values = ArrayList<Int>()
        var at = range.first
        while (at <= range.last) {
            when (val code = data.u8(at++)) {
                in 0..21 -> {
                    facts[if (code == TWO) TWO shl 8 or data.u8(at++) else code] = values
                    values = ArrayList()
                }
                28 -> values += data.s16(at).also { at += 2 }
                29 -> values += data.getInt(at).also { at += 4 }
                30 -> {
                    // A number with a point in it. None of those is of any use here.
                    while (data.u8(at) and 0x0F != 0x0F && data.u8(at) ushr 4 != 0x0F) at++
                    at++
                    values += 0
                }
                in 32..246 -> values += code - 139
                in 247..250 -> values += (code - 247) * 256 + data.u8(at++) + 108
                in 251..254 -> values += -(code - 251) * 256 - data.u8(at++) - 108
                else -> throw IOException("a font says $code")
            }
        }
        return facts
    }

    private fun group(glyph: Int): Int {
        if (groups == 0) return 0
        if (data.u8(groups) == 0) return data.u8(groups + 1 + glyph)
        var low = 0
        var high = data.u16(groups + 1) - 1
        while (low < high) {
            val middle = (low + high + 1) ushr 1
            if (data.u16(groups + 3 + 3 * middle) <= glyph) low = middle else high = middle - 1
        }
        return data.u8(groups + 5 + 3 * low)
    }

    override fun pack(wanted: BitSet): Packed {
        val out = ByteArrayOutputStream()
        val places = IntArray(size + 1)
        for (glyph in 0 until size) {
            places[glyph] = out.size()
            if (wanted[glyph]) {
                try {
                    draw(glyph)
                    if (shape.contours > 0) shape.write(out)
                } catch (damaged: IndexOutOfBoundsException) {
                    // The game has that letter too.
                } catch (damaged: IOException) {
                    // As above.
                }
            }
            while (out.size() % 4 != 0) out.write(0)
        }
        places[size] = out.size()
        return Packed(ByteBuffer.wrap(out.toByteArray()), places, areLeftsNew = true)
    }

    private fun draw(glyph: Int) {
        shape.clear()
        count = 0
        hints = 0
        x = 0f
        y = 0f
        isDone = false
        left = MOST_STEPS
        run(glyphs.range(glyph), own[group(glyph)], 0)
        shape.close()
    }

    private fun run(range: IntRange, own: Index?, depth: Int) {
        if (depth > DEEPEST) throw IOException("its programs never end")
        var at = range.first
        while (at <= range.last && !isDone) {
            if (--left < 0) throw IOException("its programs never end")
            val code = data.u8(at++)
            when (code) {
                28 -> push(data.s16(at).toFloat()).also { at += 2 }
                in 32..246 -> push(code - 139f)
                in 247..250 -> push((code - 247) * 256f + data.u8(at++) + 108)
                in 251..254 -> push(-(code - 251) * 256f - data.u8(at++) - 108)
                255 -> push(data.getInt(at) / 65536f).also { at += 4 }
                10 -> run((own ?: throw IOException("it has no parts")).called(pop()), own, depth + 1)
                29 -> run(shared.called(pop()), own, depth + 1)
                11 -> return
                else -> {
                    when (code) {
                        1, 3, 18, 23 -> hints += count / 2
                        19, 20 -> {
                            hints += count / 2
                            at += (hints + 7) / 8
                        }
                        TWO -> bendTwice(data.u8(at++))
                        else -> go(code)
                    }
                    count = 0
                }
            }
        }
    }

    private fun push(value: Float) {
        stack[count++] = value
    }

    private fun pop() = stack[--count].toInt()

    private fun go(code: Int) {
        when (code) {
            // In front of the first of them may stand how wide the glyph is.
            21 -> move(stack[count - 2], stack[count - 1])
            22 -> move(stack[count - 1], 0f)
            4 -> move(0f, stack[count - 1])
            14 -> isDone = true
            5 -> lines(0, count)
            6, 7 -> for (i in 0 until count) if ((i % 2 == 0) == (code == 6)) line(stack[i], 0f) else line(0f, stack[i])
            8 -> curves(0, count)
            24 -> {
                curves(0, count - 2)
                lines(count - 2, count)
            }
            25 -> {
                lines(0, count - 6)
                curves(count - 6, count)
            }
            26, 27 -> {
                var aside = if (count % 2 == 1) stack[0] else 0f
                for (i in count % 2 until count - 3 step 4) {
                    if (code == 26) curve(aside, stack[i], stack[i + 1], stack[i + 2], 0f, stack[i + 3])
                    else curve(stack[i], aside, stack[i + 1], stack[i + 2], stack[i + 3], 0f)
                    aside = 0f
                }
            }
            30, 31 -> for (i in 0 until count - 3 step 4) {
                val aside = if (count - i == 5) stack[i + 4] else 0f
                if ((i % 8 == 0) == (code == 31)) curve(stack[i], 0f, stack[i + 1], stack[i + 2], aside, stack[i + 3])
                else curve(0f, stack[i], stack[i + 1], stack[i + 2], stack[i + 3], aside)
            }
            else -> throw IOException("a program says $code")
        }
    }

    /** Two curves with a flat place between them. */
    private fun bendTwice(code: Int) {
        val s = stack
        when (code) {
            34 -> {
                curve(s[0], 0f, s[1], s[2], s[3], 0f)
                curve(s[4], 0f, s[5], -s[2], s[6], 0f)
            }
            35 -> curves(0, 12)
            36 -> {
                curve(s[0], s[1], s[2], s[3], s[4], 0f)
                curve(s[5], 0f, s[6], s[7], s[8], -(s[1] + s[3] + s[7]))
            }
            37 -> {
                val across = s[0] + s[2] + s[4] + s[6] + s[8]
                val up = s[1] + s[3] + s[5] + s[7] + s[9]
                val isAcross = abs(across) > abs(up)
                curves(0, 6)
                curve(s[6], s[7], s[8], s[9], if (isAcross) s[10] else -across, if (isAcross) -up else s[10])
            }
            else -> throw IOException("a program says $code")
        }
    }

    private fun move(dx: Float, dy: Float) {
        shape.close()
        x += dx
        y += dy
        shape.add(Math.round(x), Math.round(y), true)
    }

    private fun lines(from: Int, until: Int) {
        for (i in from until until - 1 step 2) line(stack[i], stack[i + 1])
    }

    private fun line(dx: Float, dy: Float) {
        x += dx
        y += dy
        shape.add(Math.round(x), Math.round(y), true)
    }

    private fun curves(from: Int, until: Int) {
        for (i in from until until - 5 step 6) curve(stack[i], stack[i + 1], stack[i + 2], stack[i + 3], stack[i + 4], stack[i + 5])
    }

    /** A curve with two points beside it, by the steps from one to the next, as so many with one that nobody sees where they differ. */
    private fun curve(dx1: Float, dy1: Float, dx2: Float, dy2: Float, dx3: Float, dy3: Float) {
        val off = hypot(dx3 - 2 * dx2 + dx1, dy3 - 2 * dy2 + dy1) * FROM_SIMPLE * UNITS / square
        val pieces = ceil(cbrt(off)).toInt().coerceIn(1, MOST_PIECES)
        val fromX = x
        val fromY = y
        fun along(t: Float, from: Float, d1: Float, d2: Float, d3: Float): Float {
            val s = 1 - t
            return from + t * (3 * s * s * d1 + 3 * s * t * (d1 + d2) + t * t * (d1 + d2 + d3))
        }
        fun speed(t: Float, d1: Float, d2: Float, d3: Float) = 3 * ((1 - t) * (1 - t) * d1 + 2 * (1 - t) * t * d2 + t * t * d3)
        for (piece in 1..pieces) {
            val t = (piece - 1f) / pieces
            val u = piece / pieces.toFloat()
            val nextX = along(u, fromX, dx1, dx2, dx3)
            val nextY = along(u, fromY, dy1, dy2, dy3)
            val viaX = (x + nextX) / 2 + (speed(t, dx1, dx2, dx3) - speed(u, dx1, dx2, dx3)) * (u - t) / 4
            val viaY = (y + nextY) / 2 + (speed(t, dy1, dy2, dy3) - speed(u, dy1, dy2, dy3)) * (u - t) / 4
            shape.add(Math.round(viaX), Math.round(viaY), false)
            shape.add(Math.round(nextX), Math.round(nextY), true)
            x = nextX
            y = nextY
        }
    }

    private companion object {
        /** Begins a number of two bytes. */
        const val TWO = 12
        const val GLYPHS = 17
        const val PRIVATE = 18
        const val PARTS = 19
        const val ALL_GROUPS = TWO shl 8 or 36
        const val GROUPS = TWO shl 8 or 37
        const val MOST_VALUES = 520
        const val MOST_STEPS = 100_000
        const val DEEPEST = 10

        /** How far a curve is from the nearest simple one, for each unit that its steps change by. */
        const val FROM_SIMPLE = 0.0481f

        /** One off in a square of so many is less than the twentieth of a pixel. */
        const val UNITS = 1000f
        const val MOST_PIECES = 8
    }
}
