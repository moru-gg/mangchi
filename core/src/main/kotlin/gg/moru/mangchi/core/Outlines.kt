package gg.moru.mangchi.core

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.util.BitSet
import kotlin.math.max
import kotlin.math.min

/** What draws a font in the game: a library that comes with it, and each reads a file in its own way. */
enum class FontReader {
    /**
     * stb_truetype, until 1.20.4. It believes all that stands in a file, so the game would end with one that is damaged. The
     * game moves every letter by its left edge twice, and has the line they stand on where the file says how high they go.
     */
    STB,

    /** From 1.20.5 on. It takes only outlines of simple curves, and only whole pixels for the size. */
    FREETYPE,

    /** Ours, for the game until 1.12, which has pictures of all letters. It takes no letter that is made of others. */
    MANGCHI,
}

/**
 * A font for the game to load.
 *
 * @property file with nothing else in it. The next font that is loaded may take its place, so it is only good until then
 * @property size of its square, in the game's pixels
 * @property oversample pixels of the font for one of the game's
 * @property shift how far down it goes, in the game's pixels
 */
class GameFont internal constructor(val file: ByteArray, val size: Float, val oversample: Float, val shift: Float)

/**
 * Glyphs as a `.ttf` file has them, one behind the other.
 *
 * @property places where each begins, and behind the last its end. One without a shape begins where the next does
 * @property areLeftsNew their left edges are where they say, and no longer where the font's table has them
 */
internal class Packed(val data: ByteBuffer, val places: IntArray, val areLeftsNew: Boolean = false)

/** What the glyphs of a font come from. */
internal interface Glyphs {
    /** These, and whatever they are made of. One that is damaged has no shape. */
    fun pack(wanted: BitSet): Packed
}

/**
 * The letters of one font, looked through so that nothing in them can do any harm, and without those that stay the game's own. They
 * are in a file for the game already, and only a few numbers in that depend on how large they are wanted.
 */
