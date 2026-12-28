package gg.moru.mangchi.core

import java.util.function.UnaryOperator

/**
 * A text of a FancyMenu layout. Between its words it has placeholders, lines and Markdown, and what is translated are
 * the sentences between those, each for itself. Links and colours are within a sentence, as tags that go where its
 * words go. The app cuts at the same places.
 */
object MenuText {
    /** What a button, a tooltip or a title says. */
    @JvmStatic
    fun translated(text: String, by: UnaryOperator<String>) = translated(text, PLAIN, by)

    /** @param by says what it is given where it knows nothing better */
    @JvmStatic
    fun translatedMarkdown(text: String, by: UnaryOperator<String>): String {
        val translation = translated(text, MARKDOWN, by)
        // An element may have Markdown turned off, and then "- " is no list.
        return if (translation == text) translated(text, by) else translation
    }

    /** The same whether it comes from the file, where a new line is written out, or from the menu, where it is one. */
    @JvmStatic
    fun lines(text: String): String = text.replace(NEW_LINE, "\n").replace("%%!serialized_property_newline!%%", "\n")

    /**
     * Whether a translation somebody has made of the whole text can stand for it: it may put the values, links and
     * pictures in another order and have other lines and colours, but brings none of its own.
     */
    fun isLike(text: String, translation: String) = values(lines(text)) == values(lines(translation))

    private fun values(text: String): List<String> {
        val values = ArrayList<String>()
        var at = 0
        while (at < text.length) {
            val (from, end) = next(text, at, MARKDOWN) ?: break
            val mark = text.substring(from, end)
            if (!FORM.matches(mark)) values += mark
            at = end
        }
        return values.sorted()
    }

    private fun translated(text: String, marks: Regex, by: UnaryOperator<String>): String {
        var at = 0
        var end = text.trimEnd().length
        val quote = text.indexOfFirst { !it.isWhitespace() }
        if (end - quote >= 2 && text[quote] in "'\"" && text[end - 1] == text[quote]) {
            at = quote + 1
            end--
            if (isCommand(text.substring(at, end))) return text
        }
        val inner = text.substring(0, end)
        val out = StringBuilder()
        var done = 0
        fun put(from: Int, to: Int, said: String) {
            out.append(text, done, from).append(said)
            done = to
        }
        while (at < end) {
            val within = ArrayList<Mark>()
            val emphasis = HashSet<String>()
            var mark = next(inner, at, marks)
            while (mark != null) {
                within += style(inner, mark, emphasis)?.let(::listOf) ?: link(inner, mark, marks) ?: break
                mark = next(inner, within.last().end, marks)
            }
            for (sentence in Sentence.all(inner, at, mark?.first ?: end, within)) {
                val said = known(sentence.text, by)
                if (said != null) put(sentence.from, sentence.to, Sentence.written(said))
                // A translation from before colours and links were within a sentence has the pieces between them.
                else for ((from, to) in sentence.pieces) known(inner.substring(from, to), by)?.let { put(from, to, it) }
            }
            at = mark?.second ?: end
        }
        return if (done == 0) text else out.append(text, done, text.length).toString()
    }

    /** Null when there is no translation, and for one that brings links or values of its own. */
    private fun known(text: String, by: UnaryOperator<String>): String? {
        val said = by.apply(text)
        if (said == text) return null
        val own = values(lines(text)).toMutableList()
        return said.takeIf { values(lines(it)).all(own::remove) }
    }

    private enum class Kind { STYLE, STYLE_END, LINK, LINK_END }

    /** What is within a sentence; [link] is where the link leads that begins here. */
    private class Mark(val from: Int, val end: Int, val kind: Kind, val link: String = "") {
        val isStyle get() = kind == Kind.STYLE || kind == Kind.STYLE_END
    }

