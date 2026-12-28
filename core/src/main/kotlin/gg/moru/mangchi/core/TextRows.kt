package gg.moru.mangchi.core

import java.io.InputStream
import java.util.concurrent.CompletableFuture

/** What a text is there for, as far as its key tells. */
enum class TextKind { ITEM, BLOCK, TOOLTIP, SCREEN, QUEST, BOOK, CODE, OTHER }

/**
 * A text of the game.
 *
 * @property mod whose it is; `minecraft` for the game's own, and nothing for the modpack's
 * @property shown what the game shows for it now
 * @property credit the translation on the site it comes from, when that is known
 * @property translation what it says when nobody has changed it by hand; null when that is the English
 */
class TextRow internal constructor(
    val key: String, val mod: String, val kind: TextKind, val source: String, val shown: String, val isTranslated: Boolean, val credit: Credit?,
    val translation: String?,
) {
    constructor(key: String, mod: String, kind: TextKind, source: String, shown: String, isTranslated: Boolean, credit: Credit?) :
        this(key, mod, kind, source, shown, isTranslated, credit, shown.takeIf { it != source })

    /** Whether it is the name of something that one can hold. */
    internal val isThing get() = kind == TextKind.ITEM || kind == TextKind.BLOCK

    /** Whether it is written in code or in a file of the modpack. The game is not asked for those. */
    internal val isWritten get() = key.startsWith(Join.IN_CODE)

    internal fun with(text: String) = TextRow(key, mod, kind, source, text, true, credit, translation)
}

/** All texts of the game that runs, to be looked through and to be found by what is on the screen. */
class TextRows(rows: List<TextRow>) {
    /** What was given to whoever asked for these first, for all who ask again. */
    @Volatile
    var asked: CompletableFuture<TextRows> = CompletableFuture.completedFuture(this)

    /** Without what somebody has changed by hand. */
    private val rows = rows.toTypedArray()

    /** The same as the game shows them now. */
    @Volatile
    private var now: List<TextRow> = this.rows.asList()

    /** What has been changed by hand, with its place in [now]. */
    @Volatile
    private var changed: Map<Int, Shown> = emptyMap()

    /**
     * Gives the texts of the modpack that were drawn of late. No file is known to have some of them, as those that a script
     * has put together, so this is asked when somebody points at one that is not among these.
     */
    internal var seen: () -> List<TextRow> = { emptyList() }

    /** All that it has given so far. */
    @Volatile
    private var late: TextRows? = null

    /** What [show] was given last. */
    private var own: Map<String, String> = emptyMap()

    /** As the game shows them now, always in the same order. After a change it is another list. */
    @Volatile
    var all: List<TextRow> = now
        private set

    private class Shown(val row: TextRow, val lines: List<Line>)

    private val keys = Register(rows.size)
    private val sources = Register(rows.size)

    /** Whole texts and whole lines without a value in them, in both languages. */
    private val said = Register(rows.size * 2)

    /** Lines with values, each by one word that has to be there. */
    private val frames = Register(rows.size / 4)

    /** All words of the lines that may be broken off somewhere. */
    private val words = Register(rows.size * 2)

    init {
        this.rows.forEachIndexed { at, row ->
            keys.add(mixed(row.key.hashCode()), at)
            sources.add(place(row), at)
            val lines = lines(row.shown)
            sayings(row.shown, lines) { said.add(it, at) }
            if (row.shown != row.source) sayings(row.source, lines(row.source)) { said.add(it, at) }
            for (line in lines) {
                if (line.hasValues) line.mark()?.let { frames.add(it, at) }
                if (line.isLong) line.words { word, _ -> words.add(word, at) }
            }
        }
        for (register in listOf(keys, sources, said, frames, words)) register.close()
    }

    private fun place(row: TextRow) = mixed(31 * row.source.hashCode() + row.mod.hashCode())

    private inline fun sayings(text: String, lines: List<Line>, say: (Int) -> Unit) {
        for (line in lines) if (!line.hasValues) say(saying(line.parts[0]))
        // A mod may put it all into one, and in a quest `R&D` has no color in it.
        if (lines.size > 1 && lines.none { it.hasValues }) say(saying(lines.joinToString(" ") { it.parts[0] }))
        if ('&' in text) say(saying(text))
    }

