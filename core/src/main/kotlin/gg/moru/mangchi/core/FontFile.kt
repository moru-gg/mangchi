package gg.moru.mangchi.core

import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Path
import java.nio.file.StandardOpenOption.READ
import kotlin.math.max
import kotlin.math.min

/**
 * What texts are written in beside Latin letters.
 *
 * @property letters some that only a font for it has
 * @property tall how many pixels the first of them takes from top to bottom in the game's own font; null where capital letters say how large that is
 */
internal enum class Script(val letters: String, val tall: Float?, private vararg val languages: String) {
    KOREAN("한가힣", 7f, "ko"),
    JAPANESE("国あア", 7.5f, "ja"),
    SIMPLIFIED("国们说", 7.5f, "zh_cn"),
    TRADITIONAL("國們說", 7.5f, "zh_tw", "zh_hk", "lzh"),
    CYRILLIC("Жия", null, "ru", "uk", "be", "bg", "mk", "sr", "kk", "mn", "ba", "tt", "sah", "cv", "ry", "udm"),
    GREEK("Ωλθ", null, "el"),
    ARABIC("عبس", null, "ar", "fa"),
    HEBREW("אבת", null, "he", "yi"),
    THAI("กขอ", null, "th"),
    HINDI("अकह", null, "hi"),
    TAMIL("அகற", null, "ta"),
    ARMENIAN("ԱԲա", null, "hy"),
    GEORGIAN("აბგ", null, "ka"),
    VIETNAMESE("ạơư", null, "vi");

    companion object {
        /** Null for a language that Latin letters are enough for. */
        fun of(language: String?): Script? =
            language?.let { code -> values().firstOrNull { code in it.languages } ?: values().firstOrNull { code.substringBefore('_') in it.languages } }
    }
}

// A font is made of numbers of one, two and four bytes. One behind the end of its table is an exception, and the font damaged.

internal fun ByteBuffer.u8(at: Int) = get(at).toInt() and 0xFF

internal fun ByteBuffer.u16(at: Int) = getShort(at).toInt() and 0xFFFF

internal fun ByteBuffer.s16(at: Int) = getShort(at).toInt()

private fun ByteBuffer.text(at: Int, size: Int, charset: java.nio.charset.Charset) = String(array(), at, size, charset)

/** Where a table of a font is in its file. */
private class Table(val at: Long, val size: Int)

private fun FileChannel.read(at: Long, size: Int): ByteBuffer {
    if (at < 0 || size < 0 || at + size > size()) throw IOException("the file ends before")
    val into = ByteBuffer.allocate(size)
    while (into.hasRemaining()) if (read(into, at + into.position()) < 0) throw IOException("the file ends before")
    return into
}

/**
 * A font as its file says what it is. A file may have several. Only a few small tables are read for that, and the letters
 * themselves when somebody wants the game to be written in it.
 *
 * @property weight from 100 to 900
 * @property hasLatin whether it has the letters that all else is written with
 * @property scripts what else it has the letters of
 */
