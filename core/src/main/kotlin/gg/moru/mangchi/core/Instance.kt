package gg.moru.mangchi.core

import java.io.IOException
import java.io.Reader
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.Path

/**
 * What the player knows this game by: the name and the picture it has in his launcher. Some launchers write
 * them into the game folder or beside it; a modpack often brings a picture for the window.
 */
class Instance(private val game: Path) {
    /** CurseForge's file is as long as the mods are many, and what is wanted stands outside of all lists. */
    private val curseForge by lazy {
        read("minecraftinstance.json") { file -> outermost(Files.newBufferedReader(file), setOf("name", "profileImagePath")) }.orEmpty()
    }

    /** Prism and MultiMC have the game folder in the instance's, and a file about that beside it. */
    private val prism by lazy {
        read("../instance.cfg") { file ->
            Files.readAllLines(file).filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=').trim() }
        }.orEmpty()
    }

    val name: String? by lazy { (curseForge["name"] ?: prism["name"])?.takeIf { it.isNotBlank() } }

    /** A PNG or JPEG file, the largest first. */
    val picture: Path? by lazy {
        val icon = prism["iconKey"].orEmpty()
        (listOf("icon.png", "instance.png", curseForge["profileImagePath"]) +
            listOf("png", "jpg").map { "../../../icons/$icon.$it" } + windowIcon())
            .firstNotNullOfOrNull { path -> path?.let(::file) }
    }

    /** FancyMenu's, which begins at the game folder. */
    private fun windowIcon(): String? = read("config/fancymenu/options.txt") { file ->
        val options = Files.readAllLines(file).mapNotNull { FANCY.matchEntire(it.trim())?.destructured }.associate { (name, value) -> name to value }
        options["custom_window_icon_32"]?.takeIf { options["show_custom_window_icon"] == "true" }?.trimStart('/')
    }

    private fun file(path: String): Path? = try {
        game.resolve(path).takeIf { Files.isRegularFile(it) }
    } catch (strange: InvalidPathException) {
        null
    }

    private fun <T> read(path: String, read: (Path) -> T): T? = try {
        file(path)?.let(read)
    } catch (unreadable: IOException) {
        null
    }

    internal companion object {
        private val FANCY = Regex("[A-Z]:(\\w+) = '(.*)';")

        /** The texts that [names] have in the outermost braces. */
        fun outermost(json: Reader, names: Set<String>): Map<String, String> = json.use {
            val found = HashMap<String, String>()
            var depth = 0
            var name: String? = null
            var last: String? = null
            while (found.size < names.size) {
                when (val next = it.read()) {
                    -1 -> break
                    '"'.code -> {
                        val text = string(it)
                        if (depth == 1) {
                            if (name == null) last = text else if (name in names) found[name] = text
                        }
                    }
                    ':'.code -> if (depth == 1) name = last
                    ','.code -> if (depth == 1) name = null
                    '{'.code, '['.code -> depth++
                    '}'.code, ']'.code -> depth--
                    else -> if (next == 0) break
                }
            }
            found
        }

        private fun string(json: Reader): String {
            val text = StringBuilder()
            while (true) {
                when (val next = json.read()) {
                    -1, '"'.code -> return text.toString()
                    '\\'.code -> when (val escaped = json.read()) {
                        'u'.code -> text.append(CharArray(4) { json.read().toChar() }.concatToString().toIntOrNull(16)?.toChar() ?: '?')
                        'n'.code -> text.append('\n')
                        else -> text.append(escaped.toChar())
                    }
                    else -> text.append(next.toChar())
                }
            }
        }
    }
}
