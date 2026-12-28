package gg.moru.mangchi.core

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.ServiceLoader

/**
 * The texts in the code of the installed mods, looked for once in each jar and kept by the jar's hash. Another
 * build of ours may find others, so it looks again.
 */
internal class Code(private val game: Path, private val jars: List<Path>, private val folder: Folder, private val log: Log) {
    /** From a jar's path, size and time to its hash, which takes long to read. */
    private val hashes = HashMap<String, String>()

    init {
        val saved = try {
            folder.read(HASHES)?.let { Json.read(String(it, Charsets.UTF_8)) }
        } catch (damaged: JsonError) {
            null
        }
        for ((jar, hash) in saved as? Map<*, *> ?: emptyMap<Any, Any>()) {
            if (jar is String && hash is String) hashes[jar] = hash
        }
    }

    /** Lines of what is known, by mod and key. */
    fun lines(): Map<String, Map<String, String>> {
        val mods = HashMap<String, MutableMap<String, String>>()
        for (jar in jars) {
            val kept = folder.read(path(hashes[name(jar)] ?: continue)) ?: continue
            for ((key, text) in Json.read(unpack(kept, MOST_IN_ALL)) as Map<*, *>) {
                val mod = Pack.modOf(key as String)
                // Ours is no part of the modpack, whose lines are counted.
                if (mod != About.ID) mods.getOrPut(mod) { LinkedHashMap() }[key] = text as String
            }
        }
        return mods
    }

    /**
     * Looks into the jars nobody has looked into yet.
     *
     * @return whether there are any new lines
     */
    fun find(scan: CodeScan): Boolean {
        val named = jars.associateBy { name(it) }
        for ((name, jar) in named) if (name !in hashes) hashes[name] = hash(jar) ?: continue
        hashes.keys.retainAll(named.keys)
        val unknown = hashes.entries.associate { (name, hash) -> hash to named.getValue(name) }
            .filterKeys { folder.read(path(it)) == null }
        var count = 0
        if (unknown.isNotEmpty()) {
            val began = System.nanoTime()
            val found = scan.texts(unknown.values.toList(), folder.path)
            for ((hash, lines) in unknown.keys.zip(found)) {
                // A jar that cannot be read now cannot be read the next time either.
                folder.write(path(hash), pack(lines.orEmpty()))
                count += lines.orEmpty().size
            }
            log.info("$count texts in the code of ${unknown.size} mods, in ${(System.nanoTime() - began) / 1_000_000} ms")
        }
        folder.write(HASHES, StringBuilder().also { Json.write(hashes, it) }.toString().toByteArray())
        folder.forgetAllBut(FOLDER, hashes.values.map { path(it).substringAfter('/') })
        return count > 0
    }

    private fun name(jar: Path) = "${game.relativize(jar).joinToString("/")} ${stamp(jar)}"

    private fun path(hash: String) = "$FOLDER/$hash-$BUILD.json.gz"

    /** Null for one that nobody may read, or that is a folder. */
    private fun hash(jar: Path): String? = try {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(1 shl 16)
        Files.newInputStream(jar).use { from ->
            var count = from.read(buffer)
            while (count >= 0) {
                digest.update(buffer, 0, count)
                count = from.read(buffer)
            }
        }
        hex(digest.digest())
    } catch (unreadable: IOException) {
        null
    }

    companion object {
        private const val FOLDER = "code"
        private const val HASHES = "jars.json"

        /** Null in a jar that was built without one. */
        fun scan(): CodeScan? = ServiceLoader.load(CodeScan::class.java, CodeScan::class.java.classLoader).firstOrNull()
    }
}
