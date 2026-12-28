package gg.moru.mangchi.core

import java.util.function.UnaryOperator

/** What a modpack's files say in quests and menus: a plain text, or JSON as `/tellraw` takes it. */
object JsonText {
    /** @return [text] with every string somebody reads as [by] gives it, and all else as it is */
    @JvmStatic
    fun translated(text: String, by: UnaryOperator<String>): String {
        val first = text.firstOrNull { it > ' ' }
        if (first != '{' && first != '[') return by.apply(text)
        val json = try {
            Json.read(text)
        } catch (plain: JsonError) {
            return by.apply(text)
        }
        var isSame = true
        // Not what a click does or the mouse shows over it.
        fun translated(value: Any?): Any? = when (value) {
            is String -> if (value.isBlank()) value else by.apply(value).also { isSame = isSame && it == value }
            is List<*> -> value.map { translated(it) }
            is Map<*, *> -> value.mapValues { (name, inner) ->
                if (name == "text" && inner is String || name == "extra" && inner is List<*>) translated(inner) else inner
            }
            else -> value
        }
        val translation = translated(json)
        return if (isSame) text else StringBuilder().also { Json.write(translation, it) }.toString()
    }

    internal fun strings(text: String): List<String> {
        val strings = ArrayList<String>(1)
        translated(text) { string -> string.also { strings += it } }
        return strings
    }
}
