package gg.moru.mangchi.scan

import gg.moru.mangchi.core.Game
import gg.moru.mangchi.core.Loader
import gg.moru.mangchi.core.Log
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue

/**
 * How much there is to read in small modpacks, and how much of that is Korean. The moru app counts the same ones, so
 * `data/count` says for both what comes out: `there` with what the pack has itself, and `given` with `given.json`.
 */
class CountTest {
    private val folder: Path = Files.createTempDirectory("count")
    private val said = ArrayList<String>()
    private val log = object : Log {
        override fun info(message: String) {}

        override fun warn(message: String, cause: Throwable) {
            said += "$message: $cause"
        }
    }

    @BeforeTest
    fun isBuilt() {
        val name = Library.nameFor(System.getProperty("os.name"), System.getProperty("os.arch"))
        assumeTrue(Library::class.java.getResource("natives/$name") != null, "there is no $name")
    }

    private fun children(folder: Path) = Files.newDirectoryStream(folder).use { it.sorted() }

    /** Lays out a pack, in which mods and other archives are folders. */
    private fun lay(from: Path, to: Path) {
        when {
            !Files.isDirectory(from) -> Files.copy(from, to)
            ARCHIVE.containsMatchIn(from.fileName.toString()) -> Files.write(to, packed(from))
            else -> {
                Files.createDirectories(to)
                for (child in children(from)) lay(child, to.resolve(child.fileName.toString()))
            }
        }
    }

    private fun packed(folder: Path): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            fun put(from: Path, name: String) {
                if (Files.isDirectory(from) && !ARCHIVE.containsMatchIn(name)) return children(from).forEach { put(it, "$name/${it.fileName}") }
                zip.putNextEntry(ZipEntry(name))
                zip.write(if (Files.isDirectory(from)) packed(from) else Files.readAllBytes(from))
            }
            for (child in children(folder)) put(child, child.fileName.toString())
        }
        return bytes.toByteArray()
    }

    /** The first number behind each of [names], one within the other. */
    private fun number(json: String, vararg names: String) =
        names.fold(json) { rest, name -> rest.substringAfter("\"$name\":") }.trim().takeWhile { it.isDigit() }.toInt()

    private fun text(json: String, name: String) = json.substringAfter("\"$name\":").substringAfter('"').substringBefore('"')

    @Test
    fun `there is as much to read as the app says`() {
        for (pack in children(Paths.get("..", "data", "count"))) {
            val count = String(Files.readAllBytes(pack.resolve("count.json")))
            val game = folder.resolve(pack.fileName.toString())
            lay(pack.resolve("game"), game)
            val given = folder.resolve("${pack.fileName}.json.gz").toAbsolutePath()
            GZIPOutputStream(Files.newOutputStream(given)).use { it.write(Files.readAllBytes(pack.resolve("given.json"))) }
            Files.createDirectories(game.resolve("mangchi"))
            Files.write(game.resolve("mangchi/launcher.json"), """{"format":1,"first":["${given.toString().replace("\\", "\\\\")}"]}""".toByteArray())

            val overview = Counted.of(Game(Loader.valueOf(text(count, "loader").uppercase()), text(count, "game"), game, log), text(count, "to"))
            assertEquals(number(count, "all"), overview.lines, "all in $pack")
            assertEquals(number(count, "there"), overview.own, "by itself in $pack")
            assertEquals(number(count, "given", "there"), overview.own + overview.ours, "with the translation in $pack")
            assertTrue(overview.unknown.isEmpty(), "${overview.unknown} in $pack")
        }
        assertEquals(emptyList(), said)
    }

    private companion object {
        val ARCHIVE = Regex("\\.(?:jar|zip)(?:\\.disabled)?$")
    }
}
