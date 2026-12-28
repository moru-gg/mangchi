package gg.moru.mangchi.core

import java.io.InputStream
import java.nio.file.Path
import java.util.function.Supplier
import kotlin.math.abs

enum class Loader { FABRIC, QUILT, FORGE, NEOFORGE }

/**
 * What a loader tells us about the game before it starts.
 *
 * @property version as the game calls itself: `1.20.1`
 */
class Game(val loader: Loader, val version: String, val folder: Path, val log: Log) {
    /** The jar of the loader itself, if it has texts there as a mod has them. */
    @Volatile
    var loaderJar: Path? = null

    /** The file with the lines that it has itself in English, for whoever asks once it runs. */
    @Volatile
    var lines: Supplier<InputStream?> = Supplier { null }

    /** Until 1.12 a language is a file of lines, and a mod may be a ZIP. */
    internal val isOld = number(version) < number("1.13")

    /**
     * Which of the versions we know this one is most like: in its own line, as `1.21` is, the nearest, and else the
     * last one before it.
     */
    fun like(known: List<String>): String {
        val (line, others) = known.sortedBy(::number).partition { parts(it).take(2) == parts(version).take(2) }
        return line.minByOrNull { abs(number(it) - number(version)) } ?: others.lastOrNull { number(it) < number(version) } ?: known.first()
    }

    private fun parts(version: String) = version.split('.', '-').map { it.toIntOrNull() ?: 0 }.let { it + List(4) { 0 } }.take(4)

    private fun number(version: String) = parts(version).fold(0L) { all, part -> all * 1000 + part }

    override fun toString() = "Minecraft $version, $loader"
}

/** The game's log. */
interface Log {
    fun info(message: String)

    /** Something did not work; the game goes on without it. */
    fun warn(message: String, cause: Throwable)
}
