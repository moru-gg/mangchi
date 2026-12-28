package gg.moru.mangchi.scan

import java.io.IOException
import java.nio.charset.Charset
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class LibraryTest {
    private val library = ByteArray(300_000) { it.toByte() }
    private val folder: Path = Files.createTempDirectory("scan")

    private fun files(folder: Path) = Files.newDirectoryStream(folder).use { files -> files.map { it.fileName.toString() } }

    @Test
    fun `each system Java names has its file, with what Java calls in it`() {
        val files = mapOf(
            ("Windows 11" to "amd64") to "windows-x86_64.dll",
            ("Windows 11" to "aarch64") to "windows-aarch64.dll",
            ("Mac OS X" to "x86_64") to "macos-x86_64.dylib",
            ("Mac OS X" to "aarch64") to "macos-aarch64.dylib",
            ("Linux" to "amd64") to "linux-x86_64.so",
            ("Linux" to "aarch64") to "linux-aarch64.so",
        )
        val function = "Java_${Native::class.java.name.replace('.', '_')}_texts"
        for ((system, file) in files) {
            assertEquals(file, Library.nameFor(system.first, system.second))
            // Not there where natives.sh has not run.
            val library = Library::class.java.getResourceAsStream("natives/$file")?.use { it.readBytes() } ?: continue
            assertContains(String(library, Charsets.ISO_8859_1), function, message = file)
        }
    }

    @Test
    fun `one that is damaged in the jar is not loaded`() {
        val sum = "5576a58a474142a55f619be58eea2c14d7d7937cb99d5ef600a704fcde5ddbd8"
        fun read(library: ByteArray) = Library.read("x.so") { name ->
            (if (name == "x.so") library else "$sum  x.so\n".toByteArray()).inputStream()
        }
        assertContentEquals(library, read(library))
        assertFailsWith<IOException> { read(library.copyOf(1000)) }
        assertFailsWith<IOException> { read(library.clone().also { it[5000]++ }) }
    }

    @Test
    fun `a file that is not whole is written again`() {
        val file = Library.put(library, "x.so", folder)
        Files.write(file, library.copyOf(1000))
        assertEquals(file, Library.put(library, "x.so", folder))
        assertContentEquals(library, Files.readAllBytes(file))
    }

    @Test
    fun `games that start together all get a whole one`() {
        val games = 16
        val pool = Executors.newFixedThreadPool(games)
        val together = CyclicBarrier(games)
        val found = List(games) {
            pool.submit(Callable {
                together.await()
                Files.readAllBytes(Library.put(library, "x.so", folder))
            })
        }
        for (one in found) assertContentEquals(library, one.get())
        pool.shutdown()
        assertEquals(1, files(folder).size)
    }

    @Test
    fun `it goes elsewhere where Java cannot tell Windows the name of the folder`() {
        val folder = Paths.get("Users", "김 철수", "mangchi", "native")
        val shared = Paths.get("ProgramData").toString()
        assertEquals(folder, Library.placeFor(folder, Charset.forName("MS949"), shared))
        assertEquals(Paths.get("ProgramData", "mangchi"), Library.placeFor(folder, Charset.forName("windows-1252"), shared))
        assertEquals(folder, Library.placeFor(folder, Charsets.US_ASCII, null))
    }

    @Test
    fun `an older one goes`() {
        Library.put(library.copyOf(500), "x.so", folder)
        val new = Library.put(library, "x.so", folder)
        Library.forgetAllBut(new)
        assertEquals(listOf(new.fileName.toString()), files(folder))
    }

    @Test
    fun `a folder that takes no file is an ordinary failure`() {
        val notAFolder = Files.write(folder.resolve("native"), byteArrayOf(1))
        assertFailsWith<IOException> { Library.put(library, "x.so", notAFolder) }
    }
}