    private fun at(key: String): Int {
        keys.each(mixed(key.hashCode())) { if (rows[it].key == key) return it }
        return -1
    }

    operator fun get(key: String): TextRow? = at(key).let { if (it < 0) late?.get(key) else now[it] }

    /** Those of the same mod with the same English, and [row] itself. */
    fun same(row: TextRow): List<TextRow> {
        val all = now
        val same = ArrayList<TextRow>()
        sources.each(place(row)) { if (rows[it].source == row.source && rows[it].mod == row.mod) same += all[it] }
        return same.ifEmpty { listOf(row) }
    }

    /** The game shows these over what the translations have, by their keys, and nothing else any more. */
    @Synchronized
    fun show(own: Map<String, String>) {
        this.own = own
        val last = changed
        val now = HashMap<Int, Shown>()
        for ((key, text) in own) {
            val at = at(key)
            if (at >= 0) now[at] = last[at]?.takeIf { it.row.shown == text } ?: Shown(rows[at].with(text), lines(text))
        }
        val next = this.now.toTypedArray()
        for (at in last.keys) next[at] = rows[at]
        for ((at, shown) in now) next[at] = shown.row
        changed = now
        this.now = next.asList()
        late?.show(own)
        all = this.now + late?.now.orEmpty()
    }

    /** @return whether [seen] has more than before */
    @Synchronized
    private fun lookAgain(): Boolean {
        val known = late?.rows ?: emptyArray()
        val more = seen().filter { at(it.key) < 0 && late?.get(it.key) == null }
        if (more.isEmpty()) return false
        late = TextRows(known.asList() + more).also { it.show(own) }
        all = now + late!!.now
        return true
    }

    /**
     * Which texts these letters can be from: the whole of one, a line of it, or one with its values put in.
     *
     * @param near what else is drawn beside it, for the same mod is likelier
     * @param asked by which keys the game took its texts when it drew this, from [GameTexts.asked]
     * @return the likeliest first
     */
    @JvmOverloads
    fun find(drawn: String, near: Collection<String>, asked: List<String> = emptyList()): List<TextRow> {
        val text = withoutColors(drawn).trim()
        if (text.isEmpty()) return emptyList()
        val order = HashMap<Int, Int>()
        for (key in asked) at(key).let { if (it >= 0) order.putIfAbsent(it, order.size) }
        val found = points(text, order.keys)
        return ofSeen(text, found.values.maxOrNull() ?: 0) + sorted(found, mods(near, text), order)
    }

    /** Those that only [seen] knows, when they fit better than all others. */
    private fun ofSeen(text: String, best: Int): List<TextRow> {
        if (best >= WHOLE) return emptyList()
        do {
            val late = late ?: continue
            val found = late.points(text, emptySet())
            if (found.values.any { it > best }) return late.sorted(found, emptyMap(), emptyMap())
        } while (lookAgain())
        return emptyList()
    }

    /** The places of all that it can be, and how likely each is. */
    private fun points(text: String, asked: Set<Int>): Map<Int, Int> {
        val found = HashMap<Int, Int>()
        val changed = changed
        fun take(at: Int, points: Int) {
            // What says something else by now may still stand where nobody has looked again.
            val now = if (at in changed) points / 2 else points
            if (now > (found[at] ?: 0)) found[at] = now
        }
        whole(text, ::take)
        for ((at, shown) in changed) points(shown, text).let { if (it > (found[at] ?: 0)) found[at] = it }
        // Another text may say all of it by chance. And there is time for each of these, however common its words are.
        if (asked.none { (found[it] ?: 0) >= WHOLE }) {
            for (at in asked) rows[at].let { take(at, maxOf(points(lines(it.shown), it.mod, text), points(lines(it.source), it.mod, text))) }
        }
        if (found.values.none { it >= WHOLE }) {
            val begin = text.take(LONGEST)
            twoNames(begin, ::take)
            withValues(begin, ::take)
            pieces(begin, ::take)
            inside(begin, ::take)
        }
        return found
    }

