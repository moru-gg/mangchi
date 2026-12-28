package gg.moru.mangchi.scan

import gg.moru.mangchi.core.patiently
import java.io.IOException
import java.io.InputStream
import java.nio.charset.Charset
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.security.MessageDigest
import java.util.concurrent.ThreadLocalRandom

/** The library for this computer. It comes in the mod's jar, and Java loads one only from a file of its own. */
internal object Library {
    /** What looks for viruses takes longer for a new library than for any other file, and the game's own thread is never here. */
    private const val LONG = 5_000L

    private var isLoaded = false
    private val name get() = nameFor(System.getProperty("os.name"), System.getProperty("os.arch"))

    /** @throws IOException when there is none for this computer, or it can't be written or loaded */
    @Synchronized
    fun load(folder: Path) {
        if (isLoaded) return
        val library = read(name, ::open)
        val letters = Charset.forName(System.getProperty("sun.jnu.encoding"))
        val file = put(library, name, placeFor(folder.toAbsolutePath().resolve("native"), letters, System.getenv("ProgramData")))
        try {
            System.load(file.toString())
        } catch (foreign: UnsatisfiedLinkError) {
            throw IOException("this computer does not take $file", foreign)
        }
        isLoaded = true
        forgetAllBut(file)
    }

    private fun open(name: String) = Library::class.java.getResourceAsStream("natives/$name")

    /** The hash of the one for this computer, without reading it. */
    fun sum(): String = sum(name, ::open)

    private fun sum(name: String, open: (String) -> InputStream?): String {
        val sums = open("SHA256SUMS")?.use { String(it.readBytes()) }.orEmpty()
        return sums.lines().find { it.endsWith("  $name") }?.substringBefore(' ') ?: throw IOException("there is no $name in the mod")
    }

    /** Java takes half a library too, which ends the game, and reading from a jar does not notice damage. */
    fun read(name: String, open: (String) -> InputStream?): ByteArray {
        val sum = sum(name, open)
        val library = open(name)?.use { it.readBytes() } ?: throw IOException("there is no $name in the mod")
        if (hash(library) != sum) throw IOException("$name in the mod is damaged")
        return library
    }

    /** `linux-x86_64.so`; only the systems we have one for have that name in the jar. */
    fun nameFor(system: String, processor: String): String {
        val arch = when (processor) {
            "amd64" -> "x86_64"
            "arm64" -> "aarch64"
            else -> processor
        }
        return when {
            system.startsWith("Windows") -> "windows-$arch.dll"
            system.startsWith("Mac") -> "macos-$arch.dylib"
            else -> "${system.lowercase()}-$arch.so"
        }
    }

    /**
     * Java tells Windows where a library is in the letters of the computer's own language alone. It does not find it with a Korean
     * player whose Windows is English, so there it goes to the folder that all programs share.
     *
     * @param shared null on other systems, which have no such trouble
     */
    fun placeFor(folder: Path, letters: Charset, shared: String?): Path =
        if (shared == null || letters.newEncoder().canEncode(folder.toString())) folder else Paths.get(shared, "mangchi")

    /**
     * Another game may be doing the same in the same folder, and Windows lets nobody touch a library that is
     * in use. So a file gets its name, which says what is in it, once it is whole, and is never written again.
     */
    fun put(library: ByteArray, name: String, folder: Path): Path {
        val file = folder.resolve("${hash(library).take(16)}-$name")
        if (!has(file, library)) {
            Files.createDirectories(folder)
            val part = folder.resolve("${ThreadLocalRandom.current().nextLong()}.part")
            try {
                Files.write(part, library)
                patiently(LONG) { if (!has(file, library)) Files.move(part, file, ATOMIC_MOVE) }
            } finally {
                patiently(LONG) { Files.deleteIfExists(part) }
            }
        }
        return file
    }

    /** Takes away what older versions of the mod had. One that is still in use somewhere stays for now. */
    fun forgetAllBut(library: Path) {
        Files.newDirectoryStream(library.parent) { it != library }.use { others ->
            for (other in others) {
                try {
                    Files.delete(other)
                } catch (inUse: IOException) {
                    continue
                }
            }
        }
    }

    private fun has(file: Path, library: ByteArray) =
        Files.isRegularFile(file) && Files.readAllBytes(file).contentEquals(library)

    private fun hash(library: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(library).joinToString("") { "%02x".format(it) }
}