internal class FontFile private constructor(
    private val path: Path, private val tables: Map<String, Table>, private val names: Map<Int, String>,
    val weight: Int, private val axes: Axes?, val hasLatin: Boolean, val scripts: Set<Script>,
) {
    /** What the family is called: by a language when it has a name in that, and else in English. */
    fun name(language: String?): String = names[LANGUAGES[language?.substringBefore('_')]] ?: name

    /** The same in every language. */
    val name: String get() = names[ENGLISH] ?: names.values.first()

    fun isCalled(name: String) = names.values.any { it.equals(name, ignoreCase = true) }

    /** @throws RuntimeException or an [IOException] when it is damaged */
    fun outlines(reader: FontReader): Outlines = FileChannel.open(path, READ).use { file ->
        fun table(tag: String) = tables[tag]?.let { file.read(it.at, it.size) }
        Outlines.read(axes?.at(weight, table("avar")), reader, ::table)
    }

    companion object {
        private const val COLLECTION = 0x74746366
        private const val MOST_FONTS = 256
        private const val MOST_TABLES = 128

        // By Windows' numbers for languages, without what they say of the country.
        private const val ENGLISH = 0x09
        private val LANGUAGES = mapOf("ko" to 0x12, "ja" to 0x11, "zh" to 0x04, "lzh" to 0x04)

        private const val LATIN = "AZaz09"
        private const val FAMILY = 1
        /** Of all weights and widths, where the other has only four that every old program knows. */
        private const val WHOLE_FAMILY = 16
        private const val USUAL_WIDTH = 5

        /** The fonts in a file that a text can be written in. Those are none of a file that is damaged, or something else altogether. */
        fun read(path: Path): List<FontFile> = try {
            FileChannel.open(path, READ).use { file ->
                places(file).flatMap { at ->
                    try {
                        read(path, file, at)
                    } catch (damaged: RuntimeException) {
                        emptyList()
                    } catch (damaged: IOException) {
                        emptyList()
                    }
                }
            }
        } catch (unreadable: IOException) {
            emptyList()
        }

        /** Where the list of tables begins, for each font. */
        private fun places(file: FileChannel): List<Long> {
            val start = file.read(0, 12)
            if (start.getInt(0) != COLLECTION) return listOf(0)
            val count = start.getInt(8).coerceIn(0, MOST_FONTS)
            val list = file.read(12, 4 * count)
            return List(count) { list.getInt(4 * it).toLong() and 0xFFFFFFFFL }
        }

        /** One, or as many as it has weights. */
        private fun read(path: Path, file: FileChannel, at: Long): List<FontFile> {
            val nothing = emptyList<FontFile>()
            val count = file.read(at, 12).u16(4)
            if (count > MOST_TABLES) return nothing
            val list = file.read(at + 12, 16 * count)
            val tables = HashMap<String, Table>()
            for (entry in 0 until 16 * count step 16) {
                val size = list.getInt(entry + 12)
                tables[list.text(entry, 4, Charsets.ISO_8859_1)] = Table(list.getInt(entry + 8).toLong() and 0xFFFFFFFFL, size)
            }
            if (!Outlines.areIn(tables.keys)) return nothing
            fun table(tag: String, most: Int = Int.MAX_VALUE) = tables[tag]?.let { file.read(it.at, min(it.size, most)) }

            val head = table("head") ?: return nothing
            // Not every font has this one: those of Apple may not.
            val about = table("OS/2", 64)
            val style = about?.u16(62) ?: 0
            val isBold = style and 0x20 != 0 || head.u16(44) and 1 != 0
            val isSlanted = style and 0x201 != 0 || head.u16(44) and 2 != 0
            if (isSlanted) return nothing
            val names = names(table("name") ?: return nothing, about == null || about.u16(6) == USUAL_WIDTH)
            // Apple keeps those to itself that begin with a dot.
            if (names.isEmpty() || names.values.any { it.startsWith(".") }) return nothing
            val letters = LetterTable.read(table("cmap") ?: return nothing) ?: return nothing
            fun has(all: String) = all.all { letters.glyph(it.code) != 0 }
            val hasLatin = has(LATIN)
            val scripts = Script.values().filterTo(HashSet()) { has(it.letters) }
            if (!hasLatin && scripts.isEmpty()) return nothing
            val said = about?.u16(4) ?: 0
            val weight = when {
                said == 0 -> if (isBold) 700 else 400
                // From 1 to 9, as the first ones had it.
                said < 10 -> said * 100
                else -> said
            }
            val axes = if ("gvar" in tables) table("fvar")?.let(Axes::read) else null
            return (axes?.weights ?: listOf(weight)).map { FontFile(path, tables, names, it.coerceIn(100, 900), axes, hasLatin, scripts) }
        }

        /** The family's name by language. */
        private fun names(table: ByteBuffer, isUsualWidth: Boolean): Map<Int, String> {
            val texts = table.u16(4)
            val found = HashMap<Int, MutableMap<Int, String>>()
            for (entry in 6 until 6 + 12 * table.u16(2) step 12) {
                val name = table.u16(entry + 6)
                if (name != FAMILY && name != WHOLE_FAMILY) continue
                val encoding = table.u16(entry + 2)
                val at = texts + table.u16(entry + 10)
                val size = table.u16(entry + 8)
                val (language, charset) = when (table.u16(entry)) {
                    0 -> ENGLISH to Charsets.UTF_16BE
                    1 -> if (encoding == 0 && table.u16(entry + 4) == 0) ENGLISH to Charsets.ISO_8859_1 else continue
                    3 -> if (encoding == 1 || encoding == 10) (table.u16(entry + 4) and 0x3FF) to Charsets.UTF_16BE else continue
                    else -> continue
                }
                val text = table.text(at, size, charset).trim()
                if (text.isNotEmpty()) found.getOrPut(name, ::HashMap)[language] = text
            }
            // One that is narrow has a family of its own only there.
            val order = if (isUsualWidth) listOf(WHOLE_FAMILY, FAMILY) else listOf(FAMILY, WHOLE_FAMILY)
            return order.mapNotNull { found[it] }.firstOrNull().orEmpty()
        }
    }
}

/** Which letter is drawn with which glyph. */
internal class LetterTable private constructor(private val table: ByteBuffer) {
    private val isWhole = table.u16(0) == ALL

    /** 0 when there is none. */
    fun glyph(letter: Int): Int = if (isWhole) glyphOfAll(letter) else glyphOfFirst(letter)

    private fun glyphOfAll(letter: Int): Int {
        var low = 0
        var high = table.getInt(12) - 1
        while (low <= high) {
            val middle = (low + high) ushr 1
            val at = 16 + 12 * middle
            when {
                letter < table.getInt(at) -> high = middle - 1
                letter > table.getInt(at + 4) -> low = middle + 1
                else -> return table.getInt(at + 8) + letter - table.getInt(at)
            }
        }
        return 0
    }

