package gg.moru.mangchi.core

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class Said : Log {
    val lines = CopyOnWriteArrayList<String>()

    override fun info(message: String) {
        lines += message
    }

    override fun warn(message: String, cause: Throwable) {
        lines += "$message: $cause"
    }
}

/**
 * Ends all of ours that works beside a test, for it writes into the folder that goes away now. What has ended may have started
 * another just before, so this looks until there is nobody new.
 */
fun endWorkers() {
    val ended = HashSet<Thread>()
    while (true) {
        val workers = Thread.getAllStackTraces().keys.filter { it.name.startsWith(About.ID) && ended.add(it) }
        if (workers.isEmpty()) return
        workers.forEach { it.interrupt() }
        workers.forEach { it.join(10_000) }
    }
}

fun gzip(text: String): ByteArray {
    val bytes = ByteArrayOutputStream()
    GZIPOutputStream(bytes).use { it.write(text.toByteArray()) }
    return bytes.toByteArray()
}

fun zip(vararg files: Pair<String, Any>): ByteArray {
    val bytes = ByteArrayOutputStream()
    ZipOutputStream(bytes).use { zip ->
        for ((path, content) in files) {
            zip.putNextEntry(ZipEntry(path))
            zip.write(content as? ByteArray ?: (content as String).toByteArray())
        }
    }
    return bytes.toByteArray()
}

fun Path.put(path: String, content: Any): Path {
    val file = resolve(path)
    Files.createDirectories(file.parent)
    return Files.write(file, content as? ByteArray ?: (content as String).toByteArray())
}

/** What this build has written down for itself, as another one of the same version would have it. */
fun String.ofAnotherBuild(): String {
    val theirs = replace("${About.VERSION}-${About.COMMIT}", "${About.VERSION}-0000000")
    check(theirs != this) { "any build of ${About.VERSION} would take $this for its own" }
    return theirs
}

/** A site on this computer that answers with what a test says. */
class TestSite : AutoCloseable {
    private val threads = Executors.newCachedThreadPool()
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
    val address = "http://127.0.0.1:${server.address.port}/mod/1/"
    val asked = CopyOnWriteArrayList<String>()

    @Volatile
    var answer: (HttpExchange, String) -> Unit = { exchange, _ -> exchange.sendResponseHeaders(404, -1) }

    init {
        server.executor = threads
        server.createContext("/mod/1/") { exchange ->
            val path = exchange.requestURI.path.removePrefix("/mod/1/")
            asked += path
            try {
                answer(exchange, path)
            } catch (gone: IOException) {
                // The mod has had enough.
            } finally {
                exchange.close()
            }
        }
        server.start()
    }

    /** Serves these, with a tag for each. */
    fun serve(files: Map<String, ByteArray>) {
        answer = { exchange, path ->
            val body = files[path]
            val tag = body?.let { "\"${sha256(it)}\"" }
            when {
                body == null -> exchange.sendResponseHeaders(404, -1)
                exchange.requestHeaders.getFirst("If-None-Match") == tag -> exchange.sendResponseHeaders(304, -1)
                else -> {
                    exchange.responseHeaders.add("ETag", tag)
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.write(body)
                }
            }
        }
    }

    override fun close() {
        server.stop(0)
        threads.shutdownNow()
    }
}

/** Finds one text in every jar. The tests' resources have it as the service. */
class TestScan : CodeScan {
    override fun texts(jars: List<Path>, folder: Path): List<Map<String, String>?> = jars.map { jar ->
        val name = jar.fileName.toString()
        asked += name
        mapOf("moru.${name.removeSuffix(".jar")}.00000000000000aa" to "In $name")
    }

    companion object {
        val asked = CopyOnWriteArrayList<String>()
    }
}

/** What it draws only tells what it was given. The tests' resources have it as the service. */
class TestPainter : Painter {
    override val version get() = "1"

    override fun load(folder: Path) {}

    override fun draw(language: String, picture: ByteArray, recipe: String, fonts: Path): Drawn {
        asked += String(picture)
        return answer(String(picture), fonts)
    }

    companion object {
        val asked = CopyOnWriteArrayList<String>()

        @Volatile
        var answer: (String, Path) -> Drawn = ::drawn

        fun drawn(picture: String, @Suppress("UNUSED_PARAMETER") fonts: Path): Drawn = Drawn.Picture("$picture in Korean".toByteArray())
    }
}

/**
 * Finds a line in each line of a file, and none in one of digits. Beside `en_us/a.json` it looks for the language's. The
 * tests' resources have it as the service.
 */
class TestLines : LineScan {
    override fun load(folder: Path) {
        if (isMissing) throw IOException("there is none for this computer")
    }

    override fun lines(game: Path, files: List<String>, language: String): List<List<LineScan.File>?> = files.map { file ->
        val path = game.resolve(file)
        if (file.endsWith(".jar") || file.endsWith(".zip")) {
            ZipFile(path.toFile()).use { zip ->
                fun text(name: String) = zip.getEntry(name)?.let { entry -> String(zip.getInputStream(entry).use { it.readBytes() }) }
                zip.entries().asSequence().map { it.name }.sorted().mapNotNull { name -> file(name, text(name)!!, text(name.replace("/en_us/", "/$language/")), language) }
                    .toList()
            }
        } else listOfNotNull(file(file, String(Files.readAllBytes(path)), null, language))
    }

    private fun file(path: String, text: String, said: String?, language: String): LineScan.File? {
        val purpose = when {
            "/$language/" in path || "/lang/" in path -> return null
            "patchouli_books/" in path || path.endsWith(".md") || "/en_US/" in path -> Purpose.BOOKS
            "data/" in path -> Purpose.DATA
            "config/fancymenu/" in path -> Purpose.MENUS
            else -> return null
        }
        val lines = text.lines().zip(said?.lines() ?: List(text.lines().size) { "" }).filter { (line, _) -> line.any(Char::isLetter) }
        return LineScan.File(path, purpose, lines.map { (line, said) -> LineScan.Line(SourceHash.hex(line), said.isNotEmpty() && said != line) })
    }

    override fun stands(language: String, rows: List<LineScan.Row>) = rows.map { Join.stand(language, it.english, it.said) }

    companion object {
        @Volatile
        var isMissing = false
    }
}
