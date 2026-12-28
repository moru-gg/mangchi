package gg.moru.mangchi.core

import java.io.FileNotFoundException
import java.io.IOException
import java.lang.ref.SoftReference
import java.nio.file.FileVisitOption.FOLLOW_LINKS
import java.nio.file.FileVisitResult
import java.nio.file.FileVisitResult.CONTINUE
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.util.EnumSet
import java.util.concurrent.CompletableFuture
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

/**
 * A font that is installed on the computer.
 *
 * @property weights how heavy it can be, from 100 to 900
 * @property hasLanguage whether it has the letters of the language the game is in
 */
class Font(val name: String, val weights: List<Int>, val hasLanguage: Boolean)

/**
 * What the player wants the game to be written in.
 *
 * @property size in percent of how large the game's own is, from 75 to 150
 * @property lift how far up, in eighths of a pixel of the game, from -16 to 16
 */
class FontChoice(val name: String, val weight: Int = 400, val size: Int = 100, val lift: Int = 0) {
    internal fun within() = FontChoice(name, weight.coerceIn(100, 900), size.coerceIn(75, 150), lift.coerceIn(-16, 16))
}

/**
 * The game's font out of those on the computer. Letters that it doesn't have stay the game's own. Its file is only ever
 * read here: it goes nowhere else, and into no modpack.
 */
class Fonts internal constructor(
    private val settings: Settings, private val log: Log, private val folders: List<Path> = folders(), private val language: () -> String?,
) {
    @Volatile
    private var chosen = settings.font?.within()

    /** What is on the computer; null as long as nobody has wanted to know. */
    @Volatile
    private var files: CompletableFuture<List<FontFile>>? = null

    /** What [choice] was the last time, and what for. */
    @Volatile
    private var shown: Shown? = null

    @Volatile
    private var whenChanged: Runnable? = null
    private val isToBeKept = AtomicBoolean()

    /** The one that was read last: somebody who moves its size about wants it again and again. */
    private var last = SoftReference<Pair<FontFile, Outlines>>(null)

    /** The name of the last one that was not there. */
    private var told: String? = null

    /** Null for the game's own, as it is until somebody chooses another. Its name is the one that [all] has. */
    val choice: FontChoice?
        get() {
            val chosen = chosen ?: return null
            val language = language()
            shown?.let { if (it.of === chosen && it.language == language) return it.choice }
            val file = files?.takeIf { it.isDone && !it.isCompletedExceptionally }?.join()?.firstOrNull { it.isCalled(chosen.name) } ?: return chosen
            return FontChoice(file.name(language), chosen.weight, chosen.size, chosen.lift).also { shown = Shown(chosen, language, it) }
        }

    /** Whether the one that was chosen is not on this computer any more, or damaged. */
    @Volatile
    var isMissing = false
        private set

    private class Shown(val of: FontChoice, val language: String?, val choice: FontChoice)

    /** All that are installed, by name. Looked for beside the game, at the first time somebody asks. */
    fun all(): CompletableFuture<List<Font>> = files().thenApply { files ->
        val language = language()
        val script = Script.of(language)
        files.filter { it.hasLatin || script in it.scripts }.groupBy { it.name.lowercase() }.values.map { family ->
            val hasLanguage = family.any { it.hasLatin && (script == null || script in it.scripts) }
            Font(family.first().name(language), family.map { it.weight }.distinct().sorted(), hasLanguage)
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }

    @Synchronized
    private fun files() = files?.takeUnless { it.isCompletedExceptionally }
        ?: CompletableFuture.supplyAsync({ find(folders) }, ::beside).also { files = it }

    /** Shows it everywhere in the game as soon as it is read; null for the game's own again. */
    fun use(choice: FontChoice?) {
        chosen = choice?.within()
        isMissing = false
        if (!isToBeKept.getAndSet(true)) {
            beside {
                // One is enough for somebody who moves a slider.
                Thread.sleep(A_MOMENT)
                isToBeKept.set(false)
                synchronized(settings) { settings.font = chosen }
            }
        }
        whenChanged?.run()
    }

    /**
     * What the game has to load for the one that was chosen; null for its own. Takes a while, so not on the game's thread.
     *
     * @param scale how many pixels of the screen one of the game's takes
     */
    @Synchronized
    fun load(scale: Int, reader: FontReader): GameFont? {
        val chosen = chosen ?: return null
        try {
            val file = files().join().filter { it.isCalled(chosen.name) }.minByOrNull { abs(it.weight - chosen.weight) }
                ?: throw FileNotFoundException("it is not on this computer")
            val outlines = last.get()?.takeIf { it.first === file && it.second.reader == reader }?.second
                ?: file.outlines(reader).also { last = SoftReference(file to it) }
            return outlines.forGame(Script.of(language()), chosen, scale)
        } catch (damaged: IOException) {
            miss(chosen, damaged)
        } catch (damaged: RuntimeException) {
            miss(chosen, damaged)
        }
        return null
    }

    /** The game could do nothing with what [load] has given it. */
    fun miss(problem: Throwable) {
        chosen?.let { miss(it, problem) }
    }

    private fun miss(choice: FontChoice, problem: Throwable) {
        isMissing = chosen === choice
        if (told != choice.name) {
            told = choice.name
            log.warn("the game keeps its own font, not ${choice.name}", problem)
        }
    }

    /** Runs whenever the game should be written in another one. */
    fun whenChanged(action: Runnable) {
        whenChanged = action
    }

    private companion object {
        /** In milliseconds. */
        const val A_MOMENT = 300L
        const val DEEPEST = 8
        val KINDS = setOf("ttf", "otf", "ttc", "otc")

        fun beside(work: Runnable) = Thread(work, "${About.ID} fonts").apply { isDaemon = true }.start()

        /** Where this computer has them, the player's own first. */
        fun folders(): List<Path> {
            val system = System.getProperty("os.name")
            val home = System.getProperty("user.home")
            val paths = when {
                system.startsWith("Windows") -> listOf(
                    System.getenv("LOCALAPPDATA")?.let { "$it\\Microsoft\\Windows\\Fonts" }, System.getenv("WINDIR")?.let { "$it\\Fonts" })
                system.startsWith("Mac") -> listOf("$home/Library/Fonts", "/Library/Fonts", "/System/Library/Fonts")
                // The last ones are where a launcher finds them that is kept apart from the rest, as Flatpak does it.
                else -> listOf("$home/.local/share/fonts", "$home/.fonts", "/usr/local/share/fonts", "/usr/share/fonts",
                    "/run/host/user-fonts", "/run/host/local-fonts", "/run/host/fonts")
            }
            return paths.filterNotNull().map { Paths.get(it) }
        }

        fun find(folders: List<Path>): List<FontFile> {
            val found = ArrayList<FontFile>()
            val visitor = object : SimpleFileVisitor<Path>() {
                override fun visitFile(file: Path, about: BasicFileAttributes): FileVisitResult {
                    if (file.fileName.toString().substringAfterLast('.').lowercase() in KINDS) found += FontFile.read(file)
                    return CONTINUE
                }

                override fun visitFileFailed(file: Path, problem: IOException) = CONTINUE

                override fun postVisitDirectory(folder: Path, problem: IOException?) = CONTINUE
            }
            for (folder in folders) Files.walkFileTree(folder, EnumSet.of(FOLLOW_LINKS), DEEPEST, visitor)
            return found
        }
    }
}
