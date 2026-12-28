package gg.moru.mangchi.core

/** What the site and the mod agreed on: the index of a game version, and the files it names. */

internal const val FORMAT = 1L
internal const val MOST_INDEX = 4 shl 20
internal const val MOST_FILE = 8 shl 20
internal const val MOST_MODPACK = 32 shl 20
/** All files together. */
internal const val MOST_IN_ALL = 128 shl 20

internal val HASH = Regex("[0-9a-f]{64}")
private val NAMESPACE = Regex("(?!\\.+$)[a-z0-9_.-]{1,64}")

/** A file of the site. Its name is the SHA-256 of its bytes, so it never changes. */
internal class Ref(val hash: String, val size: Int, val credits: List<Int>) {
    val path get() = "files/$hash.json.gz"

    fun isOf(bytes: ByteArray) = bytes.size == size && sha256(bytes) == hash

    override fun equals(other: Any?) = other is Ref && other.hash == hash
    override fun hashCode() = hash.hashCode()

    companion object {
        fun read(value: Any?): Ref? {
            val parts = value as? List<*> ?: return null
            val hash = parts.getOrNull(0) as? String ?: return null
            val size = parts.getOrNull(1) as? Long ?: return null
            if (!HASH.matches(hash) || size !in 1..MOST_MODPACK) return null
            return Ref(hash, size.toInt(), (parts.getOrNull(2) as? List<*>).orEmpty().mapNotNull { (it as? Long)?.toInt() })
        }
    }
}

/**
 * Whose translation it is.
 *
 * @property name of the mod or modpack it was made for
 * @property kind `hand` or `model`, and maybe more one day
 */
class Credit internal constructor(val id: String, val name: String, val author: String?, val kind: String?) {
    internal companion object {
        fun read(value: Any?): Credit? {
            val parts = value as? List<*>
            val id = parts?.getOrNull(0) as? String ?: return null
            val name = parts.getOrNull(1) as? String ?: return null
            return Credit(id, name, parts.getOrNull(2) as? String, parts.getOrNull(3) as? String)
        }
    }
}

/**
 * What there is for a whole modpack.
 *
 * @property marks ids in its quest files
 * @property mods some that few other modpacks have, for one without quests
 */
internal class Modpack<T>(val has: T, val marks: Set<String>, val mods: Set<String>) {
    companion object {
        /** @param field the one that [has] is read from */
        fun <T : Any> read(value: Any?, field: String, has: (Any?) -> T?): Modpack<T>? {
            val modpack = value as? Map<*, *>
            fun names(of: String) = (modpack?.get(of) as? List<*>).orEmpty().filterIsInstance<String>().toSet()
            return has(modpack?.get(field))?.let { Modpack(it, names("marks"), names("mods")) }
        }
    }
}

/**
 * Where the site has the index for a version of the game, and all there is to choose from beside it.
 *
 * @property isOfOtherGame it is for another version than this one
 */
internal class Listed(path: String, val isOfOtherGame: Boolean) {
    val index = "$path.json.gz"
    val choices = "$path/choices.json.gz"
}

/** @property isOfOtherGame made for another version of the game than this one */
internal class Index(
    val files: Map<String, Ref>, val modpacks: List<Modpack<Ref>>, val credits: List<Credit?>, val isOfOtherGame: Boolean = false,
) {
    companion object {
        /** @return null for a format this does not know */
        fun read(json: String, isOfOtherGame: Boolean): Index? {
            val root = Json.read(json) as? Map<*, *> ?: return null
            if (root["format"] != FORMAT) return null
            val files = HashMap<String, Ref>()
            for ((name, value) in root["files"] as? Map<*, *> ?: emptyMap<Any, Any>()) {
                if (name is String && NAMESPACE.matches(name)) files[name] = Ref.read(value) ?: continue
            }
            val modpacks = (root["modpacks"] as? List<*>).orEmpty().mapNotNull { Modpack.read(it, "file", Ref::read) }
            val credits = (root["packs"] as? List<*>).orEmpty().map(Credit::read)
            return Index(files, modpacks, credits, isOfOtherGame)
        }
    }
}

/**
 * One translation of a line.
 *
 * @property source the hash of the English it was made from; translations from before that was kept have none
 * @property corrects goes over what the mod itself says in this language
 */
internal class Row(val text: String, val source: String?, val corrects: Boolean)

/**
 * How a picture is drawn again with its words in another language. What is in it only [Painter] knows.
 *
 * @property of the hash of the file it is for
 * @property kind what the picture is for; null while nobody has said so
 * @property letters how many there are in the words that it changes
 * @property isTitle these are a title, or a name
 */