    /** @param asked in which order they are likely, by their places */
    private fun sorted(found: Map<Int, Int>, likely: Map<String, Int>, asked: Map<Int, Int>): List<TextRow> {
        val all = now
        fun taken(at: Int) = when {
            at in asked -> ASKED
            asked.isNotEmpty() && rows[at].isWritten -> UNKNOWN
            else -> 0
        }
        return found.entries.sortedWith(
            compareByDescending<Map.Entry<Int, Int>> { it.value + taken(it.key) + minOf(NEAR, NEAR / 3 * (likely[rows[it.key].mod] ?: 0)) }
                .thenBy { asked[it.key] ?: asked.size }.thenBy { rows[it.key].kind }.thenBy { rows[it.key].key.length }.thenBy { it.key },
        ).take(MOST).map { all[it.key] }
    }

    /** What stands in [drawn] for the values of [row], by their numbers. */
    fun values(row: TextRow, drawn: String): Map<Int, String> {
        val text = withoutColors(drawn).trim()
        for (line in lines(row.shown)) {
            val values = line.values(text) ?: continue
            return line.numbers.zip(values).filter { it.first > 0 }.toMap()
        }
        return emptyMap()
    }

    /** How likely each mod is, by how many of these texts are its own and of few others. */
    private fun mods(near: Collection<String>, but: String): Map<String, Int> {
        val likely = HashMap<String, Int>()
        val mods = HashSet<String>()
        for (text in near.asSequence().filter { it != but }.take(MOST_NEAR)) {
            mods.clear()
            said.each(saying(withoutColors(text))) { if (mods.size < 4) mods += rows[it].mod }
            if (mods.size in 1..3) for (mod in mods) likely.merge(mod, if (mods.size == 1) 3 else 1, Int::plus)
        }
        return likely
    }

    private fun whole(text: String, take: (Int, Int) -> Unit) = said.each(saying(text)) { at ->
        val row = rows[at]
        if (row.shown == text || row.source == text) take(at, WHOLE + 10)
        else if (isSame(row.shown, text) || isSame(row.source, text)) take(at, WHOLE)
    }

    private fun isSame(text: String, drawn: String): Boolean {
        val lines = lines(text)
        return lines.any { !it.hasValues && areLettersSame(it.parts[0], drawn) } || areLettersSame(text, drawn) ||
            lines.size > 1 && areLettersSame(lines.joinToString(" ") { it.parts.joinToString("") }, drawn)
    }

    /** `렌치 (Wrench)`, where somebody wants to see both. */
    private fun twoNames(text: String, take: (Int, Int) -> Unit) {
        val cut = text.lastIndexOf(" (")
        if (cut < 1 || !text.endsWith(")")) return
        val english = text.substring(cut + 2, text.length - 1)
        said.each(saying(text.substring(0, cut))) { if (areLettersSame(rows[it].source, english)) take(it, WHOLE) }
    }

    private fun withValues(text: String, take: (Int, Int) -> Unit) {
        val lists = ArrayList<IntArray>()
        Line(listOf(text), emptyList()).words { word, _ -> lists += frames.of(word) }
        text.firstOrNull { letter(it) != NONE }?.let { lists += frames.of(edge(it, FIRST)) }
        text.lastOrNull { letter(it) != NONE }?.let { lists += frames.of(edge(it, LAST)) }
        // A rare word tells more, and there is no time for all of them.
        lists.sortBy { it.size }
        tryAll(lists.asSequence().flatMap { it.asSequence() }, text, take)
    }

    private fun tryAll(places: Sequence<Int>, text: String, take: (Int, Int) -> Unit) {
        var room = MOST_READ
        for (at in places) {
            val shown = rows[at].shown
            room -= shown.length
            if (room < 0) return
            take(at, points(lines(shown), rows[at].mod, text))
        }
    }