internal class Outlines private constructor(
    val reader: FontReader, private val square: Int, private val file: ByteBuffer, private val tables: Map<String, Int>,
    private val places: IntArray, private val advances: IntArray, private val letters: IntArray, private val glyphOf: IntArray,
) {
    /** From the lowest to the highest place of a letter; null for one that isn't there. */
    private fun height(letter: Char): Int? {
        val at = letters.binarySearch(letter.code)
        if (at < 0) return null
        val box = tables.getValue("glyf") + places[glyphOf[at]]
        return file.s16(box + 8) - file.s16(box + 4)
    }

    /**
     * As large as the game's own font, and on the same line. Its file is this one's own, and changes with the next size.
     *
     * @param script what the player reads, which is what has to have the right size
     * @param scale how many pixels of the screen one of the game's takes
     */
    fun forGame(script: Script?, choice: FontChoice, scale: Int): GameFont {
        val own = script?.tall?.let { tall -> height(script.letters[0])?.let { tall * square / it } }
        val usual = own ?: height('H')?.let { CAPITAL * square / it } ?: CAPITAL
        // A pixel of the font has to be one of the screen, or two where these are so small that nobody sees them.
        val oversample = if (scale > SMALL) scale / 2f else scale.toFloat()
        val wanted = usual * choice.size / 100
        val lift = choice.lift / 8f
        return when (reader) {
            FontReader.STB -> {
                arrange(wanted, oversample, lift)
                GameFont(file.array(), wanted, oversample, 0f)
            }
            FontReader.FREETYPE -> GameFont(file.array(), Math.round(wanted * oversample) / oversample, oversample, -Math.round(lift * oversample) / oversample)
            FontReader.MANGCHI -> GameFont(file.array(), wanted, oversample, -lift)
        }
    }

    /** Writes where the letters stand, and how far it is to the next one: whole pixels, so that it is the same wherever a letter stands. */
    private fun arrange(size: Float, oversample: Float, lift: Float) {
        val ascent = Math.round((LINE + ABOVE - lift) * square / size).coerceAtMost(Short.MAX_VALUE.toInt())
        val sums = tables.getValue("hhea")
        file.putShort(sums + 4, ascent.toShort()).putShort(sums + 6, (ascent - square).toShort())
        val perUnit = size * oversample / square
        val widths = tables.getValue("hmtx")
        for (glyph in advances.indices) {
            val advance = advances[glyph]
            if (advance > 0) file.putShort(widths + 4 * glyph, (max(1, Math.round(advance * perUnit)) / perUnit).toInt().toShort())
        }
    }

    companion object {
        /** What the game's capital letters take from top to bottom. */
        private const val CAPITAL = 7f

        /** How far below its top the game's letters stand, and what it takes off the place of each when it draws it. */
        private const val LINE = 7f
        private const val ABOVE = 3f
        private const val SMALL = 6

        /**
         * How many times as wide or high as its square a letter may be. The game's textures don't have room for a larger one, and where it
         * should be there would be the sign for a letter that nobody knows.
         */
        private const val LARGEST = 2

        /** Whether these are the tables of a font that can be drawn here. */
        fun areIn(tables: Set<String>) = "glyf" in tables && "loca" in tables || "CFF " in tables

        /**
         * @param at where it is wanted on each of its axes; null for one that can't be varied
         * @param table reads one of the file's tables; null when it has none of that name
         * @throws RuntimeException or an [IOException] when the font is damaged
         */
        fun read(at: FloatArray?, reader: FontReader, table: (String) -> ByteBuffer?): Outlines {
            fun need(tag: String) = table(tag) ?: throw IOException("there is no $tag")
            val head = need("head")
            val most = need("maxp")
            val count = most.u16(4)
            val square = head.u16(18)
            if (square !in 16..16384) throw IOException("letters of $square units")

            val letters = ArrayList<Int>()
            val glyphOf = ArrayList<Int>()
            val wanted = BitSet(count)
            (LetterTable.read(need("cmap")) ?: throw IOException("nobody knows its letters")).each { letter, glyph ->
                if (glyph < count && !staysTheGames(letter)) {
                    letters += letter
                    glyphOf += glyph
                    wanted.set(glyph)
                }
            }

            val widths = need("hmtx")
            val pairs = need("hhea").u16(34).coerceIn(1, count)
            val advances = IntArray(count) { widths.u16(4 * min(it, pairs - 1)) }
            val list = table("loca")
            val glyphs = if (list == null) CurvedGlyphs(need("CFF "), square, count) else {
                val isLong = head.u16(50) == 1
                val places = IntArray(count + 1) { if (isLong) list.getInt(4 * it) else 2 * list.u16(2 * it) }
                val isAsItIs = at == null || at.all { it == 0f }
                if (isAsItIs && reader != FontReader.MANGCHI) SimpleGlyphs(need("glyf"), places)
                else VariedGlyphs(need("glyf"), places, if (isAsItIs) null else need("gvar"), at ?: FloatArray(0), advances)
            }
            val packed = glyphs.pack(wanted)
            val places = packed.places
            val drawn = letters.indices.filter {
                val box = places[glyphOf[it]]
                fun size(from: Int) = packed.data.s16(box + from + 4) - packed.data.s16(box + from)
                box < places[glyphOf[it] + 1] && size(2) <= LARGEST * square && size(4) <= LARGEST * square
            }
            if (drawn.isEmpty()) throw IOException("it has no letters")
            val letterList = IntArray(drawn.size) { letters[drawn[it]] }
            val glyphList = IntArray(drawn.size) { glyphOf[drawn[it]] }

            val sides = ByteBuffer.allocate(4 * count)
            for (glyph in 0 until count) {
                val at = if (glyph < pairs) 4 * glyph + 2 else 4 * pairs + 2 * (glyph - pairs)
                val left = when {
                    reader == FontReader.STB -> 0
                    packed.areLeftsNew -> if (places[glyph] < places[glyph + 1]) packed.data.s16(places[glyph] + 2) else 0
                    else -> if (at + 2 <= widths.capacity()) widths.s16(at) else 0
                }
                sides.putShort(advances[glyph].toShort()).putShort(left.toShort())
            }
            head.putShort(50, 1)
            val tables = hashMapOf(
                "head" to head.array(), "maxp" to most.array().copyOf(32).also { ByteBuffer.wrap(it).putInt(0, 0x00010000) },
                "cmap" to LetterTable.write(letterList, glyphList, reader != FontReader.MANGCHI),
                "hhea" to ByteBuffer.allocate(36).putInt(0x00010000).putShort(square.toShort()).putShort(34, count.toShort()).array(),
                "hmtx" to sides.array(), "glyf" to packed.data.array(),
                "loca" to ByteBuffer.allocate(4 * places.size).also { list -> places.forEach { list.putInt(it) } }.array(),
            )
            // What its makers have the letters do on few pixels. It is made for the glyphs as they are in the file.
            if (glyphs is SimpleGlyphs) for (tag in listOf("fpgm", "prep", "cvt ")) table(tag)?.let { tables[tag] = it.array() }
            else ByteBuffer.wrap(tables["maxp"]).putShort(26, 0)
            val file = write(tables)
            val starts = (0 until file.u16(4)).associate { String(file.array(), 12 + 16 * it, 4, Charsets.ISO_8859_1) to file.getInt(20 + 16 * it) }
            return Outlines(reader, square, file, starts, places, advances, letterList, glyphList)
        }

        /**
         * Letters that the game's font has, whatever the player has chosen: those that mods and packs draw pictures with, those
         * without a shape, whose width mods count on, and what has to join with what is over and under it.
         */
        private fun staysTheGames(letter: Int): Boolean = when (Character.getType(letter).toByte()) {
            Character.PRIVATE_USE, Character.SURROGATE, Character.CONTROL, Character.FORMAT,
            Character.SPACE_SEPARATOR, Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR -> true
            else -> letter in 0x2500..0x259F || letter in 0x1F000..0x1FAFF
        }

        /** Everything in a font begins at a multiple of four. */
        private fun padded(size: Int) = (size + 3) and -4

        /** A file of one font out of its tables. */
        private fun write(tables: Map<String, ByteArray>): ByteBuffer {
            val sorted = tables.toSortedMap()
            val file = ByteBuffer.allocate(12 + 16 * sorted.size + sorted.values.sumOf { padded(it.size) })
            val most = Integer.highestOneBit(sorted.size)
            file.putInt(0x00010000).putShort(sorted.size.toShort()).putShort((16 * most).toShort())
            file.putShort(Integer.numberOfTrailingZeros(most).toShort()).putShort((16 * (sorted.size - most)).toShort())
            var at = 12 + 16 * sorted.size
            for ((tag, table) in sorted) {
                file.put(tag.toByteArray(Charsets.ISO_8859_1)).putInt(0).putInt(at).putInt(table.size)
                System.arraycopy(table, 0, file.array(), at, table.size)
                at += padded(table.size)
            }
            return file
        }
    }
}

