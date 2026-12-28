package gg.moru.mangchi.core

import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.IOException
import java.io.UncheckedIOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.TreeMap
import java.util.zip.GZIPInputStream

/**
 * The quests of FTB Quests in a game folder. Theirs is a modpack's own text, in files that are the modpack's
 * too and that a launcher replaces with every update; so these are only read.
 *
 * @property ids of chapters and quests, by which a modpack is recognized; also of those that only their texts are left of
 * @property english from the key of a line, as translations have it, to the line
 * @property pictures names of those they show
 */
internal class Quests private constructor() {
    val ids = HashSet<String>()
    val english = LinkedHashMap<String, String>()
    val pictures = HashSet<String>()

    /** Those of [english] that are a list, with the empty lines, pictures and new pages between them. */
    private val lists = HashMap<String, List<String>>()

    constructor(game: Path) : this() {
        val book = game.resolve(BOOK)
        for (file in files(game)) {
            if (!file.startsWith(book)) {
                old(file)
                continue
            }
            val root = root(file) ?: continue
            val place = book.relativize(file).getName(0).toString().substringBefore('.')
            if (place == "lang") root.forEach { (key, value) -> told(key as String, value) } else thing(KINDS[place], root)
        }
    }

    private fun root(file: Path): Map<*, *>? {
        val text = read(file) ?: return null
        pictures(text)
        return try {
            (if (file.toString().endsWith(JSON5)) Json.readJson5(text) else Snbt(text).read()) as? Map<*, *>
        } catch (broken: Exception) {
            // FTB Quests has nothing of this file either, and says so.
            null
        }
    }

    /** `image: "atm:textures/questpics/title.png"`, and `{image:atm:textures/questpics/title.png width:100}` in a text. */
    private fun pictures(text: String) {
        var end = text.indexOf(PNG)
        while (end >= 0) {
            var start = end
            while (start > 0 && text[start - 1].let { it in 'a'..'z' || it in '0'..'9' || it in "_./:-" }) start--
            val name = text.substring(start, end).split(':').takeLast(2)
            if (name.size == 2) pictures += name.joinToString(":") + PNG
            end = text.indexOf(PNG, end + 1)
        }
    }

    /**
     * Whoever takes chapters out of a modpack leaves their texts here. A translation of that has them too, and they are what
     * tells it from the modpack it was made from.
     */
    private fun told(key: String, value: Any?) {
        if (key.startsWith("chapter.") || key.startsWith("quest.")) ids += key.substringAfter('.').substringBefore('.')
        lines(key, value)
    }

    /** From 1.21 on the texts are in files for each language, by keys. Those in other files get the same keys. */
    private fun thing(kind: String?, of: Map<*, *>) {
        val id = if (kind == "file") THE_FILE else of["id"]
        val isKnown = kind != null && id is String
        if (isKnown) {
            if (kind == "chapter" || kind == "quest") ids += id
            lines("$kind.$id.title", of["title"])
            lines("$kind.$id.${kind}_subtitle", of["subtitle"])
            lines("$kind.$id.${kind}_desc", of["description"])
        }
        for ((name, value) in of) {
            val inner = KINDS[name]
            when {
                inner != null && value is List<*> -> for (part in value) if (part is Map<*, *>) thing(inner, part)
                !isKnown || name !in OWN -> loose(name as String, value)
            }
        }
    }

    /** What an item is called, and what else says something: it has no key, so that only its words can tell what it is. */
    private fun loose(name: String, value: Any?) {
        when {
            value is Map<*, *> -> for ((inner, of) in value) loose(inner as String, of)
            name in SAYING -> lines("#${english.size}.$name", value)
            value is List<*> -> for (part in value) if (part is Map<*, *>) loose(name, part)
        }
    }

    /**
     * Until 1.12 a quest is a file of its own, in the folder of its chapter and named by its id. What stands there as the
     * description is the subtitle.
     */
    private fun old(file: Path) {
        val of = try {
            val bytes = Files.readAllBytes(file)
            (if (file.toString().endsWith(NBT)) Nbt.read(bytes) else Snbt(String(bytes, Charsets.UTF_8), hasBreaks = true).read()) as? Map<*, *> ?: return
        } catch (broken: Exception) {
            return
        }
        val name = file.fileName.toString().substringBeforeLast('.')
        val folder = file.parent.fileName.toString()
        when {
            name == "chapter" -> {
                ids += folder
                lines("chapter.$folder.title", of["title"])
                lines("chapter.$folder.chapter_subtitle", of["description"])
            }
            folder == "reward_tables" -> lines("reward_table.$name.title", of["title"])
            else -> {
                ids += name
                lines("quest.$name.title", of["title"])
                lines("quest.$name.quest_subtitle", of["description"])
                lines("quest.$name.quest_desc", of["text"])
                for (kind in listOf("task", "reward")) {
                    for (part in of[kind + "s"] as? List<*> ?: continue) {
                        val uid = (part as? Map<*, *>)?.get("uid") ?: continue
                        lines("$kind.${if (uid is Long) "%08x".format(uid.toInt()) else uid}.title", part["title"])
                    }
                }
            }
        }
    }