    /** Longer texts of which this is a line that the game or a mod has broken off. */
    private fun pieces(text: String, take: (Int, Int) -> Unit) {
        val lists = ArrayList<IntArray>()
        Line(listOf(text), emptyList()).words { word, _ -> words.of(word).let { if (it.isNotEmpty()) lists += it } }
        lists.sortBy { it.size }
        // Those that have the most of its words. Of words that are everywhere two are enough.
        var room = MOST_LOOKED_AT
        val rare = lists.withIndex().takeWhile { (i, list) -> (i < 2 || list.size <= room).also { room -= list.size } }.map { it.value }
        val rows = IntArray(rare.sumOf { it.size })
        var size = 0
        for (list in rare) {
            list.copyInto(rows, size)
            size += list.size
        }
        rows.sort()
        val byCount = Array(rare.size + 1) { ArrayList<Int>() }
        var from = 0
        for (i in 1..size) if (i == size || rows[i] != rows[from]) {
            byCount[minOf(i - from, rare.size)] += rows[from]
            from = i
        }
        val most = byCount.indexOfLast { it.isNotEmpty() }
        tryAll((most downTo (most + 1) / 2).asSequence().flatMap { byCount[it].asSequence() }, text, take)
    }

    /** Names in a longer text, or several texts that a mod has put behind each other. */
    private fun inside(text: String, take: (Int, Int) -> Unit) {
        val all = letters(text)
        var from = 0
        while (from < text.length) {
            val first = letter(text[from])
            if (first == NONE || from > 0 && letter(text[from - 1]) != NONE && !isDense(first)) {
                from++
                continue
            }
            var hash = 0
            var count = 0
            var end = from
            var known = 0
            for (to in from until minOf(text.length, from + LONGEST_NAME)) {
                val c = letter(text[to])
                if (c == NONE) continue
                hash = 31 * hash + c.code
                count++
                val isWord = to + 1 == text.length || letter(text[to + 1]) == NONE
                // Behind a Korean word there may be more, as in 「렌치를」.
                val isEnd = if (count == 1) isWord && c > LATIN else isWord || isHangul(c) || isDense(c)
                if (isEnd && said.has(mixed(hash))) {
                    end = to + 1
                    known = count
                }
            }
            if (known > 0) {
                val part = text.substring(from, end)
                // Of other texts than names any two may stand beside each other in one that is none of these.
                val isSure = known * 2 > all || isApart(text, from, end)
                said.each(saying(part)) {
                    if ((isSure || rows[it].isThing) && (isSame(rows[it].shown, part) || isSame(rows[it].source, part))) take(it, INSIDE + SHARE * known / all)
                }
            }
            from = maxOf(end, from + 1)
        }
    }

    /** Whether there are only signs and numbers beside this part, or nothing. */
    private fun isApart(text: String, from: Int, end: Int): Boolean {
        fun isWord(beside: String, letter: Char?) = letter != null && letter.isLetter() && beside.none(Char::isDigit)
        val before = text.substring(0, from).trimEnd().takeLastWhile { !it.isWhitespace() }
        val behind = text.substring(end).trimStart().takeWhile { !it.isWhitespace() }
        return !isWord(before, before.lastOrNull()) && !isWord(behind, behind.firstOrNull())
    }

    /** How well a text of [mod] with these lines fits for [drawn]; 0 when it doesn't. */
    private fun points(lines: List<Line>, mod: String, drawn: String): Int = lines.maxOf { line ->
        val values = line.values(drawn)
        val share = line.share(drawn)
        when {
            values == null -> line.points(drawn)
            share == 0 -> 0
            values.all { isLikely(it, mod) } -> FILLED + share
            // Any words would do for `%s settings`.
            share > SHARE / 2 -> PART + share / 4
            else -> 0
        }
    }

    /** Whether [mod] would put this into a text: a number, or the name of something. */
    private fun isLikely(value: String, mod: String): Boolean {
        val text = value.trim()
        if (text.any(Char::isDigit) && text.count(Char::isLetter) <= SIGN_OF_UNIT) return true
        said.each(saying(text)) { at ->
            val row = rows[at]
            if ((row.isThing || row.mod == mod || row.mod == GAME) && (isSame(row.shown, text) || isSame(row.source, text))) return true
        }
        return false
    }

