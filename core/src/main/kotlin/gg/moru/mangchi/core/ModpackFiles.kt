package gg.moru.mangchi.core

import java.io.IOException
import java.nio.file.DirectoryIteratorException
import java.nio.file.Files
import java.nio.file.Path
import java.util.TreeMap

/**
 * What a modpack has written into files of its own, for translations somebody made in these files by hand. They say
 * nothing about the English they are for, so that is read here at the same place. The files stay as they are.
 */
internal class ModpackFiles(private val game: Path) {
    private val folders = HashMap<Path, Map<String, Path>>()

    /** @param translations by the path of a file, in small letters, and by the place in it */
    fun byHash(translations: Map<String, Map<String, String>>): Map<String, String> {
        val found = HashMap<String, String>()
        for ((path, texts) in translations) {
            val kind = kind(path) ?: continue
            val file = find(path)?.let(::read) ?: continue
            for ((english, said) in kind(file, texts)) {
                if (said.isNotBlank() && said != english && english.any(Char::isLetter)) found.putIfAbsent(SourceHash.hex(english), said)
            }
        }
        return found
    }

    private fun find(path: String): Path? {
        var at = game
        for (name in path.split('/')) at = folders.getOrPut(at) { list(at) }[name] ?: return null
        return at
    }

    companion object {
        private const val LAYOUTS = "config/fancymenu/customization/"
        /** Texts in files, of which a menu shows one by chance. */
        private const val MENU_FILES = "config/fancymenu/assets/"
        /** KubeGroovy is KubeJS for another language, and has everything in the same places. */
        private val SCRIPT = Regex("(?:kubejs/[a-z]+_scripts/.+\\.js|kubegroovy/[a-z]+_scripts/.+\\.groovy)")
        private val JSON = Regex("(?:config|kube(?:js|groovy)/data|global_packs|datapacks|openloader)/.+\\.json5?")
        /** The yellow lines on the title. */
        private val SPLASHES = Regex("(?:config/openloader|kubejs|kubegroovy|global_packs|openloader|resourcepacks)/(?:.+/)?assets/minecraft/texts/splashes\\.txt")

        /** What of the English in a file is shown by itself, with what it becomes. */
        private fun kind(path: String): ((String, Map<String, String>) -> List<Pair<String, String>>)? = when {
            path.startsWith(LAYOUTS) && path.endsWith(".txt") -> { file, texts -> ofMenu(layout(file), texts) }
            path.startsWith(MENU_FILES) && path.endsWith(".txt") -> { file, texts -> ofMenu(lines(file), texts) }
            SPLASHES.matches(path) -> { file, texts -> both(lines(file), texts) }
            SCRIPT.matches(path) -> ScriptLine::pairs
            JSON.matches(path) -> { file, texts -> both(json(file), texts) }
            else -> null
        }

        /** By `<instance_identifier>.<property>`, and by `custom_menu_title`. */
        private fun layout(file: String): Map<String, String> {
            val texts = HashMap<String, String>()
            val section = HashMap<String, String>()
            var depth = 0
            for (line in file.lineSequence()) {
                val said = line.trim()
                val end = line.indexOf('=')
                when {
                    end < 0 && said.endsWith("{") -> if (depth++ == 0) section.clear()
                    said.startsWith("}") -> if (--depth == 0) {
                        section["custom_menu_title"]?.let { texts["custom_menu_title"] = it }
                        section["instance_identifier"]?.let { id -> for ((name, text) in section) texts["$id.$name"] = text }
                    }
                    depth == 1 && end > 0 -> section[line.substring(0, end).trim()] = line.substring(end + 1).removePrefix(" ")
                }
            }
            return texts
        }

        /** By `<number>/<how many there are>`, without the empty ones. */
        private fun lines(file: String): Map<String, String> {
            val lines = file.lines().filter { it.isNotBlank() }
            return lines.withIndex().associate { (number, line) -> "$number/${lines.size}" to line }
        }

        /**
         * By the names on the way, with dots between them; in a list by `<number>/<how many there are>`. The quests of
         * Better Questing have a place by their own number too, `#17`: where one stands says nothing in another version.
         */
        private fun json(file: String): Map<String, String> {
            val texts = HashMap<String, String>()
            fun take(way: String, value: Any?) {
                when (value) {
                    is String -> texts[way.removePrefix(".")] = value
                    is Map<*, *> -> for ((name, inner) in value) {
                        take("$way.$name", inner)
                        val number = (inner as? Map<*, *>)?.let { it["questID:3"] ?: it["lineID:3"] }
                        if (number != null) take("$way.#$number", inner)
                    }
                    is List<*> -> value.forEachIndexed { number, inner -> take("$way.$number/${value.size}", inner) }
                }
            }
            try {
                take("", Json.readLenient(file))
            } catch (broken: JsonError) {
                return emptyMap()
            }
            return texts
        }

        private fun both(here: Map<String, String>, texts: Map<String, String>) =
            texts.mapNotNull { (place, said) -> here[place]?.let { it to said } }

        private fun ofMenu(here: Map<String, String>, texts: Map<String, String>) = both(here, texts).flatMap { (english, said) ->
            val from = JsonText.strings(english)
            val to = JsonText.strings(said)
            if (from.size != to.size) emptyList()
            else from.zip(to).filter { (text, other) -> MenuText.isLike(text, other) }
                .map { (text, other) -> MenuText.lines(text) to MenuText.lines(other) }
        }

        /** All that stands in the files of the menus, as it is looked for when one is shown: whole, and by its sentences. */
        fun menuTexts(game: Path): Set<String> {
            val texts = LinkedHashSet<String>()
            val layouts = game.resolve(LAYOUTS)
            for (file in menus(game)) {
                val said = read(file)?.let { if (file.startsWith(layouts)) layout(it) else lines(it) } ?: continue
                for (text in said.values.flatMap(JsonText::strings)) {
                    texts += MenuText.lines(text)
                    MenuText.translatedMarkdown(text) { sentence -> sentence.also { texts += it } }
                }
            }
            return texts
        }

        /** The files of the menus. */
        fun menus(game: Path): List<Path> = listOf(LAYOUTS, MENU_FILES).flatMap { folder -> texts(game.resolve(folder), 0) }

        private fun texts(folder: Path, depth: Int): List<Path> = list(folder).toSortedMap().values.flatMap { file ->
            when {
                Files.isDirectory(file) -> if (depth < DEEPEST) texts(file, depth + 1) else emptyList()
                file.toString().endsWith(".txt", ignoreCase = true) -> listOf(file)
                else -> emptyList()
            }
        }

        private const val DEEPEST = 8

        /** What is in a folder by its name in small letters, as the site has it. */
        private fun list(folder: Path): Map<String, Path> = try {
            Files.newDirectoryStream(folder).use { files -> files.associateBy { it.fileName.toString().lowercase() } }
        } catch (missing: IOException) {
            emptyMap()
        } catch (locked: DirectoryIteratorException) {
            emptyMap()
        }

        private fun read(file: Path): String? = try {
            if (Files.size(file) > MOST_FILE) null else String(Files.readAllBytes(file), Charsets.UTF_8).removePrefix("\uFEFF")
        } catch (gone: IOException) {
            null
        }
    }
}