    /** A colour or an emphasis. [emphasis] has those that have begun. */
    private fun style(text: String, mark: Pair<Int, Int>, emphasis: MutableSet<String>): Mark? {
        val what = text.substring(mark.first, mark.second)
        val ends = when {
            what.startsWith("&") || what.startsWith("\u00A7") || what.startsWith("%#") -> what in RESETS
            what.all { it in "*_~+" } -> !emphasis.add(what) && emphasis.remove(what)
            else -> return null
        }
        return Mark(mark.first, mark.second, if (ends) Kind.STYLE_END else Kind.STYLE)
    }

    /** A link with nothing but words and their colours in its brackets. */
    private fun link(text: String, bracket: Pair<Int, Int>, marks: Regex): List<Mark>? {
        val from = bracket.first
        if (text[from] != '[' || closing(text, from, '[', ']')?.let { text.startsWith("(", it) } != true) return null
        val within = ArrayList<Mark>()
        val emphasis = HashSet<String>()
        var mark = next(text, from + 1, marks)
        while (mark != null) {
            val style = style(text, mark, emphasis)
            if (style == null) {
                val isEnd = text.startsWith("](", mark.first) && text[mark.second - 1] == ')'
                if (!isEnd) return null
                val target = text.substring(mark.first + 2, mark.second - 1)
                return listOf(Mark(from, from + 1, Kind.LINK, target)) + within + Mark(mark.first, mark.second, Kind.LINK_END)
            }
            within += style
            mark = next(text, style.end, marks)
        }
        return null
    }

    /** Words between two marks that end a sentence, with those in it as the app has written them down. */
    private class Sentence(val from: Int, val to: Int, val text: String, val pieces: List<Pair<Int, Int>>) {
        companion object {
            private val KEEP = Regex("<md-keep raw=\"([^\"]*)\"/>")
            private val LINK = Regex("<md-link to=\"([^\"]*)\">((?:(?!</?md-link).)*)</md-link>")
            private val LOOSE = Regex("</?md-link[^>]*>")
            private val SPECIAL = Regex("[&\"<>{}%\u00A7$\\\\]")
            private val ENTITY = Regex("&#([0-9]{1,5});")

            private fun escaped(raw: String) = SPECIAL.replace(raw) { "&#${it.value[0].code};" }
            private fun raw(escaped: String) = ENTITY.replace(escaped) { it.groupValues[1].toInt().toChar().toString() }

            fun written(translation: String): String {
                val links = LINK.replace(translation) { "[${it.groupValues[2]}](${raw(it.groupValues[1])})" }.replace(LOOSE, "")
                return KEEP.replace(links) { raw(it.groupValues[1]) }
            }

            fun all(text: String, from: Int, to: Int, marks: List<Mark>): List<Sentence> {
                if (pieces(text, from, to, outside(marks)).isNotEmpty()) return listOf(of(text, from, to, marks))
                // Links with nothing around them, one beside the other.
                return marks.indices.filter { marks[it].kind == Kind.LINK }.mapNotNull { start ->
                    val end = (start until marks.size).first { marks[it].kind == Kind.LINK_END }
                    val within = marks.subList(start + 1, end)
                    if (pieces(text, marks[start].end, marks[end].from, within).isEmpty()) null
                    else of(text, marks[start].end, marks[end].from, within)
                }
            }

            /** [marks] with each link as one of them. */
            private fun outside(marks: List<Mark>): List<Mark> {
                val all = ArrayList<Mark>()
                for (mark in marks) {
                    if (mark.kind == Kind.LINK_END) all += Mark(all.removeAt(all.indexOfLast { it.kind == Kind.LINK }).from, mark.end, Kind.LINK_END)
                    else if (mark.isStyle && all.lastOrNull()?.kind == Kind.LINK) continue
                    else all += mark
                }
                return all
            }

            private fun pieces(text: String, from: Int, to: Int, marks: List<Mark>): List<Pair<Int, Int>> =
                (listOf(from) + marks.map { it.end }).zip(marks.map { it.from } + to)
                    .map { (start, end) -> trimmed(text, start, end) }
                    .filter { (start, end) -> (start until end).any { text[it].isLetter() } }

            /** Without the marks at its ends that are not its own. */
            private fun of(text: String, from: Int, to: Int, marks: List<Mark>): Sentence {
                // Nothing for a mark to come between.
                pieces(text, from, to, marks).singleOrNull()?.let { (from, to) -> return Range(from to to, emptyList()).sentence(text) }
                val whole = Range(trimmed(text, from, to), marks)
                // What ends the colour before it and begins the one behind it.
                val own = whole.without(text, { it.kind == Kind.STYLE_END }, { it.kind == Kind.STYLE })
                // One colour for all of it is no matter of the sentence. More than one are, with those at its ends.
                val plain = own.without(text, Mark::isStyle, Mark::isStyle)
                return (if (plain.marks.any(Mark::isStyle)) own else plain).sentence(text)
            }

            private fun trimmed(text: String, from: Int, to: Int): Pair<Int, Int> {
                val words = text.substring(from, to)
                val start = from + words.length - words.trimStart().length
                return start to start + words.trim().length
            }
        }

