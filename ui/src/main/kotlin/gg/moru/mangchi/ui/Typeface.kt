package gg.moru.mangchi.ui

import java.nio.ByteBuffer
import kotlin.math.min

/** Our font as its ttf file has it: outlines of lines and simple curves, and how wide each letter is. */
internal class Typeface(file: ByteArray) {
    private val data = ByteBuffer.wrap(file)
    private val glyphs = CharArray(0x10000)
    private val places: IntArray
    private val outlines: Int
    private val widths: Int
    private val widthCount: Int
    val unitsPerEm: Int
    val ascent: Int
    val descent: Int
    val size: Int

    init {
        val tables = HashMap<String, Int>()
        for (i in 0 until u16(4)) {
            val entry = 12 + 16 * i
            tables[String(file, entry, 4, Charsets.ISO_8859_1)] = data.getInt(entry + 8)
        }
        val head = tables.getValue("head")
        val sums = tables.getValue("hhea")
        val loca = tables.getValue("loca")
        unitsPerEm = u16(head + 18)
        ascent = s16(sums + 4)
        descent = -s16(sums + 6)
        widthCount = u16(sums + 34)
        widths = tables.getValue("hmtx")
        outlines = tables.getValue("glyf")
        size = u16(tables.getValue("maxp") + 4)
        val long = u16(head + 50) == 1
        places = IntArray(size + 1) { if (long) data.getInt(loca + 4 * it) else 2 * u16(loca + 2 * it) }
        readLetters(tables.getValue("cmap"))
    }

    private fun u16(at: Int) = data.getShort(at).toInt() and 0xFFFF

    private fun s16(at: Int) = data.getShort(at).toInt()

    private fun u8(at: Int) = data.get(at).toInt() and 0xFF

    /** Runs of letters whose glyphs follow each other or are listed: a table of format 4. */
    private fun readLetters(cmap: Int) {
        val table = (0 until u16(cmap + 2)).map { cmap + data.getInt(cmap + 8 + 8 * it) }.first { u16(it) == 4 }
        val twice = u16(table + 6)
        val ends = table + 14
        val starts = ends + twice + 2
        val shifts = starts + twice
        val lists = shifts + twice
        for (i in 0 until twice step 2) {
            val start = u16(starts + i)
            val list = u16(lists + i)
            for (letter in start..min(u16(ends + i), 0xFFFE)) {
                val glyph = if (list == 0) letter else u16(lists + i + list + 2 * (letter - start))
                if (glyph != 0) glyphs[letter] = (glyph + u16(shifts + i)).toChar()
            }
        }
    }

    /** 0 when it has none. */
    fun glyph(letter: Int): Int = if (letter < glyphs.size) glyphs[letter].code else 0

    fun advance(glyph: Int): Int = u16(widths + 4 * min(glyph, widthCount - 1))

    /** Left, bottom, right and top; null for a letter without ink. */
    fun box(glyph: Int): IntArray? =
        if (isBlank(glyph)) null else IntArray(4) { s16(outlines + places[glyph] + 2 + 2 * it) }

    private fun isBlank(glyph: Int) = places[glyph] == places[glyph + 1]

    /** Draws it with its origin at [x] and [y], on the line that letters stand on. */
    fun draw(glyph: Int, raster: Raster, scale: Float, x: Float, y: Float) {
        if (isBlank(glyph)) return
        val glyphAt = outlines + places[glyph]
        // The script that makes our file leaves no letter that is made of others.
        val contours = s16(glyphAt)
        val ends = glyphAt + 10
        val flags = IntArray(u16(ends + 2 * (contours - 1)) + 1)
        var at = ends + 2 * contours
        at += 2 + u16(at)
        var i = 0
        while (i < flags.size) {
            val flag = u8(at++)
            repeat(if (flag and 0x08 != 0) u8(at++) + 1 else 1) { flags[i++] = flag }
        }
        val xs = FloatArray(flags.size)
        val ys = FloatArray(flags.size)
        at = readPlaces(flags, at, 0x02, 0x10, xs, x, scale)
        readPlaces(flags, at, 0x04, 0x20, ys, y, -scale)
        var first = 0
        for (contour in 0 until contours) {
            val last = u16(ends + 2 * contour)
            drawContour(flags, xs, ys, first, last, raster)
            first = last + 1
        }
    }

    private fun readPlaces(
        flags: IntArray, start: Int, short: Int, same: Int, into: FloatArray, origin: Float, scale: Float,
    ): Int {
        var at = start
        var place = 0
        for ((i, flag) in flags.withIndex()) {
            if (flag and short != 0) {
                val by = u8(at++)
                place += if (flag and same != 0) by else -by
            } else if (flag and same == 0) {
                place += s16(at)
                at += 2
            }
            into[i] = origin + place * scale
        }
        return at
    }

    /** Points on the outline and beside it. Between two beside it lies one on it that the file leaves out. */
    private fun drawContour(flags: IntArray, xs: FloatArray, ys: FloatArray, first: Int, last: Int, raster: Raster) {
        val begin = (first..last).firstOrNull { flags[it] and 1 != 0 }
        val startX = if (begin != null) xs[begin] else (xs[first] + xs[last]) / 2
        val startY = if (begin != null) ys[begin] else (ys[first] + ys[last]) / 2
        var x = startX
        var y = startY
        var via = -1
        var at = begin ?: last
        repeat(last - first + 1) {
            at = if (at == last) first else at + 1
            val isOn = flags[at] and 1 != 0
            if (via >= 0) {
                val toX = if (isOn) xs[at] else (xs[via] + xs[at]) / 2
                val toY = if (isOn) ys[at] else (ys[via] + ys[at]) / 2
                raster.curve(x, y, xs[via], ys[via], toX, toY)
                x = toX
                y = toY
            } else if (isOn) {
                raster.line(x, y, xs[at], ys[at])
                x = xs[at]
                y = ys[at]
            }
            via = if (isOn) -1 else at
        }
        if (via >= 0) raster.curve(x, y, xs[via], ys[via], startX, startY)
    }
}
