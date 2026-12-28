package gg.moru.mangchi.scan

import gg.moru.mangchi.core.CodeScan
import gg.moru.mangchi.core.Drawn
import gg.moru.mangchi.core.LineScan
import gg.moru.mangchi.core.Painter
import gg.moru.mangchi.core.Purpose
import gg.moru.mangchi.core.WordOrder
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.file.Path

/** Looks for the texts with the app's own finder, which is a library written in Rust. */
class NativeScan : CodeScan {
    override fun texts(jars: List<Path>, folder: Path): List<Map<String, String>?> {
        if (jars.isEmpty()) return emptyList()
        Library.load(folder)
        val found = Native.texts(jars.joinToString("\u0000").toByteArray(), THREADS)
        return ByteBuffer.wrap(found).all(jars.size) { LinkedHashMap<String, String>().also { texts -> repeat(it) { texts[text()] = text() } } }
    }
}

/** Reads the lines with the app's own readers, out of the same library. */
class NativeLines : LineScan {
    override fun load(folder: Path) = Library.load(folder)

    override fun lines(game: Path, files: List<String>, language: String): List<List<LineScan.File>?> {
        if (files.isEmpty()) return emptyList()
        val names = (listOf(game.toAbsolutePath().toString()) + files).joinToString("\u0000").toByteArray()
        // Nobody waits for these.
        val threads = (THREADS / 2).coerceAtLeast(1)
        return ByteBuffer.wrap(Native.rows(names, language.toByteArray(), threads)).all(files.size) { count -> List(count) { file() } }
    }

    private fun ByteBuffer.file(): LineScan.File {
        val path = text()
        val purpose = when (get().toInt()) {
            1 -> Purpose.QUESTS
            2 -> Purpose.BOOKS
            3 -> Purpose.MENUS
            else -> Purpose.DATA
        }
        return LineScan.File(path, purpose, List(getInt()) { LineScan.Line("%016x".format(getLong()), get().toInt() != 0) })
    }

    override fun stands(language: String, rows: List<LineScan.Row>): List<LineScan.Stand> {
        val bytes = ByteArrayOutputStream()
        val out = DataOutputStream(bytes)
        for (row in rows) for (text in listOf(row.key, row.english, row.said)) {
            val said = text?.toByteArray()
            out.writeInt(said?.size ?: -1)
            if (said != null) out.write(said)
        }
        val all = LineScan.Stand.values()
        return Native.stands(language.toByteArray(), bytes.toByteArray()).map { all[it.toInt()] }
    }
}

/** Not all there are: somebody plays on this computer meanwhile. */
private val THREADS = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)

/** What there is for each of [files], after its count; null for one that has none. */
private fun <T> ByteBuffer.all(files: Int, read: ByteBuffer.(Int) -> T): List<T?> = List(files) { getInt().let { if (it < 0) null else read(it) } }

/** With the length before it. */
private fun ByteBuffer.text(): String {
    val length = getInt()
    return String(array(), position(), length, Charsets.UTF_8).also { position(position() + length) }
}

/** The app's own rule for it, from the same library. */
class NativeOrder : WordOrder {
    override fun load(folder: Path) = Library.load(folder)

    override fun right(language: String, english: String, line: String): String? {
        val right = Native.right(language.toByteArray(), english.toByteArray(), line.toByteArray()) ?: return null
        return if (right.isEmpty()) line else String(right)
    }
}

/** The app's own way to draw them, so that they look here as they did where somebody translated them. */
class NativePainter : Painter {
    override val version: String? by lazy {
        try {
            Library.sum()
        } catch (missing: IOException) {
            null
        }
    }

    override fun load(folder: Path) = Library.load(folder)

    override fun draw(language: String, picture: ByteArray, recipe: String, fonts: Path): Drawn {
        val answer = Native.draw(language.toByteArray(), picture, recipe.toByteArray(), fonts.toAbsolutePath().toString().toByteArray())
        if (answer.size > PNG.size && PNG.indices.all { answer[it] == PNG[it] }) return Drawn.Picture(answer)
        val said = String(answer)
        return if (said.startsWith(FONTS)) Drawn.Fonts(said.substring(FONTS.length).split(' ')) else Drawn.Not(said)
    }

    private companion object {
        /** What every PNG begins with. */
        val PNG = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10)
        const val FONTS = "fonts "
    }
}

/** What is in the library; `src/main/rust/src/lib.rs` says what goes over and what comes back. */
internal object Native {
    @JvmStatic
    @Throws(InterruptedException::class)
    external fun texts(jars: ByteArray, threads: Int): ByteArray

    @JvmStatic
    @Throws(InterruptedException::class)
    external fun rows(files: ByteArray, language: ByteArray, threads: Int): ByteArray

    @JvmStatic
    external fun stands(language: ByteArray, rows: ByteArray): ByteArray

    @JvmStatic
    external fun right(language: ByteArray, english: ByteArray, line: ByteArray): ByteArray?

    @JvmStatic
    external fun draw(language: ByteArray, picture: ByteArray, recipe: ByteArray, fonts: ByteArray): ByteArray
}