    private fun lines(key: String, value: Any?, isText: (String) -> Boolean = ::isText) {
        when (value) {
            is String -> if (JsonText.strings(value).any(isText)) english[key] = value
            is List<*> -> {
                lists[key] = value.filterIsInstance<String>()
                value.forEachIndexed { index, line -> lines("$key.$index", line, isText) }
            }
        }
    }

    /**
     * What a player reads of them, as each text is looked for when it is shown.
     *
     * @param isShown whether there is a translation of a text; that of a whole description stands before those of its lines
     */
    fun texts(isShown: (String) -> Boolean): Set<String> {
        val whole = lists.mapValues { (_, lines) -> lines.joinToString("\n") }.filterValues { '\n' in it && isShown(it) }
        val texts = LinkedHashSet(whole.values)
        for ((key, line) in english) if (!isLine(key) || list(key) !in whole) JsonText.strings(line).filterTo(texts, ::isText)
        return texts
    }

    /**
     * Translations by the hash of what they are for. Most say it themselves, and go in whatever the quests here
     * say: a server may have others. Those from before that was kept are for the line that has their key.
     */
    fun byHash(rows: Map<String, List<Row>>): Map<String, String> {
        val found = HashMap<String, String>()
        for ((key, translations) in rows) {
            for (row in translations) {
                found.putIfAbsent(row.source ?: continue, row.text)
                for ((line, text) in parts(key, row)) if (isText(line)) found.putIfAbsent(SourceHash.hex(line), text)
            }
        }
        // With paragraphs at other places than here, it is a translation of what a description said before.
        val changed = HashSet<String>()
        for (key in english.keys) if (isLine(key) && key !in rows) changed += list(key)
        for ((key, translations) in rows) {
            if (isLine(key) && key !in english && translations.any { it.source == null }) changed += list(key)
        }
        for ((key, line) in english) {
            val row = rows[key]?.firstOrNull { it.source == null }
            if (row == null || isLine(key) && list(key) in changed) continue
            val from = JsonText.strings(line)
            val to = JsonText.strings(row.text)
            if (from.size == to.size) for (i in from.indices) found.putIfAbsent(SourceHash.hex(from[i]), to[i])
        }
        val byList = rows.keys.filter { isLine(it) && list(it) in changed }.groupBy(::list)
        for ((list, keys) in byList) {
            val whole = lists[list]?.joinToString("\n")?.takeIf(::isText) ?: continue
            rewritten(whole, keys.associateWith(rows::getValue))?.let { found.putIfAbsent(SourceHash.hex(whole), it) }
        }
        return found
    }

    /**
     * Whoever translates by hand makes paragraphs of their own, and then the description is one text. That it is
     * about what stands here the numbers in it have to tell.
     *
     * @return its lines, or null where nobody can tell what belongs where: between pictures and pages, and in JSON
     */
    private fun rewritten(whole: String, rows: Map<String, List<Row>>): String? {
        val lines = TreeMap<Int, String>()
        for ((key, translations) in rows) {
            val row = translations.firstOrNull()?.takeIf { it.source == null } ?: return null
            lines[key.substringAfterLast('.').toIntOrNull() ?: return null] = row.text
        }
        if (lines.lastKey() > MOST_LINES) return null
        val translation = (lines.firstKey()..lines.lastKey()).joinToString("\n") { lines[it].orEmpty() }
        val isPlain = (whole.lineSequence() + translation.lineSequence()).none { it.trimStart().firstOrNull() in SPECIAL }
        return translation.takeIf { isPlain && numbers(whole) == numbers(translation) }
    }

    /** A sentence that goes over several lines stands at the first of them, with the hash of them all. */
    private fun parts(key: String, row: Row): List<Pair<String, String>> {
        if ('\n' !in row.text) return emptyList()
        val first = key.substringAfterLast('.').toIntOrNull() ?: return emptyList()
        val texts = row.text.split('\n')
        val lines = texts.indices.map { english["${list(key)}.${first + it}"].orEmpty() }
        return if (SourceHash.hex(lines.joinToString("\n")) == row.source) lines.zip(texts) else emptyList()
    }

