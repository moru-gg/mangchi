package gg.moru.mangchi.core

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.TreeMap

/**
 * All there is to read in the installed mods and in what a modpack has besides them. With that anyone can tell how much
 * of it is in the player's language. Finding it takes seconds, so that happens once for each set of mods, while nobody
 * waits for it, and is kept.
 *
 * @property unknown what there is too, though nobody here can say how many lines of it
 */
internal class Tally private constructor(private val parts: Map<String, Found>, val unknown: Set<Purpose>) {
    /**
     * Of one namespace, or of the modpack itself.
     *
     * @property own how many lines are in the language without us
     * @property keys of those that are not and have one, in a language file or in code; with the English of one that has a
     *     new name in this modpack, since that is what we say too until somebody translates it
     * @property pages by their path below `assets` or `data`, with the hashes of the lines there that are not
     * @property texts the hashes of all other lines that are not: more than one where a line is put together from several
     */
    private class Found(
        var own: Int = 0, val keys: MutableMap<String, String> = LinkedHashMap(), val pages: MutableMap<String, List<String>> = LinkedHashMap(),
        val texts: MutableList<String> = ArrayList(),
    ) {
        val open get() = keys.size + pages.values.sumOf { it.size } + texts.size
    }

    /** What the game shows of it with [pack], by namespace. */
    fun parts(pack: Pack, language: String): List<Part> {
        val texts = "assets/${About.ID}/lang/$language.json".let { if (pack.has(it)) pack.lines(it).keys else emptySet() }
        val pages = pack.under("assets/").map { it.removePrefix("assets/") }.mapTo(HashSet()) { Pages.original(it, language) ?: it }
        return parts.map { (name, found) ->
            val lines = "assets/${name.lowercase()}/lang/$language.json".let { if (pack.has(it)) pack.lines(it) else emptyMap() }
            fun isKnown(text: String) = text.split(' ').all { Join.SHOWN + it in texts || "${Join.IN_CODE}$name.$it" in lines }
            val ours = found.keys.count { (key, english) -> lines[key].let { it != null && it != english } || english.isNotEmpty() && Join.SAME + key in lines } +
                found.pages.entries.sumOf { (path, open) ->
                    // Some mods take their pages out of their own jar. Then no page of ours is asked for, but its lines are known.
                    if (path in pages) open.size else if (Pages.isOfOwnKind(path)) open.count(::isKnown) else 0
                } + found.texts.count(::isKnown)
            Part(name, found.own + found.open, ours, found.own, null)
        }
    }

    private fun write(of: String): ByteArray {
        val json = StringBuilder()
        val parts = parts.mapValues { (_, found) -> listOf(found.own, found.keys, found.pages, found.texts) }
        Json.write(mapOf("of" to of, "parts" to parts, "unknown" to unknown.map { it.id }), json)
        return pack(json)
    }

    companion object {
        private const val FILE = "lines.json.gz"

        /** The one that was made for these files; null when there is none. */
        fun here(folder: Folder, places: Places): Tally? = try {
            val root = folder.read(FILE)?.let { Json.read(unpack(it, MOST_IN_ALL)) as Map<*, *> }
            if (root == null || root["of"] != of(places)) null else {
                val parts = (root["parts"] as Map<*, *>).entries.associate { (name, value) ->
                    val (own, keys, pages, texts) = value as List<*>
                    name as String to Found(
                        (own as Long).toInt(), (keys as Map<*, *>).entries.associateTo(LinkedHashMap()) { (key, english) -> key as String to english as String },
                        (pages as Map<*, *>).entries.associateTo(LinkedHashMap()) { (path, open) -> path as String to (open as List<*>).map { it as String } },
                        (texts as List<*>).mapTo(ArrayList()) { it as String },
                    )
                }
                val unknown = root["unknown"] as List<*>
                Tally(parts, Purpose.values().filterTo(HashSet()) { it.id in unknown })
            }
        } catch (damaged: Exception) {
            null
        }

        private fun of(places: Places) = "$BUILD ${places.signature}"

        /**
         * Reads all of it.
         *
         * @param code the texts in the code of the mods; null when nobody has looked for them
         */
        fun find(game: Game, places: Places, language: String, code: Map<String, Map<String, String>>?, folder: Folder): Tally {
            val scan = LineScan.here()?.takeIf { scan ->
                try {
                    scan.load(folder.path)
                    true
                } catch (missing: IOException) {
                    game.log.info("nobody counts the lines of books and menus here: ${missing.message}")
                    false
                }
            }
            val finding = Finding(game.folder, places, language, scan)
            finding.languageFiles(places.keys(game.lines.get()))
            finding.apart()
            finding.quests()
            if (code == null) finding.unknown += Purpose.CODE else finding.code(code)
            finding.others()
            return Tally(finding.parts, finding.unknown).also { folder.write(FILE, it.write(of(places))) }
        }
    }

