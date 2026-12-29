package gg.moru.mangchi.core

import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.TimeUnit.MILLISECONDS
import java.util.concurrent.TimeoutException

/** A pack, and what is in it. */
internal class Joined(val pack: Pack, val overview: Overview)

/**
 * What the site has that is newer than what is in the game.
 *
 * @property modpack the translation of the modpack, when there is a newer one of it
 * @property mods how many mods have something newer
 */
class News internal constructor(val modpack: Credit?, val mods: Int)

/**
 * What a player has chosen, as the site has it.
 *
 * @property mods by namespace
 * @property gone the namespaces of what the site does not have any more, and [Overview.MODPACK]
 */
internal class Picks(val modpack: Offer?, val mods: Map<String, Offer>, val gone: Set<String>) {
    companion object {
        val NOTHING = Picks(null, emptyMap(), emptySet())
    }
}

/**
 * Gets and joins all that an index has for the installed mods.
 *
 * @param last the index before, whose files stand in for what does not come
 */
internal class Round(
    private val index: Index,
    private val last: Index?,
    val installed: Installed,
    val quests: Quests,
    private val modpackFiles: ModpackFiles,
    private val instance: Instance,
    private val kinds: PictureKinds,
    private val language: String,
    private val folder: Folder,
    private val log: Log,
) {
    /** All that others translate. Ours is in the jar in every language, and what a modpack shows has the place of its file. */
    private val namespaces = installed.namespaces - About.ID
    private val ofMods = namespaces.sorted().mapNotNull { name -> index.files[name]?.let { name to it } }.toMap()
    private val ofModpacks = modpacks(index)
    private val launcher = Launcher(folder)

    /** What goes before all that the site has. */
    private val first = launcher.texts(log)

    /** And what goes after it. */
    private val ofLoaders = LoaderTexts.of(language, installed.english)

    private val files = HashMap<Ref, ByteArray>()
    private val modpackTexts = HashMap<Ref, ModpackTexts?>()
    private val covered = HashMap<Ref, Int>()
    private val order = WordOrder.here(folder, log)
    private var join = newJoin()
    private var count = 0
    private var left = MOST_IN_ALL

    private fun newJoin() = Join(installed, language, order)

    fun wanted(picks: Picks): List<Ref> =
        (listOfNotNull(picks.modpack?.file) + ofModpacks + ofMods.values + picks.mods.values.map { it.file }).distinct()

    fun late(picks: Picks) = wanted(picks) - files.keys

    /** What this index has that the last one had not, for what is installed; null when that is nothing. */
    fun news(): News? {
        val before = last ?: return null
        val names = ofMods.filter { (name, ref) -> before.files[name] != ref }.keys
        val modpack = (ofModpacks - modpacks(before)).firstOrNull()
        if (names.isEmpty() && modpack == null) return null
        val mods = installed.owners().count { mod -> mod.namespaces.any { it in names } }
        return News(modpack?.let { credits(it, index).firstOrNull() }, mods)
    }

    /** Whether all that was chosen is here. */
    fun has(picks: Picks) = (listOfNotNull(picks.modpack) + picks.mods.values).all { it.file in files }

    /**
     * There may be several translations of one modpack, and two modpacks of one maker have quests in common.
     * Mods say less about which modpack it is than quests do, so what is known by them comes after.
     *
     * A modpack that somebody has taken mods out of still has all quests of the whole one. Then it is the one that is
     * called what he calls this game.
     */
    private fun modpacks(of: Index): List<Ref> {
        val alike = modpacks(of.modpacks)
        return if (alike.size < 2) alike else alike.sortedByDescending { isCalled(it, of) }
    }

    private fun <T> modpacks(all: List<Modpack<T>>): List<T> = all
        .map { Triple(it.has, share(it.marks, quests.ids, HALF), share(it.mods, installed.namespaces, MOST)) }
        .filter { (_, quests, mods) -> quests + mods > 0 }
        .sortedWith(compareByDescending<Triple<T, Double, Double>> { it.second }.thenByDescending { it.third })
        .map { it.first }

    private fun isCalled(ref: Ref, of: Index): Boolean {
        val name = instance.name ?: return false
        return credits(ref, of).any { it.name.equals(name, ignoreCase = true) }
    }

    /** How much of what a modpack is known by is [here]; 0 when that is less than [enough]. */
    private fun share(known: Set<String>, here: Set<String>, enough: Double): Double {
        if (known.isEmpty()) return 0.0
        val share = known.count { it in here }.toDouble() / known.size
        return if (share < enough) 0.0 else share
    }

    fun picks(chosen: Chosen, choices: Choices): Picks {
        val modpack = modpacks(choices.modpacks).flatten().firstOrNull { it.of.credit.id == chosen.modpack }
        val wanted = chosen.mods.filterKeys { it in namespaces }
        val mods = HashMap<String, Offer>()
        for ((name, id) in wanted) mods[name] = choices.mods[name].orEmpty().firstOrNull { it.of.credit.id == id } ?: continue
        val gone = wanted.keys - mods.keys + if (chosen.modpack != null && modpack == null) setOf(Overview.MODPACK) else emptySet()
        return Picks(modpack, mods, gone)
    }

    /** @param site null when it does not answer, and only what is here counts */
    fun fetch(picks: Picks, pool: ExecutorService, until: Deadline, site: Site?) {
        val fetches = late(picks).map { ref ->
            val most = if (ref in ofModpacks || ref == picks.modpack?.file) MOST_MODPACK else MOST_FILE
            ref to pool.submit(Callable { here(ref) ?: site?.file(ref, most, until)?.also { folder.cache(ref, it) } })
        }
        val end = Deadline.after(until.left + GRACE)
        var failed: Throwable? = null
        for ((ref, fetch) in fetches) {
            try {
                fetch.get(end.left, MILLISECONDS)?.let { files[ref] = it }
            } catch (slow: TimeoutException) {
                fetch.cancel(true)
                failed = slow
            } catch (problem: ExecutionException) {
                failed = problem.cause
            }
        }
        if (failed != null) log.info("not every file came: $failed")
    }

    private fun here(ref: Ref) = folder.cached(ref) ?: launcher.cached(ref)

    /** Texts, and whose they are; nobody's when they are the launcher's. */
    private class Source<T>(val texts: T, val credits: List<Credit>)

    private fun <T : Any> read(bytes: ByteArray, most: Int, read: (String) -> T): T? = try {
        read(unpack(bytes, minOf(most, left)).also { left -= it.length }).also { count++ }
    } catch (damaged: Exception) {
        log.warn("a file of the site makes no sense", damaged)
        null
    }

    private fun ofModpack(ref: Ref): ModpackTexts? = modpackTexts.getOrPut(ref) {
        (files[ref] ?: here(ref))?.let { read(it, MOST_MODPACK, ModpackTexts::read) }
    }

    private fun ofModpack(ref: Ref, of: Index): Source<ModpackTexts>? =
        ofModpack(ref)?.let { Source(if (of.isOfOtherGame) it.forOtherGame() else it, credits(ref, of)) }

    /** Best first. */
    private fun textsOfModpacks(picks: Picks): List<Source<ModpackTexts>> {
        val chosen = picks.modpack?.let { offer -> ofModpack(offer.file)?.let { Source(offer.texts(it), listOf(offer.of.credit)) } }
        val now = sorted(ofModpacks - listOfNotNull(picks.modpack?.file), index).mapNotNull { ofModpack(it, index) }
        val before = if (last == null || now.size == ofModpacks.size) emptyList()
        else sorted(modpacks(last), last).mapNotNull { ofModpack(it, last) }
        return listOfNotNull(chosen) + now + before
    }

    /**
     * A small modpack is often made from a big one, and here are all the quests by which either is known. Then it is the
     * one whose translation has more of the lines that are here.
     */
    private fun sorted(alike: List<Ref>, of: Index): List<Ref> =
        if (alike.size < 2) alike else alike.sortedWith(compareByDescending<Ref> { isCalled(it, of) }.thenByDescending(::covered))

    private fun covered(ref: Ref): Int {
        val theirs = ofModpack(ref)?.quests ?: return 0
        return covered.getOrPut(ref) { quests.english.keys.count { it in theirs } }
    }

    private fun credits(ref: Ref, of: Index) = ref.credits.mapNotNull(of.credits::getOrNull)

    private fun ofMod(name: String): Source<Texts>? {
        fun source(of: Index?): Source<Texts>? {
            val ref = of?.files?.get(name) ?: return null
            val bytes = files[ref] ?: (if (of === last) here(ref) else null) ?: return null
            return read(bytes, MOST_FILE, Texts::read)?.let { Source(if (of.isOfOtherGame) it.forOtherGame() else it, credits(ref, of)) }
        }
        return source(index) ?: source(last)
    }

    private fun picked(offer: Offer): Source<Texts>? =
        files[offer.file]?.let { read(it, MOST_FILE, Texts::read) }?.let { Source(offer.texts(it), listOf(offer.of.credit)) }

    private class Made(
        val lang: Map<String, String>, val pages: Map<String, String>, val pictures: Map<String, List<Recipe>>, val part: Part,
        val credits: List<Credit>,
    )

    /** What was chosen comes first, then what was made for the whole modpack, and then what was made for the mod. */
    private fun make(name: String, picks: Picks): Made {
        val sources = first.mapNotNull { it.mods[name] }.map { Source(it, emptyList()) } + listOfNotNull(picks.mods[name]?.let(::picked)) +
            textsOfModpacks(picks).mapNotNull { of -> of.texts.mods[name]?.let { Source(it, of.credits) } } + listOfNotNull(ofMod(name)) +
            listOfNotNull(ofLoaders[name]).map { Source(it, emptyList()) }
        val texts = sources.map { it.texts }
        val lang = join.lang(name, texts)
        val pages = join.pages(name, texts)
        // Whether the file is the right one shows only once the game loads it.
        val pictures = pictures(texts.map { it.pictures }) { "$name:$it" }
        val by = join.source(lang, texts)?.let { sources[it].credits.firstOrNull() }
        val isUsed = lang.size + pages.size + pictures.size > 0
        return Made(lang, pages, pictures, join.part(name, lang, by), if (isUsed) sources.flatMap { it.credits } else emptyList())
    }

    /** @param all best first. @param name what the game calls the one with a path */
    private fun pictures(all: List<Map<String, List<Recipe>>>, name: (String) -> String): Map<String, List<Recipe>> =
        Recipe.join(all).mapValues { (path, recipes) -> kinds.of(name(path), recipes).let { kind -> recipes.map { it.of(kind) } } }

    private fun shown(picks: Picks): Map<String, String> = join.shown(first + textsOfModpacks(picks).map { it.texts }, quests, modpackFiles)

    fun join(picks: Picks): Joined {
        join = newJoin()
        count = 0
        left = MOST_IN_ALL
        modpackTexts.clear()
        val modpacks = textsOfModpacks(picks)
        val out = Pack.Builder()
        val credits = modpacks.flatMapTo(LinkedHashSet()) { it.credits }
        val parts = ArrayList<Part>()
        val ofModpack = first + modpacks.map { it.texts }
        // A modpack has its pictures under a name of its own, which belongs to no mod.
        val its = ofModpack.flatMap { it.mods.entries }
            .filter { (name, texts) -> name in namespaces || name != About.ID && texts.pictures.isNotEmpty() }
        val names = ofMods.keys + picks.mods.keys + its.map { it.key } + installed.renamed.keys + ofLoaders.keys + installed.broken
        for (name in names.sorted()) {
            val made = make(name, picks)
            made.into(out, name)
            credits += made.credits
            parts += made.part
        }
        if (ofModpack.isNotEmpty()) out.add(shownPath, shown(picks))
        out.add("${Pack.OWN}${Pack.OFF}/lang/$language.json", mapOf(Join.OFF to "off"))
        val pictures = pictures(ofModpack.map { it.pictures }) { it }
        if (pictures.isNotEmpty()) out.add(Pack.PICTURES_IN_FOLDER, Recipe.write(pictures))
        for (name in installed.english.keys - names) parts += join.part(name, emptyMap(), null)

        out.add(CREDITS, credits.map(::line).distinct().joinToString("\n", postfix = "\n"))
        out.add(Pack.ABOUT, """{"pack":{"pack_format":15,"description":"$count mods · moru.gg"}$unread}""")
        log.info("translations from $count files: ${join.count}")
        val overview = Overview(
            modpacks.firstOrNull()?.credits?.firstOrNull(), installed.owners(),
            parts.filter { it.lines > 0 && it.namespace !in installed.ofLoader }.sortedBy { it.namespace }, picks.gone,
        )
        return Joined(out.build(), overview)
    }

    /** The same for a few mods only; everything else stays as [before] has it. */
    fun join(picks: Picks, names: Set<String>, before: Joined): Joined {
        join = newJoin()
        left = MOST_IN_ALL
        val out = Pack.Builder()
        val made = names.associateWith { make(it, picks) }
        val credits = String(before.pack.open(CREDITS).use { it.readBytes() }, Charsets.UTF_8).lines() + made.values.flatMap { it.credits }.map(::line)
        for (path in before.pack.paths) {
            if (path != CREDITS && names.none { isText(path, it) }) out.add(path, before.pack.open(path).use { it.readBytes() })
        }
        for ((name, mod) in made) mod.into(out, name)
        out.add(CREDITS, credits.filter { it.isNotEmpty() }.distinct().joinToString("\n", postfix = "\n"))
        return Joined(out.build(), before.overview.with(made.values.map { it.part }.filter { it.lines > 0 }, picks.gone))
    }

    /**
     * What a player would see another text for.
     *
     * @param names of the mods to look at; null for all and the quests too
     * @param before what he sees now
     */
    fun compare(picks: Picks, names: Set<String>?, before: Pack): Difference {
        left = MOST_IN_ALL
        class Found(val rank: Int, val key: String, val change: Change)
        val found = ArrayList<Found>()
        val same = ArrayList<Found>()
        fun look(rank: Int, key: String, english: String, now: String, then: String) {
            if (now != then) found += Found(rank, key, Change(english, now, then))
            else if (rank < 2 && now != english && same.size < SOME) same += Found(rank, key, Change(english, now, then))
        }
        if (names == null) {
            val now = lines(before, shownPath)
            val then = shown(picks)
            for ((key, line) in quests.english) {
                for (text in JsonText.strings(line)) {
                    val hash = Join.SHOWN + SourceHash.hex(text)
                    look(if (CHAPTER.matches(key)) 0 else 2, key, text, now[hash] ?: text, then[hash] ?: text)
                }
            }
        }
        for (name in names ?: installed.english.keys) {
            val now = lines(before, "assets/$name/lang/$language.json")
            val then = make(name, picks).lang
            if (now == then && same.size == SOME) continue
            for ((key, line) in installed.english[name] ?: continue) {
                if (!Join.says(line)) continue
                val own = join.own(name, key) ?: line
                look(if (NAME.matches(key)) 1 else 2, key, line, now[key] ?: own, then[key] ?: own)
            }
        }
        val shown = found.ifEmpty { same }
        shown.sortWith(compareBy({ it.rank + if (it.change.english.length > SHORT) 2 else 0 }, { it.key }))
        return Difference(found.size, shown.take(SOME).map { it.change })
    }

    private fun lines(pack: Pack, path: String): Map<String, String> = if (pack.has(path)) pack.lines(path) else emptyMap()

    private fun beside(namespace: String, folder: String = "assets/") = "$folder${About.ID}.$namespace"

    /**
     * From 26.3 on the game has none of the language at all when it cannot read one file. A pack can tell it to pass over
     * files of those below, and here all of them are [beside] it.
     */
    private val unread: String
        get() = (installed.broken - GAME).sorted().joinToString(",") {
            """{"namespace":"^${it.replace(".", "\\\\.")}$","path":"^lang/$language\\.json$"}"""
        }.let { if (it.isEmpty()) "" else ""","filter":{"block":[$it]}""" }

    /** Whether a file is one that [make] gives for this namespace, and not the English that code needs. */
    private fun isText(path: String, namespace: String) =
        path.startsWith("assets/$namespace/") && path != "assets/$namespace/lang/en_us.json" ||
            path.startsWith("${beside(namespace)}/") || path.startsWith("${beside(namespace, Pack.OWN)}/") || path == Pack.pictures(namespace)

    private fun Made.into(out: Pack.Builder, name: String) {
        val rich = installed.rich[name].orEmpty()
        val own = installed.own[name].orEmpty()
        if (lang.isNotEmpty()) out.add("assets/$name/lang/$language.json", Rich.file(lang, rich, own))
        // Where the game cannot read one of its files, it reads none of those above it, other mods' neither. But it
        // knows a line by its key alone, so all of them can be under another name.
        if (name in installed.broken) for ((folder, lines) in listOf("assets/" to own + lang, Pack.OWN to own)) {
            if (lines.isNotEmpty()) out.add("${beside(name, folder)}/lang/$language.json", Rich.file(lines, rich, own))
        }
        for ((path, text) in pages) out.add("assets/$path", text)
        if (pictures.isNotEmpty()) out.add(Pack.pictures(name), Recipe.write(pictures))
    }

    private val shownPath get() = "assets/${About.ID}/lang/$language.json"

    private fun line(credit: Credit) = listOfNotNull(credit.name, credit.author, "https://moru.gg/pack/${credit.id}").joinToString(" — ")

    private companion object {
        /** Of its quests, for a modpack to be the one that is installed. */
        const val HALF = 0.5
        /** And of its mods, which other modpacks can have too. */
        const val MOST = 0.75
        const val GRACE = 200L
        const val CREDITS = "credits.txt"

        /** What reads well as an example: titles and names, and nothing that is long. */
        val CHAPTER = Regex("chapter\\.\\w+\\.title")
        val NAME = Regex("(?:item|block|entity|effect|enchantment|biome)\\.[^.]+\\.[^.]+|itemGroup\\..+")
        const val SHORT = 48
        const val SOME = 200
    }
}
