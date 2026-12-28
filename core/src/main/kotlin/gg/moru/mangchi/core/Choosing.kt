package gg.moru.mangchi.core

import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/** One translation for a mod or for the modpack, among others. */
class Candidate internal constructor(val of: Translation, val lines: Int, internal val offers: Map<String, Offer>)

/** A line in English, as it is now, and as it would be with another translation. */
class Change internal constructor(val english: String, val now: String, val then: String)

/**
 * What another translation would change.
 *
 * @property count how many lines
 * @property some of them; when there are none, lines that stay as they are
 */
class Difference internal constructor(val count: Int, val some: List<Change>)

/**
 * Lets somebody choose between all translations that fit, for as long as he looks at them. What takes time
 * is done on a thread of its own, so everything here says what is known by now.
 */
class Choosing internal constructor(private val work: Work, private val log: Log) {
    private val worker = Executors.newSingleThreadExecutor { task -> Thread(task, "${About.ID} choosing").apply { isDaemon = true } }
    private val lists = HashMap<Any, List<Candidate>>()
    private val differences = ConcurrentHashMap<Candidate, Difference>()
    private val changes = AtomicInteger()
    private var round: Round? = null
    private var roundOf = -1

    /** Null while they are being read. */
    @Volatile
    private var choices: Choices? = null

    @Volatile
    private var chosen = Chosen(null, emptyMap())

    /** The last one somebody wanted to compare. Nobody waits for the others any more. */
    @Volatile
    private var wanted: Candidate? = null

    @Volatile
    private var missing: Candidate? = null

    /** The site does not answer; what is here is from another day, or nothing. */
    @Volatile
    var isOffline = false
        private set

    /** The last thing that was chosen did not come, and everything is as it was. */
    @Volatile
    var hasFailed = false
        private set

    val isKnown get() = choices != null

    /** Whether some guide books say what they said before, until the game is started again. */
    val areBooksLate get() = work.areBooksLate

    /** What was chosen is on its way into the game. */
    val isChanging get() = changes.get() > 0

    init {
        run {
            chosen = work.chosen
            work.catalog.here()?.let(::show)
        }
        // The rest goes on with what is here in the meantime.
        Thread(::ask, "${About.ID} choices").apply { isDaemon = true }.start()
    }

    private fun run(task: () -> Unit) {
        worker.execute {
            try {
                task()
            } catch (closed: InterruptedException) {
                // Nobody looks any more.
            } catch (problem: Throwable) {
                log.warn("could not do that with the translations", problem)
            }
        }
    }

    private fun ask() {
        try {
            val isNew = work.catalog.ask(Deadline.after(PATIENCE))
            if (isNew || choices == null) work.catalog.here()?.let(::show)
        } catch (silent: IOException) {
            log.info("no news of what there is to choose from: $silent")
            isOffline = true
            if (choices == null) choices = Choices.NOTHING
        }
    }

    private fun show(new: Choices) {
        synchronized(lists) {
            choices = new
            lists.clear()
        }
    }

    /** All for one mod, best first. */
    fun candidates(mod: Mod): List<Candidate> = list(mod.id) { all ->
        val sizes = work.overview?.parts.orEmpty().associate { it.namespace to it.lines }
        val offers = LinkedHashMap<String, LinkedHashMap<String, Offer>>()
        for (name in mod.namespaces.sortedByDescending { sizes[it] ?: 0 }) {
            for (offer in all.mods[name].orEmpty()) offers.getOrPut(offer.of.credit.id) { LinkedHashMap() }[name] = offer
        }
        offers.values.map { Candidate(it.values.first().of, it.values.sumOf { offer -> offer.lines }, it) }
    }

    /** All for the installed modpack; none when nobody has made one for it. */
    fun ofModpack(): List<Candidate> = list(Overview.MODPACK) { all ->
        val now = work.overview?.modpack?.id
        all.modpacks.filter { modpack -> modpack.has.any { it.of.credit.id == now } }.flatMap { it.has }
            .map { Candidate(it.of, it.lines, mapOf(Overview.MODPACK to it)) }
    }

    private fun list(of: String, make: (Choices) -> List<Candidate>): List<Candidate> = synchronized(lists) {
        choices?.let { lists.getOrPut(of) { make(it) } } ?: emptyList()
    }

    /** The id of the translation somebody has chosen; null when it is left to the site, also because that one is gone. */
    fun chosen(mod: Mod?): String? = when {
        work.overview?.isGone(mod) == true -> null
        mod == null -> chosen.modpack
        else -> mod.namespaces.firstNotNullOfOrNull { chosen.mods[it] }
    }

    val isAnythingChosen get() = !chosen.isNothing

    /** Reading all mods takes a second or two, so this begins before somebody asks for the first difference. */
    fun prepare() = run { round() }

    /** Null while it is not known; to be asked for again then. */
    fun difference(candidate: Candidate): Difference? {
        val known = differences[candidate]
        if (known == null && wanted !== candidate) {
            wanted = candidate
            missing = null
            run { if (wanted === candidate) compare(candidate) }
        }
        return known
    }

    private fun compare(candidate: Candidate) {
        val names = if (Overview.MODPACK in candidate.offers) null else candidate.offers.keys
        try {
            differences[candidate] = work.compare(round(), known(), chosen.with(candidate), names)
        } catch (silent: IOException) {
            missing = candidate
        }
    }

    /** Whether its file did not come, so that there will be no difference until somebody asks again. */
    fun isMissing(candidate: Candidate) = missing === candidate

    /**
     * @param mod null for the modpack
     * @param candidate null to leave it to the site
     */
    fun choose(mod: Mod?, candidate: Candidate?) = change(mod?.namespaces?.toSet()) { before ->
        val without = if (mod == null) Chosen(null, before.mods) else Chosen(before.modpack, before.mods - mod.namespaces)
        if (candidate == null) without else without.with(candidate)
    }

    private fun Chosen.with(candidate: Candidate): Chosen {
        val ids = candidate.offers.mapValues { (_, offer) -> offer.of.credit.id }
        return Chosen(ids[Overview.MODPACK] ?: modpack, mods + (ids - Overview.MODPACK))
    }

    fun leaveAllToTheSite() = change(null) { Chosen(null, emptyMap()) }

    /** What the site has that is newer, when it does not come by itself. */
    val news: News? get() = work.news

    fun takeNews() = act { work.takeNews() }

    /** @param names what has to be joined again; null for everything */
    private fun change(names: Set<String>?, next: (Chosen) -> Chosen) = act {
        val new = next(chosen)
        work.choose(round(), known(), new, names).also { if (it) chosen = new }
    }

    /** @param action says whether it has done it */
    private fun act(action: () -> Boolean) {
        hasFailed = false
        changes.incrementAndGet()
        run {
            var isDone = false
            try {
                isDone = action()
                differences.clear()
                wanted = null
            } finally {
                hasFailed = !isDone
                changes.decrementAndGet()
            }
        }
    }

    private fun round(): Round {
        val turn = work.turn
        return round?.takeIf { roundOf == turn } ?: work.roundOfNow().also {
            round = it
            roundOf = turn
        }
    }

    private fun known() = choices ?: Choices.NOTHING

    /** What was chosen still comes, also when nobody looks any more. */
    fun close() {
        wanted = null
        worker.shutdown()
    }

    private companion object {
        const val PATIENCE = 15_000L
    }
}
