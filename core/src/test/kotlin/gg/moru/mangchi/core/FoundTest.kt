package gg.moru.mangchi.core

import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

/** Packs with a translation, and what of it is shown there. The app has the same file, and its own tests go through it as well. */
class FoundTest {
    private val found = Json.read(File("../data/text/found.json").readText()) as Map<*, *>
    private val language = found["language"] as String

    @Test
    fun `the mod and the app find the same`() {
        for (case in found["cases"] as List<*>) check(case as Map<*, *>)
    }

    private fun check(case: Map<*, *>) {
        val name = case["name"] as String
        val folder = Files.createTempDirectory("found")
        try {
            for ((path, content) in case["pack"] as Map<*, *>) folder.put(path as String, packed(content))
            val installed = Places(Game(Loader.FORGE, (case["version"] ?: found["version"]) as String, folder, Said()), language).read()
            val join = Join(installed, language, Order(case["order"] as? Map<*, *> ?: emptyMap<Any, Any>()))
            val file = StringBuilder().also { Json.write(case["file"], it) }.toString()
            val texts = ModpackTexts.read(file)
            val mods = texts.mods.filterKeys { it in installed.namespaces }

            val lines = mods.mapValues { (namespace, own) -> join.lang(namespace, listOf(own)) }.filterValues { it.isNotEmpty() }
            assertEquals(case["lines"] ?: emptyMap<Any, Any>(), lines, name)
            val count = join.count
            val left = mapOf("missing" to count.missing, "changed" to count.changed, "own" to count.own, "values" to count.slots)
            assertEquals(case["left"] ?: emptyMap<Any, Any>(), left.filterValues { it > 0 }.mapValues { it.value.toLong() }, name)

            val pages = mods.flatMap { (namespace, own) -> join.pages(namespace, listOf(own)).entries }.associate { it.key to it.value }
            assertEquals(case["pages"] ?: emptyMap<Any, Any>(), pages, name)

            val shown = join.shown(listOf(texts), Quests(folder), ModpackFiles(folder)).mapKeys { it.key.removePrefix(Join.SHOWN) }
            assertEquals(case["shown"] ?: emptyMap<Any, Any>(), shown, name)
        } finally {
            folder.toFile().deleteRecursively()
        }
    }

    /** An object is an archive. */
    private fun packed(content: Any?): ByteArray = when (content) {
        is Map<*, *> -> zip(*content.map { (path, inner) -> path as String to packed(inner) }.toTypedArray())
        else -> (content as String).toByteArray()
    }

    /** Says what the rule in Rust makes of a line, which the app's test asks there. */
    private class Order(private val lines: Map<*, *>) : WordOrder {
        override fun load(folder: Path) {}

        override fun right(language: String, english: String, line: String): String? {
            val known = lines[english] as? Map<*, *>
            return if (known != null && line in known) known[line] as String? else line
        }
    }
}