internal class Recipe private constructor(
    val of: String, val json: String, val kind: PictureKind?, val letters: Int = 0, val isTitle: Boolean = false,
) {
    override fun equals(other: Any?) = other is Recipe && other.json == json && other.kind == kind
    override fun hashCode() = json.hashCode()

    fun of(kind: PictureKind) = if (kind == this.kind) this else Recipe(of, json, kind, letters, isTitle)

    companion object {
        private const val KIND = "kind"
        private const val MOST_PIECES = 200
        private val PATH = Regex("(?!.*\\.\\.)[a-z0-9_./-]+\\.png")
        private val NAMES = setOf("title", "name")

        private fun read(value: Any?): Recipe? {
            val parts = value as? Map<*, *> ?: return null
            val of = parts["of"] as? String ?: return null
            val pieces = parts["pieces"] as? List<*> ?: return null
            if (!HASH.matches(of) || pieces.size !in 1..MOST_PIECES) return null
            val drawn = pieces.filterIsInstance<Map<*, *>>().filter { (it["text"] as? String).orEmpty().isNotEmpty() }
            return Recipe(
                // What it is for makes no other picture of it.
                of, StringBuilder().also { Json.write(parts - KIND, it) }.toString(), PictureKind.of(parts[KIND]),
                // Of the original it has as many x as there were letters.
                drawn.sumOf { piece -> (piece["was"] as? String).orEmpty().count { it == 'x' } }, drawn.isNotEmpty() && drawn.all { it["role"] in NAMES },
            )
        }

        /** By path. One has several, as a mod's picture is another one in another version. */
        fun all(value: Any?): Map<String, List<Recipe>> {
            val pictures = LinkedHashMap<String, List<Recipe>>()
            for ((path, recipes) in value as? Map<*, *> ?: return pictures) {
                if (path is String && PATH.matches(path)) pictures[path] = (recipes as? List<*>).orEmpty().mapNotNull(::read)
            }
            return pictures
        }

        fun write(pictures: Map<String, List<Recipe>>): String = pictures.entries.joinToString(",", "{", "}") { (path, recipes) ->
            StringBuilder().also { Json.write(path, it) }.append(
                recipes.joinToString(",", ":[", "]") { if (it.kind == null) it.json else """{"$KIND":"${it.kind.id}",""" + it.json.substring(1) },
            )
        }

        /** @param all best first, and so is what comes of it for each file */
        fun join(all: List<Map<String, List<Recipe>>>): Map<String, List<Recipe>> =
            all.flatMap { it.entries }.groupBy({ it.key }, { it.value }).mapValues { (_, lists) -> lists.flatten().distinctBy { it.of } }
    }
}

/** Lines by their key, each with the translations to choose from, best first; and pages and pictures by their path. */
internal class Texts(
    val lang: Map<String, List<Row>>, val pages: Map<String, String>, val pictures: Map<String, List<Recipe>> = emptyMap(),
) {
    /** What of them is right in another version of the game too. */
    fun forOtherGame() = Texts(sure(lang), emptyMap(), pictures)

    companion object {
        /** Those that say which English they are for. A key alone may mean something else in another version. */
        fun sure(lines: Map<String, List<Row>>): Map<String, List<Row>> = lines
            .mapValues { (key, rows) -> if (key.startsWith(Join.IN_CODE)) rows else rows.filter { it.source != null } }
            .filterValues { it.isNotEmpty() }

        fun read(json: String) = of(Json.read(json))

        fun of(value: Any?): Texts {
            val root = value as? Map<*, *> ?: return Texts(emptyMap(), emptyMap())
            val pages = LinkedHashMap<String, String>()
            for ((path, text) in root["pages"] as? Map<*, *> ?: emptyMap<Any, Any>()) {
                if (path is String && text is String) pages[path] = text
            }
            return Texts(rows(root["lang"]), pages, Recipe.all(root["pictures"]))
        }

        fun rows(value: Any?): Map<String, List<Row>> {
            val lines = LinkedHashMap<String, List<Row>>()
            for ((key, rows) in value as? Map<*, *> ?: return lines) {
                if (key !is String) continue
                lines[key] = (rows as? List<*>).orEmpty().mapNotNull { row ->
                    val parts = row as? List<*>
                    val text = parts?.getOrNull(0) as? String
                    if (text.isNullOrEmpty()) null
                    else Row(text, parts.getOrNull(1) as? String, parts.getOrNull(2) == 1L)
                }
            }
            return lines
        }
    }
}

/**
 * @property shown texts that have no key, by the hash of their English
 * @property words those of [shown] that are only one word, which a data pack says to a player. Any other one word may be
 *     what somebody has called an item or a chest.
 * @property signs two lines each of a sign in a building, by the hash of both with a break between them, of which at
 *     least one is a word that is known only beside the other
 * @property files those of which nobody knows the English, by the file and the place in it where they stand
 * @property pictures those that lie in the game's folder and not in a pack, by their path there in small letters
 */
internal class ModpackTexts(
    val mods: Map<String, Texts>,
    val quests: Map<String, List<Row>>,
    val shown: Map<String, String>,
    val files: Map<String, Map<String, String>> = emptyMap(),
    val pictures: Map<String, List<Recipe>> = emptyMap(),
    val words: Set<String> = emptySet(),
    val signs: Set<String> = emptySet(),
) {
    /** What of them is right in another version of the game too. */
    fun forOtherGame() =
        ModpackTexts(mods.mapValues { it.value.forOtherGame() }, Texts.sure(quests), shown, emptyMap(), pictures, words, signs)

    companion object {
        fun read(json: String): ModpackTexts {
            val root = Json.read(json) as? Map<*, *> ?: emptyMap<Any, Any>()
            val mods = LinkedHashMap<String, Texts>()
            for ((name, texts) in root["mods"] as? Map<*, *> ?: emptyMap<Any, Any>()) {
                if (name is String && NAMESPACE.matches(name)) mods[name] = Texts.of(texts)
            }
            val files = HashMap<String, Map<String, String>>()
            for ((path, texts) in root["files"] as? Map<*, *> ?: emptyMap<Any, Any>()) {
                if (path is String) files[path] = strings(texts)
            }
            val places = (root["words"] as? Map<*, *>).orEmpty()
            fun words(of: String) = (places[of] as? List<*>).orEmpty().filterIsInstanceTo(HashSet<String>())
            // The title of an advancement is known to be one by the class that the game has for it.
            return ModpackTexts(
                mods, Texts.rows(root["quests"]), strings(root["shown"]), files, Recipe.all(root["pictures"]),
                words("said"), words("sign"),
            )
        }

        private fun strings(value: Any?): Map<String, String> {
            val strings = HashMap<String, String>()
            for ((name, text) in value as? Map<*, *> ?: return strings) {
                if (name is String && text is String) strings[name] = text
            }
            return strings
        }
    }
}