    private fun isLine(key: String) = key.lastOrNull()?.isDigit() == true

    private fun list(key: String) = key.substringBeforeLast('.')

    companion object {
        private const val BOOK = "config/ftbquests/quests"
        private const val OLD_BOOKS = "config/ftbquests"
        private const val THE_FILE = "0000000000000001"

        /** What keys call the things in a file, or in a list. */
        private val KINDS = mapOf(
            "data" to "file", "chapters" to "chapter", "reward_tables" to "reward_table",
            "chapter_groups" to "chapter_group", "quests" to "quest", "quest_links" to "quest_link",
            "images" to "image", "tasks" to "task", "rewards" to "reward",
        )

        /** What a thing says itself, and whatever else says something somewhere in it. */
        private val OWN = setOf("title", "subtitle", "description")
        private val SAYING = OWN + setOf("name", "text", "Name", "Lore", "hover", "lock_message")

        /** `{@pagebreak}`, `{image:…}`, `{the.key.of.a.line}`, and `&a`. */
        private val NO_TEXT = Regex("\\{[^{}]*\\}|[&\u00A7](?:#[0-9a-fA-F]{6}|.)")
        private val WORD = Regex("\\p{L}{2}")

        private fun isText(text: String) = WORD.containsMatchIn(NO_TEXT.replace(text, ""))

        private val NUMBER = Regex("[0-9]+(?:[.,][0-9]+)*")
        private val SPECIAL = setOf('{', '[')
        private const val MOST_LINES = 1000

        private fun numbers(text: String) = NUMBER.findAll(NO_TEXT.replace(text, "")).map { it.value }.sorted().toList()

        /** What they are written in since 26.1, and before that. */
        private const val JSON5 = ".json5"
        private const val SNBT = ".snbt"
        private const val NBT = ".nbt"
        private const val PNG = ".png"

        private val FALLBACK = Regex("\\bfallback_locale: \"(\\w+)\"")

        /** What the modpack says in [language] itself, by the keys of [english]. Until 1.20 it can't, but by writing it into the quests. */
        fun said(game: Path, language: String): Map<String, String> {
            val book = game.resolve(BOOK)
            val end = end(book)
            val said = Quests()
            for (file in listOf("lang/$language$end", "lang/$language").flatMap { under(book.resolve(it), end) }) {
                // A word can be one letter: "Hands" is "손".
                said.root(file)?.forEach { (key, value) -> said.lines(key as String, value) { true } }
            }
            return said.english
        }

        private fun end(book: Path) = if (Files.exists(book.resolve("data$JSON5"))) JSON5 else SNBT

        /** All that have a text the book shows to somebody whose language it does not have. */
        fun files(game: Path): List<Path> {
            val book = game.resolve(BOOK)
            val end = end(book)
            val language = read(book.resolve("data$end"))?.let(FALLBACK::find)?.groupValues?.get(1) ?: "en_us"
            return listOf(
                "data$end", "chapter_groups$end", "chapters", "reward_tables", "lang/$language$end", "lang/$language",
            ).flatMap { under(book.resolve(it), end) } + oldFiles(game)
        }

        /** Of every mode a modpack has, since each has quests of its own. */
        private fun oldFiles(game: Path): List<Path> = try {
            Files.newDirectoryStream(game.resolve(OLD_BOOKS)).use { it.sorted() }.filter { it.fileName.toString() != "quests" }
                .flatMap { book -> listOf("chapters", "reward_tables").flatMap { under(book.resolve(it), SNBT) + under(book.resolve(it), NBT) } }
                .filter { it.fileName.toString().substringBefore('.') != "index" }
        } catch (missing: IOException) {
            emptyList()
        }

        /** From 1.21 on some modpacks have a folder for a language, with a file for each chapter. */
        private fun under(place: Path, end: String): List<Path> = try {
            Files.walk(place).use { files ->
                files.iterator().asSequence().filter { it.toString().endsWith(end) && Files.isRegularFile(it) }.sorted().toList()
            }
        } catch (missing: IOException) {
            emptyList()
        } catch (locked: UncheckedIOException) {
            emptyList()
        }

        private fun read(file: Path) = try {
            String(Files.readAllBytes(file), Charsets.UTF_8)
        } catch (missing: IOException) {
            null
        }
    }
}

