package gg.moru.mangchi.scan

import gg.moru.mangchi.core.CodeScan
import java.nio.file.Files
import java.nio.file.Path
import java.util.ServiceLoader
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import org.junit.jupiter.api.Assumptions.assumeTrue

/** With the library itself, where `natives.sh` has built the one for this computer. */
class NativeScanTest {
    private val folder: Path = Files.createTempDirectory("scan")
    private val scan = ServiceLoader.load(CodeScan::class.java).single()

    @BeforeTest
    fun isBuilt() {
        val name = Library.nameFor(System.getProperty("os.name"), System.getProperty("os.arch"))
        assumeTrue(Library::class.java.getResource("natives/$name") != null, "there is no $name")
    }

    private fun jar(name: String, vararg files: Pair<String, ByteArray>): Path {
        val jar = folder.resolve(name)
        ZipOutputStream(Files.newOutputStream(jar)).use { zip ->
            for ((path, bytes) in files) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(bytes)
            }
        }
        return jar
    }

    private fun mod(name: String, id: String): Path {
        val type = Kiln::class.java.name.replace('.', '/') + ".class"
        return jar(
            name,
            "fabric.mod.json" to """{"schemaVersion":1,"id":"$id","version":"1"}""".toByteArray(),
            type to Kiln::class.java.classLoader.getResourceAsStream(type)!!.use { it.readBytes() },
        )
    }

    @Test
    fun `each jar has its own texts, in the order asked for`() {
        val found = scan.texts(listOf(mod("a.jar", "one"), mod("한글 폴더의 모드.jar", "two")), folder)
        fun texts(mod: String): Map<String, String>? = mapOf(
            "moru.$mod.1a2188d4282844d7" to "Only dry clay can be fired",
            "moru.$mod.ab18faf8247c6620" to "📖 Guide",
        )
        assertEquals(listOf(texts("one"), texts("two")), found)
    }

    @Test
    fun `what is no jar takes nothing from the others`() {
        val whole = mod("whole.jar", "one")
        val half = Files.write(folder.resolve("half.jar"), Files.readAllBytes(whole).copyOf(700))
        val text = Files.write(folder.resolve("text.jar"), "not a jar".toByteArray())
        val empty = Files.write(folder.resolve("empty.jar"), ByteArray(0))
        val nothing = folder.resolve("nothing.jar")
        val directory = Files.createDirectory(folder.resolve("directory.jar"))
        val found = scan.texts(listOf(half, text, empty, nothing, directory, whole), folder)
        for (broken in found.dropLast(1)) assertNull(broken)
        assertEquals(2, found.last()?.size)
    }

    @Test
    fun `a class that is none and a mod without texts are not a failure`() {
        val odd = jar("odd.jar", "fabric.mod.json" to """{"id":"odd"}""".toByteArray(), "a/B.class" to ByteArray(100) { 7 })
        assertEquals(listOf<Map<String, String>?>(emptyMap()), scan.texts(listOf(odd), folder))
    }

    @Test
    fun `an interrupted thread does not go on`() {
        val jars = List(200) { mod("$it.jar", "mod$it") }
        Thread.currentThread().interrupt()
        assertFailsWith<InterruptedException> { scan.texts(jars, folder) }
        assertEquals(false, Thread.interrupted())
        assertEquals(200, scan.texts(jars, folder).size)
    }

    @Test
    fun `no jars, no work`() {
        assertEquals(emptyList(), scan.texts(emptyList(), folder))
    }
}
