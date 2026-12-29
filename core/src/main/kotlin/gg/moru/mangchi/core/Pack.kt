package gg.moru.mangchi.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.TreeMap
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * A resource pack as its ZIP, in memory. The game holds the packs it reads open, and Windows lets nobody
 * write a file that is open; this one is replaced while the game runs.
 */
class Pack private constructor(
    internal val zip: ByteArray,
    /** By their path in the ZIP: `assets/create/lang/ko_kr.json`. */
    private val files: TreeMap<String, Place>,
    /** What this one is a part of. */
    private val whole: Pack?,
) {
    private class Place(val at: Int, val size: Int, val sum: Int)

    internal constructor(zip: ByteArray) : this(zip, find(zip), null)

    internal val paths: Collection<String> get() = files.keys

    /**
     * What is left while nobody wants our translations: the English that code needs, what the mods themselves say in files
     * that the game cannot read, and which texts are the modpack's, with a row by which nobody shows what those say.
     */
    internal val bare: Pack by lazy {
        val left = TreeMap<String, Place>()
        for ((path, place) in files) {
            if (path.startsWith(OWN)) left["assets/" + path.substring(OWN.length)] = place
            else if (path == ABOUT || path.endsWith(ENGLISH) || path.startsWith("assets/${About.ID}/lang/")) left[path] = place
        }
        Pack(zip, left, this)
    }

    /** The texts in the mods' code, by mod and key: what [withEnglish] has put in. */
    val english: Map<String, Map<String, String>> by lazy {
        whole?.english ?: files.keys.filter { it.endsWith(ENGLISH) }.flatMap { lines(it).entries }
            .groupBy { modOf(it.key) }.mapValues { (_, lines) -> lines.associate { it.toPair() } }
    }

    /** By names as the game has them, `create:textures/gui/title.png`, and by the path of those it has no name for. */
    internal val pictures: Map<String, List<Recipe>> by lazy {
        val all = HashMap<String, List<Recipe>>()
        fun read(file: String) = Recipe.all(Json.read(open(file).use { it.readBytes() }.toString(Charsets.UTF_8)))
        for (file in under(PICTURES)) {
            for ((path, recipes) in read(file)) all[file.substring(PICTURES.length).removeSuffix(".json") + ":$path"] = recipes
        }
        if (has(PICTURES_IN_FOLDER)) all += read(PICTURES_IN_FOLDER)
        all
    }

    fun has(path: String) = path in files

    /** Paths of all files in a folder and the folders in it. */
    fun under(folder: String): Collection<String> = files.subMap(folder, folder + Char.MAX_VALUE).keys

    /**
     * All that there is a folder below `assets/` for, now or when somebody turns ours on or off. Some of them only we have:
     * a mod whose texts are in its code may have none.
     */
    val namespaces: Set<String> get() = whole?.namespaces ?: (under("assets/") + under(OWN)).mapTo(HashSet()) { it.split('/', limit = 3)[1] }

    fun open(path: String): InputStream {
        val place = files.getValue(path)
        return InflaterInputStream(ByteArrayInputStream(zip, place.at, place.size), Inflater(true))
    }

    /** What is in a file of a language. */
    fun lines(path: String): Map<String, String> {
        val lines = Json.read(open(path).use { it.readBytes() }.toString(Charsets.UTF_8)) as Map<*, *>
        return LinkedHashMap<String, String>().also { for ((key, value) in lines) Rich.lines(key as String, value, it) }
    }

    /** The pages of guide books that are in one of the two only, or not the same in both. */
    internal fun pagesUnlike(other: Pack?): Set<String> {
        val here = pages()
        val there = other?.pages().orEmpty()
        return (here.keys + there.keys).filterTo(HashSet()) { here[it] != there[it] }
    }

    private fun pages() = files.filterKeys { "/lang/" !in it && it.startsWith("assets/") }.mapValues { it.value.sum }

    /** The same with lines in English for each of [mods]. */
    internal fun withEnglish(mods: Map<String, Map<String, String>>): Pack {
        val out = Builder()
        // Until 1.12 a mod may be called InfernalMobs, and no folder with such a name counts.
        val added = mods.mapKeys { (name, _) -> "assets/${name.lowercase()}$ENGLISH" }
        for (path in files.keys) if (path !in added) out.add(path, open(path).use { it.readBytes() })
        for ((path, lines) in added) out.add(path, lines)
        return out.build()
    }

    internal companion object {
        private const val PICTURES = "pictures/"
        const val PICTURES_IN_FOLDER = "pictures.json"

        /** What it says about itself. */
        const val ABOUT = "pack.mcmeta"

        /** Has the files as [bare] has them. The game looks for nothing there either. */
        const val OWN = "own/"

        /** Has the row that says that ours are not shown. */
        const val OFF = "${About.ID}-off"
        private const val ENGLISH = "/lang/en_us.json"

        private fun find(zip: ByteArray): TreeMap<String, Place> {
            val files = TreeMap<String, Place>()
            val bytes = ByteBuffer.wrap(zip).order(ByteOrder.LITTLE_ENDIAN)
            // Ours alone, so there is no comment behind the directory's end.
            val end = zip.size - 22
            if (end < 0 || bytes.getInt(end) != 0x06054b50) throw IOException("not a pack of ours")
            var at = bytes.getInt(end + 16)
            repeat(bytes.getShort(end + 10).toInt() and 0xffff) {
                val packed = bytes.getInt(at + 20)
                val name = bytes.getShort(at + 28).toInt()
                val path = String(zip, at + 46, name, Charsets.UTF_8)
                val file = bytes.getInt(at + 42)
                val data = file + 30 + bytes.getShort(file + 26) + bytes.getShort(file + 28)
                files[path] = Place(data, packed, bytes.getInt(at + 16))
                at += 46 + name + bytes.getShort(at + 30) + bytes.getShort(at + 32)
            }
            return files
        }

        /** Whose code a text is in, by its key: `moru.<mod>.<hash>`. */
        fun modOf(key: String) = key.substringAfter('.').substringBeforeLast('.')

        /** The file with how the pictures of a namespace are drawn. The game looks for nothing there. */
        fun pictures(namespace: String) = "$PICTURES$namespace.json"
    }

    internal class Builder {
        private val bytes = ByteArrayOutputStream()
        private val zip = ZipOutputStream(bytes)
        private var count = 0

        /** No modpack has as many files as a ZIP can count; whatever comes after is left out. */
        fun add(path: String, bytes: ByteArray) {
            if (count == MOST_FILES) return
            count++
            // Without a time of now, the same texts make the same pack.
            zip.putNextEntry(ZipEntry(path).apply { time = LONG_AGO })
            zip.write(bytes)
            zip.closeEntry()
        }

        fun add(path: String, text: String) = add(path, text.toByteArray())

        fun add(path: String, lines: Map<String, *>) {
            val json = StringBuilder()
            Json.write(lines, json)
            add(path, json.toString())
        }

        fun build(): Pack {
            zip.close()
            return Pack(bytes.toByteArray())
        }

        private companion object {
            const val LONG_AGO = 1_000_000_000_000L
            const val MOST_FILES = 65_000
        }
    }
}
