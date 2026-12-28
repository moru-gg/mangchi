package gg.moru.mangchi.core

internal const val MOST_CHOICES = 8 shl 20

/** What people say of a translation; [stars] from 1 to 5. */
class Voices internal constructor(val count: Int, val works: Int, val stars: Double?) {
    /** For how many of a hundred it works. */
    val percent: Int get() = 100 * works / count

    internal companion object {
        fun read(value: Any?): Voices? {
            val voices = value as? Map<*, *> ?: return null
            val count = (voices["count"] as? Long)?.toInt() ?: return null
            val works = (voices["works"] as? Long)?.toInt() ?: return null
            return if (count < 1) null else Voices(count, works.coerceIn(0, count), (voices["stars"] as? Number)?.toDouble())
        }
    }
}

/**
 * A translation on moru.gg.
 *
 * @property isOfModpack made for a whole modpack, and not for a mod
 * @property version of the mod or modpack it was made for
 * @property games the versions of the game it fits
 * @property reviews on the site
 * @property checks from the game
 */
class Translation internal constructor(
    val credit: Credit, val isOfModpack: Boolean, val version: String?, val games: List<String>, val date: String?,
    val reviews: Voices?, val checks: Voices?,
) {
    internal companion object {
        fun read(value: Any?): Translation? {
            val about = value as? Map<*, *> ?: return null
            fun text(name: String) = about[name] as? String
            return Translation(
                Credit(text("id") ?: return null, text("name") ?: return null, text("uploader"), text("by")),
                text("kind") == "modpack", text("version"), (about["game"] as? List<*>).orEmpty().filterIsInstance<String>(),
                text("date"), Voices.read(about["reviews"]), Voices.read(about["checks"]),
            )
        }
    }
}

/** What one translation has for one namespace, or for a modpack. */
internal class Offer(val of: Translation, val file: Ref, val lines: Int, private val isOfOtherGame: Boolean) {
    /** Who chooses a translation wants it also where the mod speaks for itself. */
    fun texts(all: Texts): Texts {
        val right = if (isOfOtherGame) all.forOtherGame() else all
        return Texts(right.lang.mapValues { (_, rows) -> rows.map { Row(it.text, it.source, corrects = true) } }, right.pages, right.pictures)
    }

    fun texts(all: ModpackTexts) = if (isOfOtherGame) all.forOtherGame() else all
}

/** All that fits and not only the best of it, from a file nobody needs before he wants to choose. Best first. */
internal class Choices(val mods: Map<String, List<Offer>>, val modpacks: List<Modpack<List<Offer>>>) {
    companion object {
        val NOTHING = Choices(emptyMap(), emptyList())

        /**
         * @param isOfOtherGame all of it was made for another version than this one
         * @return null for a format this does not know
         */
        fun read(json: String, isOfOtherGame: Boolean): Choices? {
            val root = Json.read(json) as? Map<*, *> ?: return null
            if (root["format"] != FORMAT) return null
            val translations = (root["packs"] as? List<*>).orEmpty().map(Translation::read)
            fun offers(value: Any?) = (value as? List<*>).orEmpty().mapNotNull { offer(it as? List<*>, translations, isOfOtherGame) }
            val mods = HashMap<String, List<Offer>>()
            for ((name, value) in root["files"] as? Map<*, *> ?: emptyMap<Any, Any>()) if (name is String) mods[name] = offers(value)
            return Choices(mods, (root["modpacks"] as? List<*>).orEmpty().mapNotNull { Modpack.read(it, "files", ::offers) })
        }

        private fun offer(parts: List<*>?, translations: List<Translation?>, isOfOtherGame: Boolean): Offer? {
            val of = (parts?.getOrNull(0) as? Long)?.let { translations.getOrNull(it.toInt()) } ?: return null
            val file = Ref.read(parts.subList(1, parts.size).take(2)) ?: return null
            return Offer(of, file, (parts.getOrNull(3) as? Long)?.toInt() ?: 0, isOfOtherGame || parts.getOrNull(4) == 1L)
        }
    }
}
