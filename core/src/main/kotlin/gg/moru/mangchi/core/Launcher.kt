package gg.moru.mangchi.core

import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.Path
import java.nio.file.Paths

/**
 * What a launcher wants for this game, as its file says at this moment. A modpack could have brought that file
 * too, so where it points nothing is written, and what is there is only read as translations.
 */
internal class Launcher(folder: Folder) {
    private val said = folder.json(NAME)
    private val file = folder.path.resolve(NAME)
    private val first = (said["first"] as? List<*>).orEmpty().mapNotNull { path(it) }

    /** Where it keeps files of the site, for all its games. */
    private val fetched = path(said["files"])

    /** Where it has the fonts it draws with itself. */
    private val fonts = path(said["fonts"])

    /** The language to start in; null when it leaves that to the player. */
    val language = (said["language"] as? String)?.takeIf(Supply.CODE::matches)

    /** All that something changes with when it is saved. */
    val files get() = first + file

    /** Another one when other texts go first. */
    val signature get() = first.map { "$it ${stamp(it)}" }

    /** Texts that go before all of the site's, the first first. */
    fun texts(log: Log): List<ModpackTexts> = first.filter { Files.isRegularFile(it) }.mapNotNull { file ->
        try {
            check(Files.size(file) <= MOST_MODPACK) { "$file is too large" }
            ModpackTexts.read(unpack(Files.readAllBytes(file), MOST_MODPACK))
        } catch (damaged: Exception) {
            log.warn("a translation of the launcher makes no sense", damaged)
            null
        }
    }

    fun cached(ref: Ref): ByteArray? = fetched?.let { readOrNull(it.resolve("${ref.hash}.json.gz")) }?.takeIf(ref::isOf)

    fun font(hash: String): ByteArray? = fonts?.let { readOrNull(it.resolve(hash)) }?.takeIf { sha256(it) == hash }

    private companion object {
        const val NAME = "launcher.json"

        /** Null also for one on another computer, which would hear from this one when it is looked for. */
        fun path(said: Any?): Path? = try {
            (said as? String)?.takeIf { !it.startsWith("//") && !it.startsWith("\\\\") }?.let { Paths.get(it) }?.takeIf { it.isAbsolute }
        } catch (senseless: InvalidPathException) {
            null
        }
    }
}
