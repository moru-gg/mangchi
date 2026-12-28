package gg.moru.mangchi.core

import java.util.regex.Pattern

/** What a part of a text is there for. Only [WORDS] are for somebody to write anew. */
enum class PieceKind {
    WORDS,

    /** The game puts something in: `%s`. */
    VALUE,

    /** The same with a number: `%d`, `%.1f`. */
    NUMBER,

    /** `%%`, which shows as one. */
    PERCENT,
    COLOR,

    /** Bold, italic and the like. */
    STYLE,

    /** From here on it is written as usual again. */
    END,

    /** The end of a line. A translation may have more of them or fewer. */
    BREAK,

    /** What follows is the name of an item. */
    ITEM,
    LINK,

    /** What a key is called. */
    KEY,
    PLAYER,

    /** Whatever else a mod makes something of. */
    TAG,
}

/** @property number which of the values it is, from 1 on; 0 for what is none */
class Piece @JvmOverloads constructor(val text: String, val kind: PieceKind, val number: Int = 0)

/** What a text lacks of what its English has, and what it has too much. */
class Unlike(val missing: List<Piece>, val tooMany: List<Piece>)

/**
 * Takes a text apart into its words and what stands between them for the game or a mod. The moru app keeps the same things
 * whole where it translates.
 */
object Pieces {
    /** All that is no word begins with one of these. */
    private const val SIGNS = "§&%\$/{<\\\n"

    // Anyone can hand on a file of texts, so no two parts of this may read the same character: that takes n² steps.
    private const val NAME = "[A-Za-z][\\w:.-]*"
    private val TOKEN = Pattern.compile(listOf(
        // The books of Patchouli have these two.
        "\\$\\([^()]*\\)|/\\$",
        // Of KubeJS, and `%player%`, before what looks like the beginning of a value.
        "\\$\\{[^{}]*}",
        "%[A-Za-z_]{3,}%",
        "%(?:\\d+\\$)?[-#+,(<]*\\d*(?:\\.\\d+)?[sdfxXobeEgGaAcChHn%]",
        "[§&](?:#[0-9a-fA-F]{6}|[0-9a-fk-orA-FK-OR])",
        "\\{[^{}]+}",
        // `<b>`, `</b>`, `<#FF0000>`, `<font color="red">`, `<br />`. Any other words between these are words.
        "<(?:[A-Za-z]|[^<>\\s\\p{L}])[^<>\\s]*>",
        "<$NAME(?:\\s+$NAME\\s*=\\s*(?:\"[^\"<>]*\"|'[^'<>]*'|[^\\s<>\"']+))+\\s*/?>",
        "<$NAME\\s*/>",
        "\\\\[nrt]|\n",
    ).joinToString("|"))
    private val INDEX = Regex("^%(\\d+)\\$")
    private const val NUMBERS = "dfxXobeEgGaA"
    private val BULLET = Regex("li\\d?")
    private val STYLES = setOf("k", "l", "m", "n", "o", "obf", "bold", "strike", "italic", "italics", "underline")

    /** In their order. Put behind each other they are [text] again. */
    @JvmStatic
    fun of(text: String): List<Piece> {
        if (text.isEmpty()) return emptyList()
        if (text.none { it in SIGNS } || isShown(text)) return listOf(Piece(text, PieceKind.WORDS))
        val pieces = ArrayList<Piece>()
        val token = TOKEN.matcher(text)
        // Without a macro before it that is the end of a price: $5/$10.
        val hasMacros = "$(" in text
        var from = 0
        var at = 0
        var next = 1
        while (at < text.length) {
            if (text[at] !in SIGNS || text[at] == '/' && !hasMacros || !token.region(at, text.length).lookingAt()) {
                at++
                continue
            }
            if (at > from) pieces += Piece(text.substring(from, at), PieceKind.WORDS)
            val kind = kind(token.group())
            val isValue = kind == PieceKind.VALUE || kind == PieceKind.NUMBER
            // One without a number is the next.
            pieces += Piece(token.group(), kind, if (isValue) index(token.group()) ?: next++ else 0)
            at = token.end()
            from = at
        }
        if (from < text.length) pieces += Piece(text.substring(from), PieceKind.WORDS)
        return pieces
    }

    private fun index(value: String) = INDEX.find(value)?.groupValues?.get(1)?.toIntOrNull()

    /** `<unnamed>` alone is what a player reads. */
    private fun isShown(text: String): Boolean {
        val word = text.trim().removeSurrounding("<", ">")
        return word.length in 4..text.trim().length - 2 && word.all(Char::isLetter) && word != "reset" && word != "newline"
    }