/** Reads what the game writes in binary. Of numbers only the whole ones; the others are null. */
private class Nbt private constructor(private val from: DataInputStream) {
    private fun value(kind: Int, depth: Int): Any? {
        require(depth < DEEPEST)
        return when (kind) {
            1 -> from.readByte().toLong()
            2 -> from.readShort().toLong()
            3 -> from.readInt().toLong()
            4 -> from.readLong()
            5 -> skip(4)
            6 -> skip(8)
            7 -> skip(from.readInt())
            8 -> from.readUTF()
            9 -> {
                val inner = from.readByte().toInt()
                val count = from.readInt()
                require(inner != END || count <= 0)
                ArrayList<Any?>().also { things -> repeat(count) { things += value(inner, depth + 1) } }
            }
            10 -> {
                val things = LinkedHashMap<String, Any?>()
                while (true) {
                    val inner = from.readByte().toInt()
                    if (inner == END) return things
                    things[from.readUTF()] = value(inner, depth + 1)
                }
                things
            }
            11 -> skip(4 * from.readInt())
            12 -> skip(8 * from.readInt())
            else -> throw IOException("no such thing as $kind")
        }
    }

    private fun skip(count: Int): Any? {
        repeat(count) { from.readByte() }
        return null
    }

    companion object {
        private const val END = 0
        private const val DEEPEST = 64
        private const val PACKED = 0x1f8b

        fun read(bytes: ByteArray): Any? {
            val isPacked = bytes.size > 2 && (bytes[0].toInt() and 0xff shl 8 or (bytes[1].toInt() and 0xff)) == PACKED
            val plain = ByteArrayInputStream(bytes).let { if (isPacked) GZIPInputStream(it) else it }
            return DataInputStream(plain.buffered()).use { from ->
                val kind = from.readByte().toInt()
                from.readUTF()
                Nbt(from).value(kind, 0)
            }
        }
    }
}

/**
 * Reads SNBT as FTB Library does: a comma is a blank, a comment is a line of its own, and an escape it does not
 * know is nothing at all. Of numbers only the plain ones; nobody here asks for the others.
 *
 * @param hasBreaks whether a text may go on in the next line, as until 1.12
 */
private class Snbt(private val text: String, private val hasBreaks: Boolean = false) {
    private var at = 0

    fun read() = value(next(), 0)

    private fun value(first: Char, depth: Int): Any? {
        require(depth < DEEPEST)
        when (first) {
            '{' -> {
                val things = LinkedHashMap<String, Any?>()
                while (true) {
                    val start = next()
                    if (start == '}') return things
                    val name = if (start == '"' || start == '\'') string(start) else word()
                    require(next().let { it == ':' || it == '=' })
                    things[name] = value(next(), depth + 1)
                }
            }
            '[' -> {
                val things = ArrayList<Any?>()
                while (true) {
                    val start = next()
                    if (start == ']') return things
                    things += value(start, depth + 1)
                }
            }
            '"', '\'' -> return string(first)
            else -> return word().let { if (it[0].isLetter()) it else it.toLongOrNull() }
        }
    }

    /** The end of the text is an error wherever it comes. */
    private fun next(): Char {
        while (true) {
            val next = text[at++]
            if (next > ' ' && next != ',' && next != ';') {
                if (!isComment(next)) return next
                at = text.indexOf('\n', at).also { require(it >= 0) }
            }
        }
    }

    private fun isComment(first: Char): Boolean {
        if (first != '#' && !(first == '/' && text[at] == '/')) return false
        var before = at - 2
        while (before >= 0 && text[before] <= ' ' && text[before] != '\n') before--
        return before < 0 || text[before] == '\n'
    }

    private fun word(): String {
        val from = at - 1
        while (text[at].let { it.isLetterOrDigit() || it in "._-+\u221E" }) at++
        return text.substring(from, at)
    }

    private fun string(quote: Char): String {
        val from = at
        while (text[at] != quote) {
            if (text[at] == '\\') return escaped(quote, StringBuilder(text.substring(from, at)))
            require(text[at++] != '\n' || hasBreaks)
        }
        return text.substring(from, at++)
    }

    private fun escaped(quote: Char, out: StringBuilder): String {
        while (true) {
            var next = text[at++]
            if (next == quote) return out.toString()
            val isEscape = next == '\\'
            if (isEscape) next = text[at++]
            require(next != '\n' || hasBreaks)
            if (isEscape) ESCAPES.indexOf(next).let { if (it >= 0) out.append(MEANT[it]) } else out.append(next)
        }
    }

    private companion object {
        const val DEEPEST = 64
        const val ESCAPES = "\"\\ntrbf"
        const val MEANT = "\"\\\n\t\r\b\u000C"
    }
}
