package gg.moru.mangchi.ui

import gg.moru.mangchi.core.Choosing
import gg.moru.mangchi.core.Credit
import gg.moru.mangchi.core.Instance
import gg.moru.mangchi.core.Mod
import gg.moru.mangchi.core.Overview
import gg.moru.mangchi.core.Part
import gg.moru.mangchi.core.Purpose
import gg.moru.mangchi.core.Supply
import gg.moru.mangchi.core.Switch
import gg.moru.mangchi.core.Translation
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.max

/**
 * A mod as the screens show it, or the modpack: [mod] is null then.
 *
 * @param isWhole all its lines are counted
 */
internal class Thing(val mod: Mod?, val name: String, parts: List<Part>, isWhole: Boolean, private val picture: () -> ByteArray?) {
    val lines = parts.sumOf { it.lines }
    val ours = parts.sumOf { it.ours }
    val own = parts.sumOf { it.own }
    val left = lines - ours - own

    /** Whose lines a player sees the most of; null when they are the mod's own, or English. */
    val by: Credit? = parts.filter { it.by != null }.maxByOrNull { it.ours }?.by?.takeIf { ours >= own }

    /** Null while somebody counts. Nothing is all of it as long as a line is missing, and one line is not nothing. */
    val percent: Int? = if (!isWhole || lines == 0) null else max((100L * (ours + own) / lines).toInt(), if (ours + own > 0) 1 else 0)

    /** One line in ten in English is where it begins to be noticed. */
    val isEnglish = 10 * left > lines

    fun badge(c: Controls, x: Float, y: Float, size: Float, radius: Float = 2f, line: Int = Color.LINE_SOFT) =
        c.badge(name, mod ?: "modpack", x, y, size, radius, line, picture)
}

/** What all pages show, as it is at the moment. */
internal class Shown(private val supply: Supply, private val game: Path, val choosing: Choosing?, val words: Words) {
    private val instance = Instance(game)
    private var last: Overview? = null

    var modpack = Thing(null, instance.name ?: words.anyMods, emptyList(), isWhole = false, ::pictureOfModpack)
        private set

    /** What there is to read in it besides its lines, though nobody can say how much. */
    var unknown: Set<Purpose> = emptySet()
        private set

    /** With those that say nothing at the end. */
    var mods: List<Thing> = emptyList()
        private set

    /** Of the modpack's translation; null when nobody has made one, or the site has not said yet. */
    var translation: Translation? = null
        private set
    private var isTranslationKnown = false

    val isOn get() = supply.isOn(Switch.MORU)
    fun enable() = supply.turn(Switch.MORU, true)

    /** Once for each frame. Another translation makes all of this anew. */
    fun look() {
        val now = supply.overview
        if (now != null && now !== last) {
            last = now
            val parts = now.parts.associateBy { it.namespace }
            modpack = Thing(null, now.modpack?.name ?: instance.name ?: words.anyMods, now.parts, now.isWhole, ::pictureOfModpack)
            unknown = now.unknown
            mods = now.mods.map { mod -> Thing(mod, mod.name, mod.namespaces.mapNotNull(parts::get), now.isWhole) { mod.picture(game) } }
                .sortedWith(compareBy({ it.lines == 0 }, { it.name.trimStart { letter -> !letter.isLetterOrDigit() }.lowercase() }))
            isTranslationKnown = false
        }
        if (!isTranslationKnown && choosing != null && choosing.isKnown) {
            translation = choosing.ofModpack().find { it.of.credit.id == now?.modpack?.id }?.of
            isTranslationKnown = true
        }
    }

    /** What there is to say while there is nothing to show; null when there is. */
    val instead: String?
        get() = when {
            last != null -> null
            choosing == null -> words.gameIsEnglish
            supply.pack != null -> words.nothingYet
            choosing.isOffline -> words.offline
            else -> words.loading
        }
    val credit: Credit? get() = last?.modpack

    /** How many pictures say what they say in the player's language. */
    val pictures get() = supply.pictures.count
    val english get() = mods.count { it.isEnglish }
    val chosen get() = mods.count { choosing?.chosen(it.mod) != null }

    /**
     * What a player can say something about: the modpack's translation, and that of [thing] if it has one of its
     * own. What a mod has from a modpack's translation is part of that one.
     */
    fun subjects(thing: Thing?): List<Subject> {
        val ofModpack = credit?.let { Subject(modpack, it) }
        val id = thing?.mod?.let { choosing?.chosen(it) ?: thing.by?.id }
        val candidate = thing?.mod?.let { choosing?.candidates(it) }?.find { it.of.credit.id == id }?.takeIf { !it.of.isOfModpack }
        return listOfNotNull(ofModpack, candidate?.let { Subject(thing, it.of.credit) })
    }

    /** Whether somebody has chosen a translation for it that the site no longer has. */
    fun isGone(of: Thing) = last?.isGone(of.mod) == true

    private fun pictureOfModpack() = instance.picture?.let(Files::readAllBytes)
}