    /** Only the first 65,535 letters of Unicode: runs whose glyphs follow each other, or are listed. */
    private fun glyphOfFirst(letter: Int): Int {
        val twice = table.u16(6)
        var low = 0
        var high = twice / 2
        while (low < high) {
            val middle = (low + high) ushr 1
            if (table.u16(ENDS + 2 * middle) < letter) low = middle + 1 else high = middle
        }
        return if (letter > 0xFFFF || low == twice / 2) 0 else glyph(low, letter)
    }

    private fun glyph(run: Int, letter: Int): Int {
        val twice = table.u16(6)
        val start = ENDS + twice + 2 + 2 * run
        if (letter < table.u16(start)) return 0
        val shift = table.u16(start + twice)
        val list = start + 2 * twice
        val from = table.u16(list)
        if (from == 0) return (letter + shift) and 0xFFFF
        val glyph = table.u16(list + from + 2 * (letter - table.u16(start)))
        return if (glyph == 0) 0 else (glyph + shift) and 0xFFFF
    }

    /** Every letter with its glyph, in their order and once. */
    fun each(action: (Int, Int) -> Unit) {
        val twice = table.u16(6)
        var next = 0
        for (run in 0 until if (isWhole) table.getInt(12) else twice / 2) {
            val at = 16 + 12 * run
            val start = if (isWhole) table.getInt(at) else table.u16(ENDS + twice + 2 + 2 * run)
            val end = if (isWhole) min(table.getInt(at + 4), LAST) else min(table.u16(ENDS + 2 * run), LAST_OF_FIRST)
            for (letter in max(start, next)..end) {
                val glyph = if (isWhole) table.getInt(at + 8) + letter - start else glyph(run, letter)
                if (glyph > 0) action(letter, glyph)
            }
            next = max(next, end + 1)
        }
    }

    companion object {
        private const val ALL = 12
        private const val FIRST = 4
        private const val ENDS = 14
        private const val LAST = 0x10FFFF
        /** The one after it is no letter, only the end of the table. */
        private const val LAST_OF_FIRST = 0xFFFE
        private const val MOST_RUNS = 0x7FFE

        /** Null for a font of signs, which stand in no order that anybody else knows. */
        fun read(table: ByteBuffer): LetterTable? {
            val places = (0 until table.u16(2)).map { 4 + 8 * it }
                .filter { table.u16(it) == 0 || table.u16(it) == 3 && table.u16(it + 2).let { of -> of == 1 || of == 10 } }.map { table.getInt(it + 4) }
            val at = places.firstOrNull { table.u16(it) == ALL } ?: places.firstOrNull { table.u16(it) == FIRST } ?: return null
            table.position(at)
            return LetterTable(table.slice())
        }

        /** The table for these letters, in the form that has room for all, or in the one that everything can read. */
        fun write(letters: IntArray, glyphs: IntArray, isWhole: Boolean): ByteArray {
            val starts = letters.indices.filter { it == 0 || letters[it] != letters[it - 1] + 1 || glyphs[it] != glyphs[it - 1] + 1 }
            val runs = starts.indices.map { starts[it] until (starts.getOrNull(it + 1) ?: letters.size) }
            return if (isWhole) writeAll(letters, glyphs, runs) else writeFirst(letters, glyphs, runs.filter { letters[it.last] <= LAST_OF_FIRST }.take(MOST_RUNS))
        }

        private fun writeAll(letters: IntArray, glyphs: IntArray, runs: List<IntRange>): ByteArray {
            val size = 16 + 12 * runs.size
            val table = ByteBuffer.allocate(12 + size)
            table.putShort(0).putShort(1).putShort(3).putShort(10).putInt(12)
            table.putShort(ALL.toShort()).putShort(0).putInt(size).putInt(0).putInt(runs.size)
            for (run in runs) table.putInt(letters[run.first]).putInt(letters[run.last]).putInt(glyphs[run.first])
            return table.array()
        }

        private fun writeFirst(letters: IntArray, glyphs: IntArray, runs: List<IntRange>): ByteArray {
            // One more, for the one that is no letter and ends the table.
            val twice = 2 * (runs.size + 1)
            val table = ByteBuffer.allocate(12 + 16 + 4 * twice)
            table.putShort(0).putShort(1).putShort(3).putShort(1).putInt(12)
            table.putShort(FIRST.toShort()).putShort((16 + 4 * twice).toShort()).putShort(0).putShort(twice.toShort()).position(12 + ENDS)
            for (run in runs) table.putShort(letters[run.last].toShort())
            table.putShort(-1).putShort(0)
            for (run in runs) table.putShort(letters[run.first].toShort())
            table.putShort(-1)
            for (run in runs) table.putShort((glyphs[run.first] - letters[run.first]).toShort())
            table.putShort(1)
            return table.array()
        }
    }
}