/** A line of a script: what stands around the strings in it, and the strings as they are written there. */
private class ScriptLine(val around: String, val strings: List<String>) {
    /** A string may be an id as well as a text. One that is no other language is the same in the English line. */
    private fun fits(english: ScriptLine) =
        around == english.around && strings.zip(english.strings).all { (said, text) -> said == text || isTranslated(said) }

    companion object {
        /**
         * [texts] by `<number>/<how many lines there are>`. In a file as long as this one a line is where it was. In
         * another it is one with the same around it, and where there are more of these, they are in the same order.
         */
        fun pairs(file: String, texts: Map<String, String>): List<Pair<String, String>> {
            val here = file.lines().map(::read)
            val byAround = here.filterNotNull().groupBy { it.around }
            val same = ArrayList<Pair<ScriptLine, ScriptLine>>()
            for ((length, lines) in texts.entries.groupBy({ (place, _) -> place.substringAfter('/') }) { (place, text) -> place to read(text) }) {
                val moved = TreeMap<Int, ScriptLine>()
                for ((place, line) in lines) {
                    val number = place.substringBefore('/').toIntOrNull()
                    if (number == null || line == null) continue
                    val english = if (length == here.size.toString()) here.getOrNull(number) else null
                    if (english != null && line.fits(english)) same += english to line else moved[number] = line
                }
                for (alike in moved.values.groupBy { line -> line.around to line.strings.map { if (isTranslated(it)) null else it } }.values) {
                    val english = byAround[alike[0].around].orEmpty().filter(alike[0]::fits)
                    if (english.size == alike.size) same += english.zip(alike)
                }
            }
            return same.flatMap { (english, line) -> english.strings.zip(line.strings) }
                .filter { (text, said) -> text != said && "\${" !in text && "\${" !in said }
                .map { (text, said) -> plain(text) to plain(said) }
        }

        /** Ids have none of these letters, and most translations some. */
        private fun isTranslated(text: String) = text.any { it > '\u007F' && it.isLetter() }

        /** Null for a line without a string or with only the start of one. */
        private fun read(written: String): ScriptLine? {
            val line = written.trim()
            val around = StringBuilder()
            val strings = ArrayList<String>()
            var at = 0
            while (at < line.length) {
                val quote = line[at]
                if (line.startsWith("//", at)) break
                around.append(quote)
                at++
                if (quote != '\'' && quote != '"' && quote != '`') continue
                val from = at
                while (at < line.length && line[at] != quote) at += if (line[at] == '\\') 2 else 1
                if (at >= line.length) return null
                strings += line.substring(from, at++)
            }
            return if (strings.isEmpty()) null else ScriptLine(around.trim().toString(), strings)
        }

        private val ESCAPE = Regex("\\\\(?:u\\{([0-9a-fA-F]{1,5})}|u([0-9a-fA-F]{4})|x([0-9a-fA-F]{2})|(.))")

        private fun plain(text: String) = ESCAPE.replace(text) { escape ->
            val letter = escape.groupValues[4]
            when (letter) {
                "" -> String(Character.toChars(escape.groupValues.first { it.isNotEmpty() && it[0] != '\\' }.toInt(16)))
                "n" -> "\n"
                "t" -> "\t"
                else -> letter
            }
        }
    }
}