    /** The same for one that somebody has changed. */
    private fun points(changed: Shown, drawn: String): Int {
        val lines = changed.lines
        val whole = lines.any { !it.hasValues && areLettersSame(it.parts[0], drawn) }
        if (whole) return WHOLE + 10
        val best = points(lines, changed.row.mod, drawn)
        val name = lines.singleOrNull()?.takeIf { !it.hasValues }?.parts?.get(0).orEmpty()
        return if (best == 0 && letters(name) > 1 && drawn.contains(name.trim(), ignoreCase = true)) INSIDE + SHARE * letters(name) / letters(drawn) else best
    }

    /**
     * A line of a text as somebody reads it.
     *
     * @property parts what is written before, between and behind the values that go in
     * @property numbers which value goes in between; 0 for something that has a name instead
     */
    private class Line(val parts: List<String>, val numbers: List<Int>) {
        val hasValues get() = parts.size > 1
        val isLong get() = parts.sumOf { it.length } > SHORT

        /** Each word with its length. One that touches a value is only a part of a word. */
        inline fun words(word: (Int, Int) -> Unit) {
            for (i in parts.indices) {
                val part = parts[i]
                var hash = 0
                var length = 0
                var isWhole = i == 0
                var last = NONE
                for (at in 0..part.length) {
                    val c = if (at < part.length) letter(part[at]) else NONE
                    if (c != NONE && !isDense(c)) {
                        hash = 31 * hash + c.code
                        length++
                        last = NONE
                        continue
                    }
                    if (length > 0 && isWhole && (at < part.length || i == parts.lastIndex)) word(mixed(hash), length)
                    hash = 0
                    length = 0
                    isWhole = true
                    // Where there are no spaces, every second pair of letters stands for a word.
                    if (c != NONE && last != NONE) mixed(31 * last.code + c.code).let { if (it and 1 == 0) word(it, 2) }
                    last = c
                }
            }
        }

        /** What is in every text that is made of this one: its longest word, or the letter that it begins or ends with. Null when it is only values. */
        fun mark(): Int? {
            var mark: Int? = null
            var longest = 0
            words { word, length ->
                if (length > longest) {
                    longest = length
                    mark = word
                }
            }
            return mark ?: parts.last().lastOrNull { letter(it) != NONE }?.let { edge(it, LAST) } ?: parts.first().firstOrNull { letter(it) != NONE }?.let { edge(it, FIRST) }
        }

        /** What stands in [drawn] for each value; null when it is not made of this. */
        fun values(drawn: String): List<String>? {
            val first = parts.first().trimStart()
            val last = parts.last().trimEnd()
            val end = drawn.length - last.length
            if (!hasValues || end < first.length || !drawn.startsWith(first, ignoreCase = true) || !drawn.endsWith(last, ignoreCase = true)) return null
            val values = ArrayList<String>()
            var at = first.length
            for (i in 1 until parts.lastIndex) {
                val next = drawn.indexOf(parts[i], at, ignoreCase = true)
                if (next < 0 || next + parts[i].length > end) return null
                values += drawn.substring(at, next)
                at = next + parts[i].length
            }
            return values + drawn.substring(at, end)
        }

        /** How much of [drawn] is written here and not put in, up to [SHARE]. */
        fun share(drawn: String): Int = letters(drawn).let { all -> if (all == 0) 0 else SHARE * minOf(parts.sumOf(::letters), all) / all }

        /** How well [drawn] can be a part of this line that was broken off; 0 when it can't. */
        fun points(drawn: String): Int {
            val own = parts.sumOf(::letters)
            val all = letters(drawn)
            if (own == 0 || all == 0) return 0
            val covered = covered(drawn)
            // Some words that both have say nothing.
            if (covered < 2 || covered * 2 < all) return 0
            return PART + SHARE * covered / all * (3 * own + 2 * minOf(covered, own)) / (5 * own)
        }

        /** How many letters of [drawn] are written in this line, if it begins and ends anywhere in it. */
        private fun covered(drawn: String): Int {
            if (parts.any { it.contains(drawn, ignoreCase = true) }) return letters(drawn)
            if (!hasValues) return 0
            var most = 0
            for (i in parts.indices) {
                val part = parts[i]
                // It begins with the end of what is written here, or in the value before that.
                for (from in part.indices) {
                    if (part[from].equals(drawn[0], ignoreCase = true) && drawn.startsWith(part.substring(from), ignoreCase = true)) {
                        most = maxOf(most, letters(part.substring(from)) + behind(drawn, part.length - from, i + 1))
                        break
                    }
                }
                if (i > 0) most = maxOf(most, behind(drawn, 0, i))
            }
            return most
        }

