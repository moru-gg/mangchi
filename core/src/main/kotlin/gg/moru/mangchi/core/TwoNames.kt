package gg.moru.mangchi.core

import java.util.Locale

/**
 * A name with the English one behind it. The moru app writes the same into a resource pack that is in two languages, so
 * which row is a name, and which one gets it, is what `output/bilingual.rs` there says.
 */
object TwoNames {
    /** @return null for a name that says no more with the English one, or has no place for it */
    @JvmStatic
    fun of(english: String, said: String): String? {
        if (english.isBlank() || said.isBlank()) return null
        if (TAKEN.containsMatchIn(english) || TAKEN.containsMatchIn(said)) return null
        val own = said.trimEnd()
        val name = english.trim().replace(BLANKS, " ")
        val length = name.codePointCount(0, name.length)
        return when {
            length !in SHORTEST..LONGEST || length + 3 + own.codePointCount(0, own.length) > LONGEST_IN_ALL -> null
            name.none(Char::isLetter) || name.last() in ENDS || name.any { it in COMMAS } || name.count { it == ' ' } >= MOST_WORDS -> null
            own.trim().replace(BLANKS, " ").equals(name, ignoreCase = true) -> null
            else -> "$own ($name)"
        }
    }

    /** Whether the row with this key is one: that of `item.create.wrench` is, that of `item.create.wrench.tooltip` or of `item.unbreakable` is not. */
    @JvmStatic
    fun isName(key: String): Boolean {
        // Most rows that are asked for are no names.
        val kind = key.indexOfAny(ENDS_OF_PART)
        if (kind < 0 || key.substring(0, kind).lowercase(Locale.ROOT) !in KINDS) return false
        val all = key.lowercase(Locale.ROOT).split(*ENDS_OF_PART).filter { it.isNotEmpty() }
        // Until 1.12 a name ends in it, `item.book.name`, and what stands before is the thing itself.
        val isOld = all.size > 2 && all.last() == "name"
        val parts = if (isOld) all.dropLast(1) else all
        if (parts.size < 2 || !isOld && parts.size == 2 && parts[0] in OF_A_MOD) return false
        for ((i, part) in parts.withIndex().drop(1)) {
            val word = part.replace(NUMBERS, "")
            val last = word.substring(word.lastIndexOfAny(BETWEEN) + 1)
            if (word in PROSE || last in PROSE || i < parts.size - 1 && (word in BOOKS || last in BOOKS)) return false
        }
        return true
    }

    private val ENDS_OF_PART = charArrayOf('.', '/', ':')
    private const val SHORTEST = 3
    private const val LONGEST = 32
    private const val LONGEST_IN_ALL = 64
    private const val MOST_WORDS = 5

    private val KINDS = setOf(
        "biome", "block", "chemical", "dimension", "effect", "enchantment", "entity", "fluid", "fluid_type", "gas", "item", "mob_effect", "potion",
        "structure", "tile",
    )

    /** These say whose they are in every version. */
    private val OF_A_MOD = setOf("block", "entity", "item", "tile")
    private val PROSE = setOf(
        "body", "chapter_subtitle", "comment", "desc", "descr", "description", "descriptions", "detail", "details", "flavor", "flavour",
        "help", "hint", "info", "line", "lore", "message", "msg", "note", "para", "paragraph", "quest_desc", "quest_subtitle", "subtitle",
        "subtitles", "summary", "text", "tooltip", "tooltips", "warning",
    )
    private val BOOKS = setOf(
        "book", "books", "chapter", "chapters", "entries", "entry", "guide", "guides", "journal", "lexicon", "manual", "manuals", "page",
        "pages", "patchouli", "tome", "tomes",
    )

    /** `tooltip_3`, `lore[1]` */
    private val NUMBERS = Regex("(?:\\[\\d+])*(?:[ _-]*\\d+)?(?:\\[\\d+])*$")
    private val BETWEEN = charArrayOf('_', '-', ' ')
    private val BLANKS = Regex("\\s+")
    private const val ENDS = ".:!?。！？…"
    private const val COMMAS = ",、，；;"

    /** Has brackets of its own already, or something that is no word: a value, a color, a tag. */
    private val TAKEN = Regex(
        "[()\\[\\]（）【】{]|%(?:\\d+\\$)?[a-zA-Z%]|[&§](?:#[0-9a-fA-F]{6}|[0-9a-fk-orA-FK-OR])|<[^>\\s]+>|\\$\\(|\\\\[nrt]",
    )
}
