package gg.moru.mangchi.core

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer

const val LATIN = "ABCHXYZabcxyz0123456789"
const val ENGLISH = 0x409
const val KOREAN = 0x412

fun table(write: DataOutputStream.() -> Unit): ByteArray = ByteArrayOutputStream().also { DataOutputStream(it).write() }.toByteArray()

fun DataOutputStream.shorts(vararg values: Int) = values.forEach { writeShort(it) }

/** A box from [left] to [right] that stands on the line, as a `.ttf` file has it. */
fun box(tall: Int, left: Int = 100, right: Int = 500) = table {
    shorts(1, left, 0, right, tall, 3, 0)
    write(byteArrayOf(1, 1, 1, 1))
    shorts(left, 0, right - left, 0)
    shorts(0, tall, 0, -tall)
}

/**
 * A font made for a test. Each of its letters is a box, unless it has another glyph.
 *
 * @property names of the family by Windows' numbers for languages
 * @property style 1 is italic
 * @property tall how high a letter is in the square of [square] units
 * @property encoding 0 for a font of signs
 * @property more tables beside the usual ones, or instead of them
 */
class TestFont(
    private val names: Map<Int, String> = mapOf(ENGLISH to "Test"), private val letters: String = LATIN, private val weight: Int = 400,
    private val style: Int = 0x40, private val square: Int = 1000, private val tall: (Char) -> Int = { 700 },
    private val glyphs: Map<Char, ByteArray> = emptyMap(), private val encoding: Int = 1, private val more: Map<String, ByteArray?> = emptyMap(),
) {
    private val sorted = letters.toSortedSet().toList()

    /** Behind the one that stands for every letter that is not there. */
    fun glyph(letter: Char) = sorted.indexOf(letter) + 1

    private fun tables(): Map<String, ByteArray> {
        val shapes = listOf(ByteArray(0)) + sorted.map { glyphs[it] ?: box(tall(it)) }
        val count = shapes.size
        val usual = mapOf(
            "head" to table {
                write(ByteArray(18))
                shorts(square)
                write(ByteArray(24))
                shorts(if (style and 1 != 0) 2 else 0, 0, 0, 1, 0)
            },
            // Higher and lower than any letter, by as much as the makers of a font like.
            "hhea" to table { shorts(1, 0, 3 * square, -2 * square, 77, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, count) },
            "maxp" to table { shorts(1, 0, count).also { write(ByteArray(26)) } },
            "OS/2" to table { shorts(4, 0, weight, 5).also { write(ByteArray(54)) }.also { shorts(style, 0) } },
            "hmtx" to table { repeat(count) { shorts(600, 100) } },
            "loca" to table { shapes.fold(0) { at, shape -> writeInt(at).let { at + shape.size } }.also(::writeInt) },
            "glyf" to shapes.fold(ByteArray(0), ByteArray::plus),
            "name" to table {
                val texts = names.values.map { it.toByteArray(Charsets.UTF_16BE) }
                shorts(0, names.size, 6 + 12 * names.size)
                names.keys.forEachIndexed { i, language -> shorts(3, 1, language, 1, texts[i].size, texts.take(i).sumOf { it.size }) }
                texts.forEach(::write)
            },
            "cmap" to table {
                val runs = sorted.map { it.code } + 0xFFFF
                shorts(0, 1, 3, encoding, 0, 12, 4, 16 + 8 * runs.size, 0, 2 * runs.size, 0, 0, 0)
                runs.forEach { shorts(it) }
                shorts(0)
                runs.forEach { shorts(it) }
                sorted.forEach { shorts(glyph(it) - it.code) }
                shorts(1)
                runs.forEach { _ -> shorts(0) }
            },
        )
        return (usual + more).mapNotNull { (tag, table) -> table?.let { tag to it } }.toMap()
    }

    private fun write(start: Int): ByteArray {
        val tables = tables()
        return table {
            writeInt(0x00010000)
            shorts(tables.size, 0, 0, 0)
            var at = start + 12 + 16 * tables.size
            for ((tag, table) in tables) {
                writeBytes(tag)
                writeInt(0)
                writeInt(at)
                writeInt(table.size)
                at += table.size
            }
            tables.values.forEach(::write)
        }
    }

    fun bytes() = write(0)

    companion object {
        /** One file with all of them. */
        fun collection(vararg fonts: TestFont): ByteArray {
            var all = ByteArray(0)
            val places = fonts.map { font -> (12 + 4 * fonts.size + all.size).also { all += font.write(it) } }
            return table {
                writeBytes("ttcf")
                shorts(1, 0, 0, fonts.size)
                places.forEach(::writeInt)
                write(all)
            }
        }
    }
}

/** What the game would find in a file that is made for it. */
class ReadFont(private val file: ByteBuffer) {
    constructor(file: ByteArray) : this(ByteBuffer.wrap(file))

    val tables = (0 until file.getShort(4)).associate {
        String(file.array(), 12 + 16 * it, 4) to file.getInt(12 + 16 * it + 8)
    }
    val square get() = file.getShort(tables.getValue("head") + 18).toInt()
    val ascent get() = file.getShort(tables.getValue("hhea") + 4).toInt()
    val descent get() = file.getShort(tables.getValue("hhea") + 6).toInt()

    /** Letters that follow each other, and the glyph of the first of them. */
    private val runs: List<Pair<IntRange, Int>> = run {
        val table = tables.getValue("cmap") + 12
        if (file.getShort(table).toInt() == 12) List(file.getInt(table + 12)) {
            val at = table + 16 + 12 * it
            file.getInt(at)..file.getInt(at + 4) to file.getInt(at + 8)
        } else {
            val twice = file.getShort(table + 6)
            // The last one is the end of the table.
            List(twice / 2 - 1) {
                val start = file.getChar(table + 16 + twice + 2 * it).code
                start..file.getChar(table + 14 + 2 * it).code to (start + file.getShort(table + 16 + 2 * twice + 2 * it) and 0xFFFF)
            }
        }
    }

    val letters get() = runs.joinToString("") { (run, _) -> run.joinToString("") { it.toChar().toString() } }

    private fun glyph(letter: Char) = runs.first { letter.code in it.first }.let { (run, glyph) -> glyph + letter.code - run.first }

    fun advance(letter: Char) = file.getShort(tables.getValue("hmtx") + 4 * glyph(letter)).toInt()

    fun left(letter: Char) = file.getShort(tables.getValue("hmtx") + 4 * glyph(letter) + 2).toInt()

    private fun place(letter: Char) = tables.getValue("glyf") + file.getInt(tables.getValue("loca") + 4 * glyph(letter))

    /** Left, bottom, right and top. */
    fun edges(letter: Char): List<Int> = List(4) { file.getShort(place(letter) + 2 + 2 * it).toInt() }

    /** Where its only contour goes, and whether it goes through each point. */
    fun points(letter: Char): List<Triple<Int, Int, Boolean>> {
        var at = place(letter) + 10
        val count = file.getShort(at) + 1
        at += 4
        val flags = List(count) { file.get(at++).toInt() }
        fun read(short: Int, same: Int): List<Int> {
            var place = 0
            return flags.map { flag ->
                if (flag and short != 0) place += (file.get(at++).toInt() and 0xFF) * if (flag and same != 0) 1 else -1
                else if (flag and same == 0) place += file.getShort(at).also { at += 2 }
                place
            }
        }
        val xs = read(0x02, 0x10)
        val ys = read(0x04, 0x20)
        return flags.indices.map { Triple(xs[it], ys[it], flags[it] and 1 != 0) }
    }
}