        /** The same from [at] on, where a value is and part [next] comes after it. */
        private fun behind(drawn: String, at: Int, next: Int): Int {
            var from = at
            var letters = 0
            for (i in next until parts.size) {
                val found = drawn.indexOf(parts[i], from, ignoreCase = true)
                if (found < 0) {
                    val begun = (minOf(parts[i].length, drawn.length - from) downTo 1).firstOrNull { drawn.endsWith(parts[i].substring(0, it), ignoreCase = true) } ?: 0
                    return letters + letters(parts[i].substring(0, begun))
                }
                letters += letters(parts[i])
                from = found + parts[i].length
            }
            // Behind the last part is the end of the line.
            return if (from == drawn.length || parts.last().isEmpty()) letters else 0
        }
    }

    private companion object {
        /** All of a text or of a line, one with its values put in, one of which something is broken off, and one that is only a part of what is drawn. */
        const val WHOLE = 1000
        const val FILLED = 590
        const val PART = 500
        const val INSIDE = 100

        /** What is added at most for how much of it is written there, and for a mod whose texts stand beside it. */
        const val SHARE = 400
        const val NEAR = 90

        /**
         * What is added for a text that the game took for this frame: so much that a part of it is likelier than all of another one, but
         * a name that is only in there is not. And for one of which nobody can know whether it was taken.
         */
        const val ASKED = 500
        const val UNKNOWN = 100
        const val MOST = 20
        const val MOST_NEAR = 48
        const val MOST_LOOKED_AT = 8000

        /** In letters, for what is drawn at once and for what is looked at because of it. */
        const val LONGEST = 160
        const val MOST_READ = 12_000

        /** In letters, as in `1.5k`, `20 mB` and `3 s`. */
        const val SIGN_OF_UNIT = 3

        /** In letters. Nothing narrower is broken into lines. */
        const val SHORT = 8
        const val LONGEST_NAME = 64
        const val FIRST = 1
        const val LAST = 2
        const val NONE = '\u0000'
        const val LATIN = '\u024f'

        fun lines(text: String): List<Line> {
            val pieces = Pieces.of(text)
            if (pieces.size == 1 && pieces[0].kind == PieceKind.WORDS) return listOf(Line(listOf(text), emptyList()))
            val lines = ArrayList<Line>()
            var parts = ArrayList<String>()
            var numbers = ArrayList<Int>()
            val part = StringBuilder()
            fun end() {
                parts.add(part.toString())
                part.setLength(0)
            }
            for (piece in pieces) {
                when (piece.kind) {
                    PieceKind.WORDS -> part.append(piece.text)
                    PieceKind.PERCENT -> part.append('%')
                    PieceKind.BREAK -> {
                        end()
                        lines += Line(parts, numbers)
                        parts = ArrayList()
                        numbers = ArrayList()
                    }
                    PieceKind.VALUE, PieceKind.NUMBER, PieceKind.KEY, PieceKind.PLAYER -> {
                        end()
                        numbers.add(piece.number)
                    }
                    // `{0}` is a value too.
                    PieceKind.TAG -> if (piece.text[0] != '<') {
                        end()
                        numbers.add(0)
                    }
                    else -> Unit
                }
            }
            end()
            lines += Line(parts, numbers)
            return lines
        }

        fun withoutColors(text: String) = if ('§' in text) lines(text).joinToString("\n") { it.parts.joinToString("%s") } else text

        /** Small, or [NONE] for what is neither a letter nor a digit. */
        fun letter(c: Char): Char = when {
            c in 'a'..'z' || c in '0'..'9' || isHangul(c) -> c
            c in 'A'..'Z' -> c + 32
            c < '\u0080' || !Character.isLetterOrDigit(c) -> NONE
            else -> Character.toLowerCase(c)
        }

        fun isHangul(c: Char) = c in '\uac00'..'\ud7a3'

        /** Whether it is of a writing that has no spaces between its words: Thai and its neighbors, Japanese, Chinese. */
        fun isDense(c: Char) = c >= '\u0e00' && (c <= '\u0eff' || c in '\u1000'..'\u109f' || c in '\u1780'..'\u17ff' || c in '\u3040'..'\u9fff' && c !in '\u3130'..'\u318f' || c in '\uf900'..'\ufaff')

        fun letters(text: String) = text.count { letter(it) != NONE }

        /** Never below zero, and with every bit of [hash] in the upper ones. */
        fun mixed(hash: Int) = hash * -0x61c88647 ushr 1

        fun edge(c: Char, end: Int) = mixed(31 * letter(c).code + end)

        /** By its letters alone; what has none, by its signs. */
        fun saying(text: String): Int {
            var hash = 0
            for (c in text) letter(c).let { if (it != NONE) hash = 31 * hash + it.code }
            return mixed(if (hash == 0) text.trim().hashCode() else hash)
        }

        fun areLettersSame(one: String, other: String): Boolean {
            var i = 0
            var k = 0
            var hasAny = false
            while (true) {
                while (i < one.length && letter(one[i]) == NONE) i++
                while (k < other.length && letter(other[k]) == NONE) k++
                if (i == one.length || k == other.length) return i == one.length && k == other.length && (hasAny || one.trim() == other.trim())
                if (letter(one[i++]) != letter(other[k++])) return false
                hasAny = true
            }
        }
    }
}

