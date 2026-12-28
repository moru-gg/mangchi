package gg.moru.mangchi.core

import java.io.IOException
import java.nio.channels.ClosedByInterruptException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.FileSystemException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.util.concurrent.ThreadLocalRandom

/** Writes a file so that nobody ever finds half of it. */
internal fun write(file: Path, bytes: ByteArray) {
    Files.createDirectories(file.parent)
    // Two games may run in one folder. Java's own names for such files need the network cards, which not every Windows can count.
    val part = file.resolveSibling("${file.fileName}${ThreadLocalRandom.current().nextLong()}.part")
    try {
        Files.write(part, bytes)
        patiently {
            try {
                Files.move(part, file, REPLACE_EXISTING, ATOMIC_MOVE)
            } catch (unsupported: AtomicMoveNotSupportedException) {
                Files.move(part, file, REPLACE_EXISTING)
            }
        }
    } finally {
        Files.deleteIfExists(part)
    }
}

/**
 * Windows lets nobody replace or move a file that is open somewhere, if only to be read. Another thread of ours is done with that in a
 * moment, and so is what looks for viruses, which opens every new file first.
 *
 * @param longest in milliseconds, about; the usual one is for when the game may be waiting
 */
fun <T> patiently(longest: Long = 250, change: () -> T): T {
    var wait = 1L
    while (wait < longest) {
        try {
            return change()
        } catch (open: FileSystemException) {
            Thread.sleep(wait)
        }
        wait *= 2
    }
    return change()
}

/** Null also for a file that is there and cannot be read. */
internal fun readOrNull(file: Path): ByteArray? = try {
    if (Files.isRegularFile(file)) Files.readAllBytes(file) else null
} catch (stopped: ClosedByInterruptException) {
    throw InterruptedException()
} catch (unreadable: IOException) {
    null
}

/**
 * What is made of the installed files is kept for this build alone, because another one may find other things in the same files. In a
 * release it is `0.1.0-`: by the bare version the first builds have kept theirs.
 */
internal val BUILD = "${About.VERSION}-${About.COMMIT}"

/**
 * Our folder in the game's: what was fetched and what was made of it. Where nothing can be written, as on a
 * full disk, all of it is fetched and made again the next time.
 */
internal class Folder(val path: Path, private val log: Log) {
    @Volatile
    private var isWritable = true

    fun read(name: String): ByteArray? = readOrNull(path.resolve(name))

    /** Nothing also for a file that makes no sense. */
    fun json(name: String): Map<*, *> = try {
        read(name)?.let { Json.read(String(it, Charsets.UTF_8)) } as? Map<*, *>
    } catch (damaged: JsonError) {
        null
    } ?: emptyMap<Any, Any>()

    fun write(name: String, bytes: ByteArray) = change { write(path.resolve(name), bytes) }

    fun delete(name: String) = change { patiently { Files.deleteIfExists(path.resolve(name)) } }

    private fun change(action: () -> Unit) {
        try {
            action()
        } catch (stopped: ClosedByInterruptException) {
            throw InterruptedException()
        } catch (failed: IOException) {
            // More than one thread writes.
            val isFirst = synchronized(this) { isWritable.also { isWritable = false } }
            if (isFirst) log.warn("cannot keep anything in $path", failed)
        }
    }

    /** A fetched file, unless it is damaged. */
    fun cached(ref: Ref): ByteArray? = read("$CACHE/${ref.hash}")?.takeIf(ref::isOf)

    fun cache(ref: Ref, bytes: ByteArray) = write("$CACHE/${ref.hash}", bytes)

    fun forgetAllBut(refs: Collection<Ref>) = forgetAllBut(CACHE, refs.map { it.hash })

    /** Deletes the files in [name] that are not in [kept]. */
    fun forgetAllBut(name: String, kept: Collection<String>) {
        val folder = path.resolve(name)
        val names = kept.toHashSet()
        if (!Files.isDirectory(folder)) return
        change {
            Files.newDirectoryStream(folder).use { files ->
                for (file in files) if (file.fileName.toString() !in names) Files.deleteIfExists(file)
            }
        }
    }

    /** Takes away what a game has left that ended while it wrote. Another one may be writing at this moment. */
    fun sweep() {
        val now = System.currentTimeMillis()
        if (!Files.isDirectory(path)) return
        change {
            Files.newDirectoryStream(path, "*.part").use { files ->
                for (file in files) if (now - Files.getLastModifiedTime(file).toMillis() > OLD) Files.deleteIfExists(file)
            }
        }
    }

    private companion object {
        const val CACHE = "cache"
        const val OLD = 3600_000L
    }
}

/** What to remember until the next start. Threads share it. */
internal class State(private val folder: Folder) {
    private val values = LinkedHashMap<String, Any?>()

    init {
        folder.json(NAME).forEach { (name, value) -> values[name.toString()] = value }
    }

    @Synchronized
    fun text(name: String) = values[name] as? String

    @Synchronized
    fun number(name: String) = values[name] as? Long ?: 0

    @Synchronized
    fun texts(name: String): Set<String> = (values[name] as? List<*>).orEmpty().filterIsInstance<String>().toSet()

    @Synchronized
    fun save(vararg news: Pair<String, Any?>) {
        values += news
        val text = StringBuilder()
        Json.write(values, text)
        folder.write(NAME, text.toString().toByteArray())
    }

    companion object {
        private const val NAME = "state.json"

        const val LANGUAGE = "language"
        /** What a launcher has wanted that to be the last time. */
        const val WANTED = "launcherLanguage"
        /** What the pack was made for, the hash of it, and whether it has all there was. */
        const val FITS = "packFits"
        const val PACK = "pack"
        const val IS_ALL = "packIsAll"
        const val INDEX_OF = "indexOf"
        const val TAG = "indexTag"
        const val CHECKED = "checkedAt"
        /** The site did not answer the last time. */
        const val SILENT = "silent"
        const val CHOICES_OF = "choicesOf"
        const val CHOICES_TAG = "choicesTag"
        /** The player knows that there are translations. */
        const val TOLD = "told"
        /** How often the game was started with the same translation of the modpack, and with which. */
        const val STARTS = "starts"
        const val STARTS_WITH = "startsWith"
        /** The hashes of what the player has called something that a text of the modpack says too. */
        const val NAMED = "named"
        /** The last one of which was asked whether it is any good. */
        const val ASKED = "askedOf"
    }
}
