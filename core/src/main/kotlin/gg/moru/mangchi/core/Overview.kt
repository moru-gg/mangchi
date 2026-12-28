package gg.moru.mangchi.core

/**
 * How much of a mod is in the player's language, or of whatever else has a namespace of its own. What a modpack has
 * written itself, as its quests, is in the part that has an empty name.
 *
 * @property lines all lines that say something
 * @property ours those of them that come from moru
 * @property own those that the mod itself has in this language
 * @property by whose translation most of ours are from
 */
class Part internal constructor(val namespace: String, val lines: Int, val ours: Int, val own: Int, val by: Credit?) {
    val left: Int get() = lines - ours - own
}

/**
 * What is in the game now, for the screens to show.
 *
 * @property modpack the translation made for the installed modpack, if there is one
 * @property mods all that are installed; no two of them name the same namespace
 * @property gone the namespaces whose chosen translation the site no longer has; for the modpack's, an empty name
 * @property isWhole [parts] have every line there is to read. Before that they have those of the language files, and
 *     say nothing of the rest
 * @property unknown what there is to read too, though nobody can say how many lines of it
 */
class Overview internal constructor(
    val modpack: Credit?, val mods: List<Mod>, val parts: List<Part>, internal val gone: Set<String>,
    val isWhole: Boolean = false, val unknown: Set<Purpose> = emptySet(),
) {
    val lines: Int = parts.sumOf { it.lines }
    val ours: Int = parts.sumOf { it.ours }
    val own: Int = parts.sumOf { it.own }

    private val names by lazy { mapOf(GAME to "Minecraft") + mods.flatMap { mod -> (mod.namespaces + mod.id).map { it to mod.name } } }

    /** What a mod calls itself, by its id or by a name that its files are under; that again where nobody knows. */
    fun nameOf(mod: String) = names[mod] ?: mod

    /** @param mod null for the modpack */
    fun isGone(mod: Mod?) = if (mod == null) MODPACK in gone else mod.namespaces.any { it in gone }

    /** The same with all lines, as somebody has counted them. */
    internal fun counted(parts: List<Part>, unknown: Set<Purpose>): Overview {
        val by = this.parts.associate { it.namespace to it.by } + (MODPACK to modpack)
        val all = parts.filter { it.lines > 0 }.map { Part(it.namespace, it.lines, it.ours, it.own, by[it.namespace]) }
        return Overview(modpack, mods, all, gone, isWhole = true, unknown)
    }

    /** The same with other [parts] for some namespaces. */
    internal fun with(parts: List<Part>, gone: Set<String>): Overview {
        val names = parts.mapTo(HashSet()) { it.namespace }
        return Overview(modpack, mods, (this.parts.filter { it.namespace !in names } + parts).sortedBy { it.namespace }, gone)
    }

    internal fun write(): ByteArray {
        val credits = (listOf(modpack) + parts.map { it.by }).filterNotNull().distinctBy { it.id }
        val places = credits.withIndex().associate { (at, credit) -> credit.id to at }
        val json = StringBuilder()
        Json.write(
            mapOf(
                "credits" to credits.map { listOf(it.id, it.name, it.author, it.kind) },
                "modpack" to modpack?.let { places[it.id] },
                "mods" to mods.map { listOf(it.id, it.name, it.file, it.logo, it.namespaces) },
                "parts" to parts.map { listOf(it.namespace, it.lines, it.ours, it.own, it.by?.let { credit -> places[credit.id] }) },
                "gone" to gone.toList(),
                "whole" to isWhole,
                "unknown" to unknown.map { it.id },
            ),
            json,
        )
        return pack(json)
    }

    internal companion object {
        /** No namespace, but the place of the modpack among them. */
        const val MODPACK = ""

        /** @return null for one that makes no sense, as when a computer went off while it was written */
        fun read(bytes: ByteArray): Overview? = try {
            val root = Json.read(unpack(bytes, MOST_FILE)) as Map<*, *>
            val credits = (root["credits"] as List<*>).map(Credit::read)
            fun credit(at: Any?) = (at as Long?)?.let { credits[it.toInt()] }
            val mods = (root["mods"] as List<*>).map { mod ->
                val (id, name, file, logo, namespaces) = mod as List<*>
                Mod(id as String, name as String, file as String, logo as String?, (namespaces as List<*>).map { it as String })
            }
            val parts = (root["parts"] as List<*>).map { part ->
                val (namespace, lines, ours, own, by) = part as List<*>
                Part(namespace as String, (lines as Long).toInt(), (ours as Long).toInt(), (own as Long).toInt(), credit(by))
            }
            val unknown = root["unknown"] as List<*>
            Overview(
                credit(root["modpack"]), mods, parts, (root["gone"] as List<*>).mapTo(HashSet()) { it as String },
                root["whole"] == true, Purpose.values().filterTo(HashSet()) { it.id in unknown },
            )
        } catch (damaged: Exception) {
            null
        }
    }
}
