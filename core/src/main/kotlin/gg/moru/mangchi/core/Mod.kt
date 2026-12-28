package gg.moru.mangchi.core

import java.io.IOException
import java.nio.file.Path
import java.util.zip.ZipFile

/**
 * An installed mod, as its jar tells of it.
 *
 * @property namespaces those of its texts, also of the jars inside of it
 */
class Mod internal constructor(
    val id: String, val name: String, internal val file: String, internal val logo: String?, val namespaces: List<String>,
) {
    /** The picture it has for itself, a PNG as a rule; null when there is none. */
    fun picture(game: Path): ByteArray? = try {
        logo?.let { name ->
            ZipFile(game.resolve(file).toFile()).use { zip ->
                zip.getEntry(name)?.let { entry -> zip.getInputStream(entry).use { read(it, MOST_FILE) } }
            }
        }
    } catch (gone: IOException) {
        null
    }

    internal companion object {
        /** @param file from the game folder on */
        fun read(zip: ZipFile, file: String, namespaces: Collection<String>): Mod {
            fun text(name: String) = zip.getEntry(name)?.let { entry ->
                String(zip.getInputStream(entry).use { read(it, MOST_FILE) }, Charsets.UTF_8)
            }
            val fabric = text("fabric.mod.json")?.let { json ->
                try {
                    Json.readLenient(json) as? Map<*, *>
                } catch (broken: JsonError) {
                    null
                }
            }
            val forge = text("META-INF/neoforge.mods.toml") ?: text("META-INF/mods.toml")
            val own = forge?.substringAfter("[[mods]]")
            val old = if (own == null && fabric == null) text("mcmod.info")?.let(::old)?.firstOrNull() else null
            val id = own?.let { value("modId", it) } ?: fabric?.get("id") as? String ?: old?.get("modid") as? String
            val name = own?.let { value("displayName", it) } ?: fabric?.get("name") as? String ?: old?.get("name") as? String
            val icon = fabric?.get("icon").let { if (it is Map<*, *>) it.values.lastOrNull() else it } as? String
            val logo = forge?.let { value("logoFile", it) } ?: icon ?: (old?.get("logoFile") as? String)?.ifEmpty { null }
            val title = file.substringAfterLast('/').removeSuffix(".jar").removeSuffix(".zip")
            return Mod(id ?: title, name?.replace(CODE, "")?.trim()?.ifEmpty { null } ?: id ?: title, file, logo?.removePrefix("/")?.removePrefix("./"), namespaces.sorted())
        }

        /** What a `mcmod.info` says, until 1.12: a list of mods, or something with one in it. */
        fun old(json: String): List<Map<*, *>> {
            val about = try {
                Json.readLenient(json)
            } catch (broken: JsonError) {
                null
            }
            return ((if (about is Map<*, *>) about["modList"] else about) as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()
        }

        private val CODE = Regex("§.")

        /** The first that has this name in a TOML file. */
        private fun value(name: String, toml: String): String? {
            val found = Regex("(?m)^\\s*$name\\s*=\\s*(?:\"((?:[^\"\\\\\\n]|\\\\.)*)\"|'([^'\\n]*)')").find(toml) ?: return null
            val (escaped, plain) = found.destructured
            return plain.ifEmpty { ESCAPED.replace(escaped) { it.groupValues[1] } }.ifEmpty { null }
        }

        private val ESCAPED = Regex("\\\\(.)")
    }
}
