package gg.moru.mangchi.core

/**
 * The language files of the game until 1.12, with `key=text` in each line. They are read as those do it who translate
 * them, or no hash would fit: without the blanks at both ends of a text, which the game keeps and mods rely on.
 */
internal object Lang {
    /** What stands at both ends of a text. */
    class Blanks(private val before: String, private val after: String) {
        fun around(line: String) = before + line.trim() + after
    }

    private val NUMBER = Regex("%(\\d+\\$)?[\\d.]*[df]")

    /** The game puts nothing in but texts, and reads `%d` and `%.1f` in any file as `%s`. */
    fun asRead(text: String) = if ('%' in text) NUMBER.replace(text, "%$1s") else text

    /** With this in a line of its own, texts are written as in JSON. */
    private const val ESCAPES = "#PARSE_ESCAPES"

    /** @param blanks gets those of each text that has any */
    fun read(file: String, blanks: MutableMap<String, Blanks> = HashMap()): Map<String, String> {
        val lines = file.removePrefix("\uFEFF").split('\n', '\r')
        val hasEscapes = lines.any { it.trim().equals(ESCAPES, ignoreCase = true) }
        val found = HashMap<String, String>()
        for (line in lines) {
            val end = line.indexOf('=')
            if (end < 0 || line.trimStart().startsWith('#')) continue
            val key = line.substring(0, end).trim()
            val written = line.substring(end + 1)
            val text = written.trim()
            found[key] = if (hasEscapes) unescaped(text) else text
            if (text.length < written.length && text.isNotEmpty()) {
                val from = written.indexOf(text)
                blanks[key] = Blanks(written.substring(0, from), written.substring(from + text.length))
            }
        }
        return found
    }

    private fun unescaped(text: String): String = try {
        Json.read("\"$text\"") as String
    } catch (plain: JsonError) {
        text
    }
}
