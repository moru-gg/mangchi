package gg.moru.mangchi.core

/** What is read is not JSON, or more of it than anyone has a reason to send. */
class JsonError(message: String) : Exception(message)

/**
 * Reads JSON into maps, lists, strings, numbers, booleans and null.
 *
 * @param lenient the way the game reads mods' language files, with comments and bare words. What it does not
 *     take, such as a comma after the last line, is an error here too: then the game has nothing of that file
 * @param isJson5 with that comma as well
 */
internal class Json private constructor(private val text: String, private val lenient: Boolean, private val isJson5: Boolean = false) {
    private var at = 0
    private var left = MOST_VALUES

    private fun document(): Any? {
        if (text.startsWith('\uFEFF')) at++
        val value = value(0)
        space()
        if (at < text.length) fail("something after the end")
        return value
    }

    private fun value(depth: Int): Any? {
        if (depth > DEEPEST) fail("too deep")
        if (--left < 0) fail("too much")
        space()
        return when (val next = peek()) {
            '{' -> table(depth)
            '[' -> list(depth)
            '"' -> string('"')
            '\'' -> if (lenient) string('\'') else fail("a value")
            else -> if (next == NOTHING) fail("the end came early") else word()
        }
    }

    private fun table(depth: Int): Map<String, Any?> {
        val values = LinkedHashMap<String, Any?>()
        at++
        space()
        if (take('}')) return values
        while (true) {
            space()
            if (isJson5 && take('}')) return values
            val name = when (peek()) {
                '"' -> string('"')
                '\'' -> if (lenient) string('\'') else fail("a name")
                else -> if (lenient) bare().ifEmpty { fail("a name") } else fail("a name")
            }
            space()
            if (!take(':') && !(lenient && take('='))) fail("a colon")
            values[name] = value(depth + 1)
            space()
            if (take('}')) return values
            if (!take(',') && !(lenient && take(';'))) fail("a comma")
        }
    }

    private fun list(depth: Int): List<Any?> {
        val values = ArrayList<Any?>()
        at++
        space()
        if (take(']')) return values
        while (true) {
            space()
            if (lenient && take(']')) return values
            values.add(value(depth + 1))
            space()
            if (take(']')) return values
            if (!take(',') && !(lenient && take(';'))) fail("a comma")
        }
    }

    private fun string(quote: Char): String {
        val from = ++at
        while (at < text.length) {
            val next = text[at]
            if (next == quote) return text.substring(from, at++)
            if (next == '\\') return escaped(quote, StringBuilder(text.substring(from, at)))
            if (next < ' ' && !lenient) fail("a line break in a string")
            at++
        }
        fail("a string without an end")
    }

    private fun escaped(quote: Char, out: StringBuilder): String {
        while (at < text.length) {
            val next = text[at++]
            if (next == quote) return out.toString()
            if (next != '\\') {
                if (next < ' ' && !lenient) fail("a line break in a string")
                out.append(next)
                continue
            }
            if (at == text.length) break
            when (val code = text[at++]) {
                'n' -> out.append('\n')
                't' -> out.append('\t')
                'r' -> out.append('\r')
                'b' -> out.append('\b')
                'f' -> out.append('\u000C')
                'u' -> {
                    if (at + 4 > text.length) fail("half a character")
                    val digits = text.substring(at, at + 4)
                    if (digits.any { Character.digit(it, 16) < 0 }) fail("half a character")
                    out.append(digits.toInt(16).toChar())
                    at += 4
                }
                '"', '\\', '/' -> out.append(code)
                else -> if (isJson5 || lenient && (code == '\'' || code == '\n')) out.append(code) else fail("an unknown escape")
            }
        }
        fail("a string without an end")
    }

    private fun word(): Any? {
        val word = bare()
        return when (word) {
            "true" -> true
            "false" -> false
            "null" -> null
            "" -> fail("a value")
            else -> word.toLongOrNull() ?: word.toDoubleOrNull() ?: if (lenient) word else fail("a value")
        }
    }

    private fun bare(): String {
        val from = at
        while (at < text.length && text[at] !in ENDS && text[at] > ' ') at++
        return text.substring(from, at)
    }

    private fun space() {
        while (at < text.length) {
            val next = text[at]
            when {
                next == ' ' || next == '\n' || next == '\r' || next == '\t' -> at++
                lenient && next == '#' -> skipLine()
                lenient && text.startsWith("//", at) -> skipLine()
                lenient && text.startsWith("/*", at) -> {
                    val end = text.indexOf("*/", at + 2)
                    at = if (end < 0) text.length else end + 2
                }
                else -> return
            }
        }
    }

    private fun skipLine() {
        while (at < text.length && text[at] != '\n') at++
    }

    private fun peek() = if (at < text.length) text[at] else NOTHING

    private fun take(wanted: Char): Boolean {
        val there = peek() == wanted
        if (there) at++
        return there
    }

    private fun fail(what: String): Nothing = throw JsonError("$what at $at")

    companion object {
        private const val NOTHING = '\u0000'
        private const val ENDS = "{}[]:,;=#/\\"
        private const val DEEPEST = 64
        private const val MOST_VALUES = 4_000_000

        fun read(text: String): Any? = Json(text, false).document()

        fun readLenient(text: String): Any? = Json(text, true).document()

        fun readJson5(text: String): Any? = Json(text, true, true).document()

        fun write(value: Any?, out: StringBuilder) {
            when (value) {
                null, is Number, is Boolean -> out.append(value.toString())
                is Map<*, *> -> {
                    out.append('{')
                    var first = true
                    for ((name, inner) in value) {
                        if (!first) out.append(',')
                        first = false
                        write(name.toString(), out)
                        out.append(':')
                        write(inner, out)
                    }
                    out.append('}')
                }
                is Collection<*> -> {
                    out.append('[')
                    var first = true
                    for (inner in value) {
                        if (!first) out.append(',')
                        first = false
                        write(inner, out)
                    }
                    out.append(']')
                }
                else -> quote(value.toString(), out)
            }
        }

        private fun quote(text: String, out: StringBuilder) {
            out.append('"')
            for (char in text) {
                when {
                    char == '"' || char == '\\' -> out.append('\\').append(char)
                    char == '\n' -> out.append("\\n")
                    char < ' ' || char == '\u2028' || char == '\u2029' ->
                        out.append("\\u").append(Integer.toHexString(char.code + 0x10000).substring(1))
                    else -> out.append(char)
                }
            }
            out.append('"')
        }
    }
}
