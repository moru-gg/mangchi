package gg.moru.mangchi.core

import java.io.InputStream

object PageTexts {
    /** What each text of a translated [page] is in the [english] one, which is made the same way. */
    @JvmStatic
    fun english(page: InputStream, english: InputStream): Map<String, String> {
        val texts = HashMap<String, String>()
        pair(read(page), read(english), texts)
        return texts
    }

    private fun read(page: InputStream) = Json.readLenient(page.readBytes().toString(Charsets.UTF_8).removePrefix("\uFEFF"))

    private fun pair(ours: Any?, english: Any?, texts: MutableMap<String, String>) {
        when {
            ours is String && english is String -> if (ours != english) texts[ours] = english
            ours is List<*> && english is List<*> -> ours.zip(english).forEach { (one, other) -> pair(one, other, texts) }
            ours is Map<*, *> && english is Map<*, *> -> ours.forEach { (key, value) -> pair(value, english[key], texts) }
        }
    }
}
