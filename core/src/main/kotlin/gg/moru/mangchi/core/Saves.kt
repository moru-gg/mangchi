package gg.moru.mangchi.core

import java.nio.file.Files
import java.nio.file.Path

/**
 * Notices when somebody saves one of [files]. Looks every second: that is what Java does on a Mac if asked to
 * watch, only slower, and on Windows a watched folder cannot be renamed.
 */
internal class Saves(private val files: () -> List<Path>) {
    private var last = look()

    /** Waits for the next save, for [millis] at most. @return what was saved, or has come or gone */
    fun await(millis: Long): Set<Path> {
        val before = last
        val until = Deadline.after(millis)
        while (last == before) {
            if (until.left <= 0) return emptySet()
            Thread.sleep(EVERY)
            last = look()
        }
        // An editor may still be writing.
        do {
            val now = last
            Thread.sleep(SETTLED)
            last = look()
        } while (last != now)
        return (before.keys + last.keys).filterTo(HashSet()) { before[it] != last[it] }
    }

    private fun look(): Map<Path, String> = files().filter { Files.isRegularFile(it) }.associateWith(::stamp)

    private companion object {
        const val EVERY = 1_000L
        const val SETTLED = 100L
    }
}