/** The glyphs of a `.ttf` file as they are. What draws them believes everything, so they are looked through before. */
internal class SimpleGlyphs(private val data: ByteBuffer, private val places: IntArray) : Glyphs {
    private val known = ByteArray(places.size)

    override fun pack(wanted: BitSet): Packed {
        wanted.stream().forEach { isRight(it, 0) }
        val count = places.size - 1
        val out = ByteArrayOutputStream()
        val starts = IntArray(count + 1)
        for (glyph in 0 until count) {
            starts[glyph] = out.size()
            if (known[glyph] == RIGHT) out.write(data.array(), places[glyph], places[glyph + 1] - places[glyph])
            if (out.size() > MOST_BYTES) throw IOException("it is too large")
            while (out.size() % 4 != 0) out.write(0)
        }
        starts[count] = out.size()
        return Packed(ByteBuffer.wrap(out.toByteArray()), starts)
    }

    /** Whether one is all there, and has a shape. */
    private fun isRight(glyph: Int, depth: Int): Boolean {
        if (known[glyph] != UNKNOWN) return known[glyph] == RIGHT
        // For as long as it is looked through too: one that is made of itself never ends.
        known[glyph] = WRONG
        val start = places[glyph]
        val end = places[glyph + 1]
        if (depth > DEEPEST || start < 0 || start >= end || end > data.capacity()) return false
        val isRight = try {
            val contours = data.s16(start)
            if (contours < 0) isOfOthers(start + 10, end, depth) else contours > 0 && isSimple(start + 10, end, contours)
        } catch (over: IndexOutOfBoundsException) {
            false
        }
        if (isRight) known[glyph] = RIGHT
        return isRight
    }

    private fun isSimple(start: Int, end: Int, contours: Int): Boolean {
        var points = 0
        for (contour in 0 until contours) {
            val last = data.u16(start + 2 * contour)
            if (last < points) return false
            points = last + 1
        }
        var at = start + 2 * contours
        at += 2 + data.u16(at)
        var left = points
        var size = 0
        while (left > 0) {
            val flag = data.u8(at++)
            val times = if (flag and 0x08 != 0) data.u8(at++) + 1 else 1
            if (times > left) return false
            left -= times
            val across = if (flag and 0x02 != 0) 1 else if (flag and 0x10 != 0) 0 else 2
            val up = if (flag and 0x04 != 0) 1 else if (flag and 0x20 != 0) 0 else 2
            size += times * (across + up)
        }
        return at + size <= end
    }

    /** One that is made of others, each of them moved, and perhaps of another size. */
    private fun isOfOthers(start: Int, end: Int, depth: Int): Boolean {
        var at = start
        while (true) {
            val flags = data.u16(at)
            val other = data.u16(at + 2)
            // Nothing in the game can join two by a point of each.
            if (flags and 0x02 == 0 || other >= places.size - 1) return false
            if (places[other] != places[other + 1] && !isRight(other, depth + 1)) return false
            at += if (flags and 0x01 != 0) 8 else 6
            at += if (flags and 0x08 != 0) 2 else if (flags and 0x40 != 0) 4 else if (flags and 0x80 != 0) 8 else 0
            if (at > end) return false
            if (flags and 0x20 == 0) return true
        }
    }

    private companion object {
        const val UNKNOWN: Byte = 0
        const val RIGHT: Byte = 1
        const val WRONG: Byte = 2
        const val DEEPEST = 6
        const val MOST_BYTES = 128 shl 20
    }
}