        private class Range(val at: Pair<Int, Int>, val marks: List<Mark>) {
            fun without(text: String, first: (Mark) -> Boolean, last: (Mark) -> Boolean): Range {
                var (from, to) = at
                val left = ArrayDeque(marks)
                while (left.firstOrNull()?.let { it.from == from && first(it) } == true) from = trimmed(text, left.removeFirst().end, to).first
                while (left.lastOrNull()?.let { it.end == to && last(it) } == true) to = trimmed(text, from, left.removeLast().from).second
                return Range(from to to, left)
            }

            fun sentence(text: String): Sentence {
                val (from, to) = at
                val out = StringBuilder()
                var done = from
                for (mark in marks) {
                    val raw = text.substring(mark.from, mark.end)
                    out.append(text, done, mark.from).append(
                        when {
                            mark.kind == Kind.LINK -> "<md-link to=\"${escaped(mark.link)}\">"
                            mark.kind == Kind.LINK_END -> "</md-link>"
                            // The app knows the game's own colours.
                            raw[0] != '%' && raw[0] in "&\u00A7" && raw.last() !in "xX" -> raw
                            else -> "<md-keep raw=\"${escaped(raw)}\"/>"
                        },
                    )
                    done = mark.end
                }
                return Sentence(from, to, out.append(text, done, to).toString(), if (marks.isEmpty()) emptyList() else pieces(text, from, to, marks))
            }
        }
    }

    /** Where the first mark from [from] on begins, and where what belongs to it ends. */
    private fun next(text: String, from: Int, marks: Regex): Pair<Int, Int>? {
        if (from == 0 || text[from - 1] in "\r\n" || text.startsWith(NEW_LINE, from - NEW_LINE.length)) {
            val line = LINE_END.find(text, from)?.range?.first ?: text.length
            if (line > from && isCommand(text.substring(from, line))) return from to line
            if (marks === MARKDOWN) LINE_START.matchAt(text, from)?.let { return from to it.range.last + 1 }
        }
        val mark = marks.find(text, from) ?: return null
        val start = mark.range.first
        val end = mark.range.last + 1
        val what = mark.value
        return start to when {
            what == "{" || what == "\${" -> closing(text, end - 1, '{', '}') ?: text.length
            what == "[" || what == "![" -> {
                val close = closing(text, end - 1, '[', ']')
                when {
                    close == null -> text.length
                    // Of a picture nobody sees the words.
                    what == "![" && text.startsWith("(", close) -> closing(text, close, '(', ')') ?: text.length
                    text.startsWith("!", end) -> close
                    else -> end
                }
            }
            // Where a link leads to, behind the words for it.
            what == "]" && text.startsWith("(", end) -> closing(text, end, '(', ')') ?: text.length
            what[0] == '`' -> text.indexOf(what, end).let { if (it < 0) text.length else it + what.length }
            what[0].isAsciiLetterOrDigit() && ('.' in what || "://" in what || what.startsWith("mailto:")) -> endOfLink(text, start)
            else -> end
        }
    }