    private class Finding(private val game: Path, private val places: Places, private val language: String, private val scan: LineScan?) {
        val parts = TreeMap<String, Found>()
        val unknown = HashSet<Purpose>()

        private val installed = places.read()

        /**
         * Pages that somebody else has in the language, by the English ones. Whoever has laid one over a mod has all of it, as a rule.
         * What a mod has itself nobody adds to, unless it is in JSON: what it leaves out there, it means to.
         */
        private val theirs = (installed.laid + installed.pages.filter { !it.endsWith(".json") })
            .mapNotNullTo(HashSet()) { Pages.original(it, language) }

        /** The pages in JSON that mods have themselves, by the English ones. */
        private val inJson by lazy { installed.translated.entries.associate { (path, page) -> Pages.original(path, language) to page } }

        /** Whether a mod's own page takes nothing of ours: many are for an older version of the English one, and stay as they are. */
        private fun isWhole(page: String): Boolean {
            val own = inJson[page] ?: return false
            val english = installed.originals[page] ?: return false
            return Pages.completed(own, english, english) { Join.isIn(language, it) } == null
        }

        private fun part(name: String) = parts.getOrPut(name) { Found() }

        private fun stands(rows: List<LineScan.Row>) =
            scan?.stands(language, rows) ?: rows.map { Join.stand(language, it.english, it.said) }

        /** @param ofGame keys that the game has itself: whatever a pack makes of its English, it says these lines in every language */
        fun languageFiles(ofGame: Set<String>) {
            for ((name, english) in installed.english - About.ID) {
                val own = installed.own[name].orEmpty()
                val renamed = installed.renamed[name].orEmpty()
                val rows = english.filterKeys { it !in ofGame && !isNote(it) }.map { (key, text) -> LineScan.Row(key, text, own[key]) }
                take(name, rows) { row -> part(name).keys[row.key] = if (row.key in renamed) row.english else "" }
            }
        }

        /** `_comment` or `tooltip._comment`, for whoever writes the file. In `item.thorium._230.name` it is a number. */
        private fun isNote(key: String) = NOTE.containsMatchIn(key)

        private fun take(name: String, rows: List<LineScan.Row>, open: (LineScan.Row) -> Unit) {
            for ((row, stand) in rows.zip(stands(rows))) when (stand) {
                LineScan.Stand.WORDLESS -> {}
                LineScan.Stand.OPEN -> open(row)
                LineScan.Stand.THERE -> part(name).own++
            }
        }

        /** Language files that only their mod reads: what it says from the server, or in a book of its own. */
        fun apart() {
            for ((folder, file) in installed.apart) {
                val name = folder.split('/')[1]
                // A mod's server sends its own as a finished text, unless the player has the key as well. One word of those stays as it is.
                val isSent = folder.startsWith("data/")
                val known = installed.english[name].orEmpty()
                val english = file.english.filter { (key, text) -> !isNote(key) && !(isSent && (key in known || !Phrase.isOne(text))) }
                take(name, english.map { (key, text) -> LineScan.Row(key, text, file.own[key]) }) { row -> part(name).texts += SourceHash.hex(row.english) }
            }
            for ((path, english) in installed.originals) {
                if (!Pages.isLanguageFile(path)) continue
                val own = installed.translated[path.replaceAfterLast('/', "$language.json")]?.let(::strings).orEmpty()
                val rows = strings(english).filterKeys { !isNote(it) }.map { (key, text) -> LineScan.Row(key, text, own[key]) }
                val lines = rows.zip(stands(rows)).filter { (_, stand) -> stand != LineScan.Stand.WORDLESS }
                    .map { (row, stand) -> LineScan.Line(SourceHash.hex(row.english), stand == LineScan.Stand.THERE) }
                take(path.substringBefore('/'), LineScan.File("assets/$path", Purpose.BOOKS, lines))
            }
        }