    private fun kind(token: String): PieceKind = when {
        token == "%%" -> PieceKind.PERCENT
        token[0] == '%' && token.last() != '%' -> if (token.last() in NUMBERS) PieceKind.NUMBER else PieceKind.VALUE
        token[0] == '§' || token[0] == '&' -> when (token[1].lowercaseChar()) {
            'r' -> PieceKind.END
            in 'k'..'o' -> PieceKind.STYLE
            else -> PieceKind.COLOR
        }
        token == "/$" -> PieceKind.END
        token.startsWith("$(") -> macro(token.substring(2, token.length - 1))
        token[0] == '\\' || token == "\n" || token.startsWith("<br", ignoreCase = true) -> PieceKind.BREAK
        else -> token.trimStart('$', '{', '%', '<').lowercase().let { name ->
            when {
                "player" in name -> PieceKind.PLAYER
                name.startsWith("key") -> PieceKind.KEY
                name.startsWith("item") -> PieceKind.ITEM
                else -> PieceKind.TAG
            }
        }
    }

    /** `$(item)`, by what is between the brackets. */
    private fun macro(name: String) = when {
        name.isEmpty() || name == "reset" || name == "clear" || name == "nocolor" -> PieceKind.END
        name == "br" || name == "br2" || name == "2br" || name == "p" || BULLET.matches(name) -> PieceKind.BREAK
        name == "item" -> PieceKind.ITEM
        name == "playername" -> PieceKind.PLAYER
        name.startsWith("k:") -> PieceKind.KEY
        // `l:` leads somewhere, and `l` alone is bold.
        ':' in name || name[0] == '/' -> PieceKind.LINK
        name in STYLES -> PieceKind.STYLE
        else -> PieceKind.COLOR
    }

    /** The text of [pieces], of which some may stand somewhere else than they did. */
    @JvmStatic
    fun join(pieces: List<Piece>): String {
        var next = 1
        val areInOrder = pieces.all { it.number == 0 || index(it.text) != null || it.number == next++ }
        return pieces.joinToString("") {
            if (areInOrder || it.number == 0 || index(it.text) != null) it.text else "%${it.number}$" + it.text.substring(1)
        }
    }

    /** @return null when [text] may stand for [source] */
    @JvmStatic
    fun unlike(source: String, text: String): Unlike? =
        if (source.none { it in SIGNS } && text.none { it in SIGNS }) null else unlike(of(source), of(text))

    private fun unlike(source: List<Piece>, text: List<Piece>): Unlike? {
        val isFree = isRainbow(source) && text.all { piece -> !isCode(piece) || source.any { it.text == piece.text } }
        fun kept(pieces: List<Piece>) = pieces.filter { it.kind != PieceKind.WORDS && it.kind != PieceKind.BREAK && !(isFree && isCode(it)) }
        val missing = more(kept(source), kept(text))
        val tooMany = more(kept(text), kept(source))
        return if (missing.isEmpty() && tooMany.isEmpty()) null else Unlike(missing, tooMany)
    }

    /** Those of [pieces] that [others] don't have, or not as often. */
    private fun more(pieces: List<Piece>, others: List<Piece>): List<Piece> {
        // The same value in the same form, or the same letters.
        fun name(piece: Piece) = if (piece.number > 0) "${piece.number}${Lang.asRead(piece.text).last()}" else piece.text.lowercase()
        val left = HashMap<String, Int>()
        for (piece in others) left.merge(name(piece), 1, Int::plus)
        return pieces.filter { piece ->
            val count = left[name(piece)] ?: 0
            // A value may be said twice.
            if (piece.number == 0) left[name(piece)] = count - 1
            count <= 0
        }
    }

    private fun isCode(piece: Piece) = piece.kind != PieceKind.WORDS && piece.text[0] in "§&"

    /** Whether every letter or two has a color of its own. In another language there are other letters. */
    private fun isRainbow(pieces: List<Piece>): Boolean {
        val words = pieces.dropWhile { !isCode(it) }.filter { !isCode(it) }
        return words.size > 2 && words.all { piece -> piece.kind == PieceKind.WORDS && piece.text.count { !it.isWhitespace() } < 3 }
    }

    /** [text] for somebody to write a translation of [source] out of it, with all that this has and no more. */
    @JvmStatic
    fun begin(source: String, text: String): List<Piece> {
        val pieces = of(text)
        val unlike = unlike(of(source), pieces) ?: return pieces
        return pieces.filter { it !in unlike.tooMany } + unlike.missing
    }

    /** As the game has to get it. With a sign for percent beside values it shows nothing but the text as it is written, so that is doubled there. */
    internal fun readable(source: String, text: String): String {
        val isFormat = "%%" in source || Slots.of(source).isNotEmpty()
        return Lang.asRead(if (isFormat && !Slots.hasLoose(source)) Slots.doubled(text) else text)
    }
}
