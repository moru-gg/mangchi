package gg.moru.mangchi.core

import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale

/**
 * The game's `options.txt`, which we only read, and before the game does. Mods that put a modpack's defaults
 * in place do so as long as there is no such file, so there must not be one from us.
 */
internal object Options {
    private const val NAME = "options.txt"
    private const val LANGUAGE = "lang:"
    private const val RESOURCE_PACKS = "resourcePacks:"

    /** The file itself, then where YOSBR, Default Options and Configured Defaults have the one to begin with. */
    private val PLACES = listOf(NAME, "config/yosbr/$NAME", "config/defaultoptions/$NAME", "configureddefaults/$NAME")

    /** The language the game will most likely start in; null when no file says. */
    fun language(game: Path): String? = said(LANGUAGE, game)

    /** The files and folders in `resourcepacks` that are switched on, the later over the earlier. */
    fun resourcePacks(game: Path): List<String> = try {
        (said(RESOURCE_PACKS, game)?.let(Json::read) as? List<*>).orEmpty().mapNotNull { (it as? String)?.removePrefix("file/") }
    } catch (broken: JsonError) {
        emptyList()
    }

    private fun said(what: String, game: Path): String? {
        val file = PLACES.map { game.resolve(it) }.firstOrNull { Files.isRegularFile(it) } ?: return null
        val lines = String(Files.readAllBytes(file), Charsets.UTF_8).lineSequence()
        // The game takes the last one too.
        return lines.lastOrNull { it.startsWith(what) }?.substring(what.length)?.trim()?.ifEmpty { null }
    }

    /** The game's language for that of the computer; null when it is none of those we switch to. */
    fun ofComputer(): String? {
        val said = listOf("user.language", "user.language.display", "user.language.format").mapNotNull(System::getProperty)
        val languages = said + Locale.getDefault().language
        return SWITCHES.entries.firstOrNull { it.key in languages }?.value
    }

    private val SWITCHES = mapOf("ko" to "ko_kr")
}
