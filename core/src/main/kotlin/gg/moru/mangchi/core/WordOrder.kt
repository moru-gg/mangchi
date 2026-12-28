package gg.moru.mangchi.core

import java.io.IOException
import java.nio.file.Path
import java.util.ServiceLoader

/**
 * Knows when a line has the values the wrong way round, as 「페이지 %s 중 %s」 has them for "Page %s of %s". `scan`
 * brings it as a service, out of the same library as [CodeScan].
 */
interface WordOrder {
    /**
     * Has to come before the first [right].
     *
     * @param folder of the mod's own, where a file may be kept
     * @throws IOException when there is no library for this computer
     */
    fun load(folder: Path)

    /**
     * @param language of [line]
     * @return [line] as the game may show it, with numbers at the values where it needs them; null when it may not
     */
    fun right(language: String, english: String, line: String): String?

    companion object {
        /** Null in a jar that was built without one, and where the library is missing. */
        internal fun here(folder: Folder, log: Log): WordOrder? = try {
            ServiceLoader.load(WordOrder::class.java, WordOrder::class.java.classLoader).firstOrNull()?.also { it.load(folder.path) }
        } catch (missing: IOException) {
            log.info("nobody looks at the order of values here: ${missing.message}")
            null
        }
    }
}
