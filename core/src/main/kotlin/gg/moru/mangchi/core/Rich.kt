package gg.moru.mangchi.core

/**
 * Lines that are no text but a list of parts, each with a color of its own, as owo and NeoForge read them:
 * `["", {"text": "[", "color": "gray"}, " Shown"]`. Every text in one counts as a line here, by the way to it:
 * `key[1].text`, `key[2]`.
 */
internal object Rich {
    /** Other fields say how a part looks, and in a list every text is one to read. */
    private val TEXTS = setOf("text", "fallback")

    fun lines(key: String, value: Any?, into: MutableMap<String, String>, isText: Boolean = true) {
        when (value) {
            is String -> if (isText) into[key] = value
            is List<*> -> value.forEachIndexed { at, part -> lines("$key[$at]", part, into) }
            is Map<*, *> -> for ((name, part) in value) lines("$key.$name", part, into, name in TEXTS)
        }
    }

    /** [value] with other texts in it, where [text] has one for the way to it. */
    private fun with(key: String, value: Any?, isText: Boolean = true, text: (String) -> String?): Any? = when (value) {
        is String -> if (isText) text(key) ?: value else value
        is List<*> -> value.mapIndexed { at, part -> with("$key[$at]", part, text = text) }
        is Map<*, *> -> value.mapValues { (name, part) -> with("$key.$name", part, name in TEXTS, text) }
        else -> value
    }

    /**
     * [lines] the way a language file has them.
     *
     * @param rich the English of those that are made of parts
     * @param own what the mod says itself, for the parts that are not in [lines]
     */
    fun file(lines: Map<String, String>, rich: Map<String, Any?>, own: Map<String, String>): Map<String, Any?> {
        val file = LinkedHashMap<String, Any?>(lines)
        for ((key, value) in rich) {
            val parts = HashMap<String, String>().also { lines(key, value, it) }.keys
            if (file.keys.removeAll(parts)) file[key] = with(key, value) { lines[it] ?: own[it] }
        }
        return file
    }
}