        private fun strings(file: String): Map<String, String> {
            val lines = try {
                Json.readLenient(file) as? Map<*, *>
            } catch (broken: JsonError) {
                null
            }
            return lines.orEmpty().entries.mapNotNull { (key, text) -> if (key is String && text is String) key to text else null }.toMap()
        }

        fun quests() {
            val said = Quests.said(game, language)
            val rows = Quests(game).english.flatMap { (key, line) ->
                val strings = JsonText.strings(line)
                val own = said[key]?.let(JsonText::strings)?.takeIf { it.size == strings.size }
                strings.mapIndexed { i, text -> LineScan.Row(key, text, own?.get(i)) }
            }
            take(Overview.MODPACK, rows) { row -> part(Overview.MODPACK).texts += SourceHash.hex(row.english) }
        }

        fun code(mods: Map<String, Map<String, String>>) {
            for ((name, lines) in mods) take(name, lines.map { (key, text) -> LineScan.Row(key, text, null) }) { row -> part(name).keys[row.key] = "" }
        }

        fun others() {
            val files = places.others()
            if (scan != null) {
                val owners = installed.mods.associate { it.file to it.id }
                val resources = places.resources
                val data = places.data(files)
                val ofMods = HashSet<String>()
                val pages = LinkedHashMap<String, Pair<String, LineScan.File>>()
                for ((file, found) in files.zip(scan.lines(game, files, language))) {
                    for (one in found ?: continue) {
                        val name = if (one.path == file) places.dataName(file) else one.path.takeIf { it.startsWith("data/") }
                        val isRead = when {
                            // The game takes no data from a pack of resources.
                            file in resources && one.purpose == Purpose.DATA -> false
                            // Of files with one name it reads one.
                            name != null -> data[name].let { it == file || it == null && ofMods.add(name) }
                            // What a mod has further down is for another version, or for whoever switches it on.
                            else -> one.path == file || one.path.startsWith("assets/") || "/data/" !in one.path
                        }
                        if (!isRead) continue
                        val owner = owners[file] ?: Overview.MODPACK
                        // One page can lie in two mods, or in one and in a pack over it.
                        val page = if (one.purpose == Purpose.BOOKS) places.page(one.path) else null
                        if (page != null) pages[page] = owner to one else take(owner, one)
                    }
                }
                for ((owner, page) in pages.values) take(owner, page)
            } else {
                if (installed.pages.any { Pages.isEnglish(it) && !Pages.isLanguageFile(it) }) unknown += Purpose.BOOKS
                if (ModpackFiles.menus(game).isNotEmpty()) unknown += Purpose.MENUS
                unknown += Purpose.DATA
            }
            if (files.any { SCRIPT.matches(it) && says(game.resolve(it)) }) unknown += Purpose.SCRIPTS
        }

        private fun take(name: String, file: LineScan.File) {
            val part = part(name)
            val open = file.lines.filter { !it.isThere }
            part.own += file.lines.size - open.size
            // What a book says outside of its pages is known by its words, and so is what a mod reads out of its own jar.
            val page = if (file.purpose == Purpose.BOOKS) places.page(file.path)?.takeIf { it in installed.pages && Pages.hasPlace(it) } else null
            when {
                open.isEmpty() -> {}
                page == null -> open.mapTo(part.texts) { it.hash }
                page in theirs || isWhole(page) -> part.own += open.size
                else -> part.pages[page] = open.map { it.hash }
            }
        }

        private fun says(script: Path) = try {
            Files.size(script) < MOST_FILE && SAYS.containsMatchIn(String(Files.readAllBytes(script), Charsets.UTF_8))
        } catch (gone: IOException) {
            false
        }

        private companion object {
            val NOTE = Regex("^_|\\._(?![0-9])")
            val SCRIPT = Regex("(?:kubejs|kubegroovy)/[a-z]+_scripts/.+\\.(?:js|ts|groovy)|scripts/.+\\.zs")

            /** Gives something a name or a tooltip, or tells somebody something. How often only a parser could tell. */
            val SAYS = Regex(
                "(?:[dD]isplayName|[tT]ooltip|[lL]ore|withName|setHoverName|setCustomName|setItemName|\\btell|sendSystemMessage|setStatusMessage|" +
                    "displayClientMessage|setTitle|setSubtitle|notify)\\s*[(=][^\\n;]{0,80}?[\"'`][^\"'`\\n]*[A-Za-z]{2}",
            )
        }
    }
}
