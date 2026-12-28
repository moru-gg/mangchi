package gg.moru.mangchi.core

import java.io.IOException
import java.nio.file.Path
import java.util.ServiceLoader

/** What somebody has a line before him for. */
enum class Purpose(internal val id: String) {
    /** In the language files of mods: names, buttons and messages. */
    LANGUAGE("language"),

    /** Written in the code of mods. */
    CODE("code"),
    QUESTS("quests"),
    BOOKS("books"),
    MENUS("menus"),

    /** In data packs, and in what a mod has like one: advancements, loot, signs. */
    DATA("data"),
    SCRIPTS("scripts"),
}

/**
 * Reads what files have to say, line by line, as the moru app does where somebody translates them, so that a number of
 * lines is the same number there. `scan` brings it as a service, out of the same library as [CodeScan].
 */
interface LineScan {
    /**
     * Has to come before anything else.
     *
     * @param folder of the mod's own, where a file may be kept
     * @throws IOException when there is no library for this computer
     */
    fun load(folder: Path)

    /**
     * Finds everything that has lines, but neither language files nor scripts.
     *
     * @param files from [game] on. In a mod or a pack there may be many with lines, any other is one itself or none
     * @return for each of [files], in the same order; null for one that can't be read
     * @throws InterruptedException when this thread is interrupted, which ends the work between two files
     */
    fun lines(game: Path, files: List<String>, language: String): List<List<File>?>

    /** For each of [rows], in the same order. */
    fun stands(language: String, rows: List<Row>): List<Stand>

    /** @property path from the game folder on, or from the top of the mod or pack it is in */
    class File(val path: String, val purpose: Purpose, val lines: List<Line>)

    /**
     * @property hash of its text
     * @property isThere the same file for the language has it, beside this one
     */
    class Line(val hash: String, val isThere: Boolean)

    /** @property said what the game has for it in the language, if anything */
    class Row(val key: String, val english: String, val said: String?)

    enum class Stand {
        /** It has no word in it that somebody could translate, so it doesn't count. */
        WORDLESS,
        OPEN,
        THERE,
    }

    companion object {
        /** Null in a jar that was built without one. */
        internal fun here(): LineScan? = ServiceLoader.load(LineScan::class.java, LineScan::class.java.classLoader).firstOrNull()
    }
}