/**
 * Where something is, by a hash of it. The places are sorted, so eight bytes for each are all this needs, and to look takes as
 * long as in a map.
 */
private class Register(expected: Int) {
    private var all = LongArray(maxOf(16, expected))
    private var size = 0
    private var starts = IntArray(0)
    private var shift = 0

    fun add(hash: Int, place: Int) {
        if (size == all.size) all = all.copyOf(size * 2)
        all[size++] = hash.toLong() shl 32 or place.toLong()
    }

    /** Nothing can be found before this. */
    fun close() {
        all = all.copyOf(size)
        all.sort()
        val bits = maxOf(1, 31 - Integer.numberOfLeadingZeros(maxOf(1, size)))
        shift = 31 - bits
        starts = IntArray((1 shl bits) + 1) { size }
        for (i in size - 1 downTo 0) starts[(all[i] ushr 32).toInt() ushr shift] = i
        for (i in starts.lastIndex - 1 downTo 0) starts[i] = minOf(starts[i], starts[i + 1])
    }

    inline fun each(hash: Int, action: (Int) -> Unit) {
        for (i in starts[hash ushr shift] until starts[(hash ushr shift) + 1]) if ((all[i] ushr 32).toInt() == hash) action(all[i].toInt())
    }

    fun has(hash: Int): Boolean {
        each(hash) { return true }
        return false
    }

    fun of(hash: Int): IntArray {
        var count = 0
        each(hash) { count++ }
        val places = IntArray(count)
        each(hash) { places[places.size - count--] = it }
        return places
    }
}

/** What the game reads its files from: mods, resource packs and itself. */
interface Packs {
    /** Those that there are files of. */
    val names: Set<String>

    /** All files that lie at [path] below one of [names]. */
    fun files(name: String, path: String): List<InputStream>
}

/** The texts in the game itself, for who changes them. */
interface GameTexts {
    /** Reads all of them, which takes longer than a frame and goes on beside the game. As long as somebody has them, it gives him the same again. */
    fun rows(): CompletableFuture<TextRows>

    /**
     * By which keys the game takes its texts to draw the next frame. What it draws doesn't say that, and mods have the same words
     * under several of them. Only on the game's thread.
     *
     * @param isInTooltip whether it is for something in a tooltip, or for what is beside all of them
     * @return the likeliest first; none when nobody can tell
     */
    fun asked(isInTooltip: Boolean): CompletableFuture<List<String>>
}

/** Changing texts by hand. Nothing of it is there before somebody has turned [Switch.TRANSLATOR] on. */
class Translator internal constructor(val edits: Edits, val texts: GameTexts)