    private fun Char.isAsciiLetterOrDigit() = this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9'

    /** `/spawn`, and `[source:local]/config/…`, which is a file. */
    private fun isCommand(line: String): Boolean {
        val text = line.trim()
        return text.startsWith("[source:") || text.length > 1 && text[0] == '/' && (text[1] in 'a'..'z' || text[1] in 'A'..'Z')
    }

    private fun endOfLink(text: String, from: Int): Int {
        var open = 0
        for (at in from until text.length) {
            when (val next = text[at]) {
                '(' -> open++
                ')' -> if (open-- == 0) return at
                '<', '>', '[', ']', '{', '}', '"', '\'' -> return at
                '%' -> if (text.startsWith(NEW_LINE, at)) return at
                else -> if (next.isWhitespace()) return at
            }
        }
        return text.length
    }

    /** Behind what closes the bracket at [from]; one in quotes within braces, as in a placeholder, does not count. */
    private fun closing(text: String, from: Int, open: Char, close: Char): Int? {
        var depth = 0
        var isQuoted = false
        var at = from
        while (at < text.length) {
            when (text[at]) {
                '\\' -> at++
                '"' -> if (open == '{') isQuoted = !isQuoted
                open -> if (!isQuoted) depth++
                close -> if (!isQuoted && --depth == 0) return at + 1
            }
            at++
        }
        return null
    }

    private const val NEW_LINE = "%n%"
    private val RESETS = setOf("&r", "&R", "\u00A7r", "\u00A7R", "%#%")
    private val LINE_END = Regex("[\r\n]|%n%")
    private val LINE_START = Regex("[ \t]*(?:#{1,3}|[>+*~\\-]|[0-9]+[.)])[ \t]+")

    /** Marks that only say how something looks. */
    private val FORM = Regex("[\\s*_~#>+|;^\\[\\]\\p{Cc}\\p{Cf}-]*(?:[0-9]+[.)][ \t]+)?|\\\\.?|[\u00A7&].*|%#.*")

    private const val REST = "[^\\s<>\\[\\]{}()\"']"
    private const val PLAIN_MARKS =
        // $$variables, %placeholders% and what Java puts values in for
        "%![ns]!%|\\$\\$[\\p{L}\\p{N}_.:-]+|%[a-zA-Z_][a-zA-Z0-9_-]*(?::[^%\r\n]*)?%|%#(?:[0-9a-fA-F]{6}|[A-Za-z]+)?%|%!![a-zA-Z0-9_.:/-]*%" +
            // links, and names such as minecraft:stone; with a limit, or one endless word holds up the game
            "|(?i:(?:[a-z][a-z0-9+.-]{0,30}://|mailto:|www\\.)$REST+)|(?i:\\b(?:[a-z0-9][a-z0-9_-]{0,63}\\.){1,20}[a-z]{2,}(?:[/?:#]$REST*)?)" +
            "|\\b[a-z0-9_.-]{1,100}:[a-z0-9_./-]+" +
            "|\\$\\([^)]*\\)|\\$?\\{|\\}|\\[|\\]|`+|[\u00A7&](?:#[0-9a-fA-F]{6}|[0-9a-fA-Fk-oK-OrRxX])" +
            "|\\\\[nrt\\\\\"'{}\\[\\]()`*_#+\\-.!|>~^]?|</?[a-zA-Z][^<>\r\n]*>|[\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}]" +
            "|%(?:\\d+\\$)?[sdfxXobeEgGaAcChHn%]"
    private val PLAIN = Regex("(?U)$PLAIN_MARKS")
    private val MARKDOWN = Regex("(?U)\\^{3}|\\|+|\\*+|_+|\\+{2}|~+|;{2,}|-{3,}|!\\[|$PLAIN_MARKS")
}
