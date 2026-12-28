package gg.moru.mangchi.core

import java.io.IOException
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit.MILLISECONDS

/**
 * All that is done for one language, one thing after the other, on a thread of its own.
 *
 * @param before what was done for another language; it ends first, since both write the same files
 * @param isUp the game has started
 * @param changed the game should read its languages again, and its guide books if that is true
 */
internal class Work(
    private val game: Game,
    val language: String,
    private val folder: Folder,
    private val state: State,
    private val settings: Settings,
    private val site: Site,
    private var before: Work?,
    patience: Long,
    private val isUp: CountDownLatch,
    private val changed: (Work, Boolean) -> Unit,
) {
    private val log = game.log
    private val patience = Deadline.after(patience)

    /** How long the site is left alone when it had no answer. */
    private var pause = patience

    /** After this what is here is put together, so that it is there while the game still waits. */
    private val fetching = Deadline.after(patience * 4 / 5)
    private val ready = CountDownLatch(1)
    private val places by lazy { Places(game, language) }
    private val code by lazy { Code(game.folder, places.jars, folder, log) }
    private val worker = Thread(::work, About.ID)

    /** Held while a pack is put together and takes the place of the last. */
    private val making = Any()

    /** Held by the one that counts. */
    private val counting = Any()

    /** The game has started, and nobody minds what takes a while. */
    @Volatile
    private var mayCount = false

    /** Somebody has looked into the code of all mods. */
    @Volatile
    private var isCodeKnown = false

    @Volatile
    private var isStopped = false

    @Volatile
    var pack: Pack? = null
        private set

    /** What the pack of this moment has; null when there is none, or none that is known. */
    @Volatile
    var overview: Overview? = null
        private set
        get() = field ?: folder.read(OVERVIEW)?.let(Overview::read)?.also { field = it }

    /** Whether there are other pages in books of a kind that is read only when the game starts. */
    @Volatile
    var areBooksLate = false
        private set

    /** Null while new translations come by themselves, and while there are none. */
    @Volatile
    var news: News? = null
        private set

    /** The index that has them. */
    private var waiting: Fresh? = null

    /** How many indexes there have been. */
    @Volatile
    var turn = 0
        private set

    fun start() {
        worker.isDaemon = true
        worker.start()
    }

    fun stop() {
        isStopped = true
        worker.interrupt()
    }

    fun await() {
        ready.await(patience.left, MILLISECONDS)
    }

    private fun work() {
        try {
            before?.let { awaitEnd(it.worker) }
            before = null
            val ofLauncher = Launcher(folder).signature
            orElse("no new translations this time", ::beforeTheGame)
            ready.countDown()
            isUp.await(LONGEST_START, MILLISECONDS)
            Thread.sleep(REST)
            lookForNew()
            orElse("could not look for texts in code", ::findCode)
            mayCount = true
            count()
            folder.sweep()
            val saves = Saves { places.languageFiles() + Launcher(folder).files }
            // Somebody may have saved something in the launcher while the game was starting.
            if (Launcher(folder).signature != ofLauncher) bringSaved()
            while (true) {
                val saved = saves.await(if (isDue()) pause else HALF_A_DAY)
                if (saved.isEmpty()) {
                    // A computer that has just been switched on may only now have a network.
                    lookForNew()
                    pause = minOf(pause * 2, LONGEST_PAUSE)
                    continue
                }
                val files = Launcher(folder).files
                if (saved.any { it in files }) bringSaved()
                if (saved.any { it !in files }) changed(this, false)
            }
        } catch (stopped: InterruptedException) {
            // The game is in another language now.
        } finally {
            ready.countDown()
        }
    }

    /** Once an answer has come, there is nothing to ask for half a day. */
    private fun lookForNew() = orElse("nobody looks for new translations now") {
        if (isDue()) {
            if (settings.isOn(Switch.UPDATES)) bring(reading(), Deadline.after(LONG), onlyNews = true) else look()
        }
    }

    private fun bringSaved() = orElse("what the launcher has stays out") { note(bring(reading(), Deadline.after(LONG))) }

    /** To the end also when this one has to stop itself: the next one waits for this one alone. */
    private fun awaitEnd(other: Thread) {
        while (other.isAlive) {
            try {
                other.join()
            } catch (stopped: InterruptedException) {
                // It has been told to stop too, and is about to.
            }
        }
    }

    private fun orElse(message: String, action: () -> Unit) {
        try {
            action()
        } catch (problem: Throwable) {
            if (!isStopped) log.warn(message, problem)
        }
        // An interruption in the middle of something may look like any other failure of it.
        if (isStopped) throw InterruptedException()
    }

    /**
     * What the game waits for. As long as the mods are the same, the pack of the last start is it, also when
     * some files were missing: whoever has waited for them once does not wait again.
     */
    private fun beforeTheGame() {
        val kept = if (state.text(State.FITS) == fits()) folder.read(PACK) else null
        val isKept = kept != null && sha256(kept) == state.text(State.PACK)
        if (!isKept) folder.delete(OVERVIEW)
        if (isKept) {
            pack = Pack(kept)
            ready.countDown()
            if (state.text(State.IS_ALL) == YES) return
        }
        val installed = reading()
        val isAll = !isKept && bring(installed, fetching)
        ready.countDown()
        note(isAll)
        if (!isAll) note(bring(installed, Deadline.after(LONG)))
    }

    private fun note(isAll: Boolean) {
        if (pack != null) state.save(State.FITS to fits(), State.IS_ALL to if (isAll) YES else null)
    }

    /** What a pack is made for; for anything else there has to be another one. */
    private fun fits() = (listOf(BUILD, game.version, game.loader, places.signature, settings.chosen(language)) + Launcher(folder).signature)
        .joinToString(" ")

    /** Reading the mods, which happens where and when it is run, but once. */
    private fun reading() = FutureTask { places.read() }

    private fun keep(made: Pack) {
        folder.write(PACK, made.zip)
        state.save(State.PACK to sha256(made.zip))
    }

    /**
     * Gets what is missing and makes a pack of it.
     *
     * @param onlyNews when there is a pack of everything the last index had: then it goes on being the pack
     *     until all of what is new is here
     * @param fresh the index to go by, if it is known
     * @return whether that is all there is
     */
    private fun bring(installed: FutureTask<Installed>, until: Deadline, onlyNews: Boolean = false, fresh: Fresh? = null): Boolean {
        val pool = pool()
        try {
            val last = last()
            val asked = if (fresh != null) Asked(fresh, isAnswered = true)
            else known(last) ?: ask(last, until, pool, if (onlyNews) null else installed)
            if (onlyNews && asked.fresh == null && !hasNewChoices(until)) return true
            val newest = asked.fresh?.index ?: last
            if (newest == null && Launcher(folder).signature.isEmpty()) {
                if (!asked.isAnswered) return false
                log.info("no translations into $language for $game")
                publish(Pack.Builder().build())
                return true
            }
            installed.run()
            val round = round(newest ?: NO_INDEX, last, installed.get())
            while (true) {
                val chosen = settings.chosen(language)
                val found = picks(round, chosen, until)
                val picks = found ?: Picks.NOTHING
                round.fetch(picks, pool, until, if (asked.isAnswered) site else null)
                val late = round.late(picks).size
                val isAll = late == 0 && found != null && (newest != null || asked.isAnswered)
                if (late > 0) log.info("$late of ${round.wanted(picks).size} files are not here yet")
                synchronized(making) {
                    if (isStopped) throw InterruptedException()
                    if (settings.chosen(language) == chosen) {
                        if (isAll || !onlyNews) publish(round.join(picks))
                        // The last index and its files stand in for what is late, and the next start asks again.
                        if (asked.fresh != null && (isAll || last == null)) accept(asked.fresh)
                        if (isAll) folder.forgetAllBut(round.wanted(picks))
                        return isAll
                    }
                }
            }
        } finally {
            pool.shutdownNow()
        }
    }

    /** Finds out whether there is something newer, and leaves everything as it is. */
    private fun look() {
        val last = last() ?: return
        val pool = pool()
        val fresh = try {
            ask(last, Deadline.after(LONG), pool, null).fresh ?: return
        } finally {
            pool.shutdownNow()
        }
        val found = round(fresh.index, last, places.read()).news() ?: return accept(fresh)
        waiting = fresh
        news = found
    }

    /** The same with nobody waiting for it. */
    fun takeNewsLater() {
        val take = Runnable {
            try {
                orElse("what is new does not come") { takeNews() }
            } catch (stopped: InterruptedException) {
                // The game is in another language now.
            }
        }
        if (news != null) Thread(take, "${About.ID} news").apply { isDaemon = true }.start()
    }

    /** @return whether all of what is newer is in the game now */
    @Synchronized
    fun takeNews(): Boolean {
        val fresh = waiting ?: return true
        val isAll = bring(reading(), Deadline.after(LONG), onlyNews = true, fresh)
        if (isAll) {
            waiting = null
            news = null
        }
        return isAll
    }

    /** Nobody needs to know of all there is before he has chosen something. */
    private fun hasNewChoices(until: Deadline) = !settings.chosen(language).isNothing && try {
        catalog.ask(until)
    } catch (silent: IOException) {
        false
    }

    /** @return null when there is no way to tell now */
    private fun picks(round: Round, chosen: Chosen, until: Deadline): Picks? {
        if (chosen.isNothing) return Picks.NOTHING
        val known = catalog.here()?.let { round.picks(chosen, it) }
        if (known != null && known.gone.isEmpty()) return known
        // A launcher may have written down something that is newer than what is here.
        return try {
            if (catalog.ask(until)) catalog.here()?.let { round.picks(chosen, it) } else known
        } catch (silent: IOException) {
            known
        }
    }

    val chosen: Chosen get() = settings.chosen(language)

    /** What the pack of this moment is made of, to make another one of. */
    fun roundOfNow() = round(last() ?: NO_INDEX, null, places.read())

    private fun round(index: Index, last: Index?, installed: Installed): Round {
        val quests = Quests(game.folder)
        val instance = Instance(game.folder)
        val kinds = PictureKinds(installed.mods, instance::name, quests.pictures)
        return Round(index, last, installed, quests, ModpackFiles(game.folder), instance, kinds, language, folder, log)
    }

    /** @return false when not all of it could be fetched, and nothing has changed */
    fun choose(round: Round, choices: Choices, chosen: Chosen, names: Set<String>?): Boolean {
        val picks = fetched(round, round.picks(chosen, choices)) ?: return false
        synchronized(making) {
            if (isStopped) return false
            settings.choose(language, chosen)
            val before = pack
            val seen = overview
            val joined = if (names == null || before == null || seen == null) round.join(picks) else round.join(picks, names, Joined(before, seen))
            publish(joined)
            state.save(State.FITS to fits())
        }
        return true
    }

    /** @throws IOException when it could not be fetched */
    fun compare(round: Round, choices: Choices, chosen: Chosen, names: Set<String>?): Difference {
        val picks = fetched(round, round.picks(chosen, choices)) ?: throw IOException("the translation did not come")
        return round.compare(picks, names, pack ?: Pack.Builder().build())
    }

    private fun fetched(round: Round, picks: Picks): Picks? {
        val pool = pool()
        try {
            round.fetch(picks, pool, Deadline.after(FOR_ONE), site)
        } finally {
            pool.shutdownNow()
        }
        return picks.takeIf { round.has(it) }
    }

    private fun pool() = Executors.newFixedThreadPool(AT_ONCE) { work ->
        Thread(work, "${About.ID} files").apply { isDaemon = true }
    }

    /** An index the site has now. */
    private class Fresh(val index: Index, val body: ByteArray, val tag: String?, val of: Listed)

    /**
     * @property fresh null when there is no other index than the last time's
     * @property isAnswered false when the site did not answer
     */
    private class Asked(val fresh: Fresh?, val isAnswered: Boolean)

    /** The site has one for every version that somebody has translated something for. */
    private val own = listed(game.version)

    /** Until somebody has, there is that of the nearest version we know. */
    private val nearest = About.GAMES.split(';').map { it.trim().split(' ') }.filter { game.loader.name.lowercase() in it }.map { it.first() }
        .takeIf { it.isNotEmpty() }?.let(game::like)?.takeIf { it != game.version }?.let(::listed)

    private fun listed(version: String): Listed {
        val loader = when (game.loader) {
            Loader.FABRIC, Loader.QUILT -> "fabric"
            Loader.FORGE -> "forge"
            Loader.NEOFORGE -> "neoforge"
        }
        return Listed("$version/$loader/$language", isOfOtherGame = version != game.version)
    }

    /** Where the last index came from. */
    private val inUse get() = nearest?.takeIf { it.index == state.text(State.INDEX_OF) } ?: own

    val catalog = Catalog(site, folder, state) { inUse }

    private fun isDue() = state.text(State.INDEX_OF) != inUse.index ||
        System.currentTimeMillis() - state.number(State.CHECKED) !in 0..HALF_A_DAY

    /** The last time's index. */
    private fun last() = inUse.let { if (state.text(State.INDEX_OF) == it.index) folder.read(INDEX)?.let { body -> read(body, it) } else null }

    /** Null when it is time to ask, or when the index has gone from here. */
    private fun known(last: Index?) = when {
        // What is newer waits until somebody takes it, and the last one knows other mods too.
        last != null && !settings.isOn(Switch.UPDATES) -> Asked(null, isAnswered = true)
        isDue() || last == null && state.text(State.TAG) != NONE -> null
        else -> Asked(null, isAnswered = true)
    }

    private fun accept(fresh: Fresh?) {
        if (fresh != null) folder.write(INDEX, fresh.body)
        state.save(
            State.INDEX_OF to (fresh?.of ?: own).index,
            State.TAG to if (fresh == null) NONE else fresh.tag.orEmpty(),
            State.CHECKED to System.currentTimeMillis(),
        )
        turn++
    }

    /** @param installed to be read while the site answers, on a thread that does not end with [pool] */
    private fun ask(last: Index?, until: Deadline, pool: ExecutorService, installed: FutureTask<Installed>?): Asked {
        if (installed != null) Thread(installed, "${About.ID} mods").apply { isDaemon = true }.start()
        val time = if (ready.count == 0L) until
        else until.orIn(if (state.text(State.SILENT) == YES) SHORT_PATIENCE else INDEX_PATIENCE)
        try {
            val tag = if (last == null) null else state.text(State.TAG)?.ifEmpty { null }
            fun get(from: Listed) = from to site.get(from.index, MOST_INDEX, time, tag.takeIf { last?.isOfOtherGame == from.isOfOtherGame })
            // Not on this thread, which has to stop when it is told to.
            val (from, answer) = pool.submit(Callable {
                val first = get(own)
                if (first.second == null && nearest != null && last?.isOfOtherGame != false) get(nearest) else first
            }).get(time.left + GRACE, MILLISECONDS)
            if (state.text(State.SILENT) != null) state.save(State.SILENT to null)
            if (answer?.body != null) {
                val index = read(answer.body, from) ?: throw IOException("no index")
                if (from.isOfOtherGame) log.info("nobody has translated for ${game.version} yet; ${from.index} has what is right there too")
                return Asked(Fresh(index, answer.body, answer.tag, from), true)
            }
            // One that was there is not gone for good; the site is having a bad moment.
            if (answer == null && last != null) throw IOException("the index is not there")
            if (answer == null) accept(null) else state.save(State.CHECKED to System.currentTimeMillis())
            return Asked(null, isAnswered = true)
        } catch (stopped: InterruptedException) {
            throw stopped
        } catch (problem: Exception) {
            log.info("the site has no answer (${problem.cause ?: problem}), so what is here has to do")
            state.save(State.SILENT to YES)
            return Asked(null, isAnswered = false)
        }
    }

    /** Null also for one that makes no sense, as when a computer went off while it was written. */
    private fun read(index: ByteArray, from: Listed): Index? = try {
        Index.read(unpack(index, MOST_INDEX), from.isOfOtherGame)
    } catch (damaged: Exception) {
        null
    }

    private fun publish(made: Joined) {
        publish(made.pack)
        overview = made.overview.also { folder.write(OVERVIEW, it.write()) }
        if (mayCount) {
            val count = Runnable {
                try {
                    count()
                } catch (stopped: InterruptedException) {
                    // The game is in another language now.
                }
            }
            Thread(count, "${About.ID} count").apply { isDaemon = true }.start()
        }
    }

    /** Finds out how much of everything there is to read is translated. The first time for these mods that takes seconds. */
    private fun count() {
        synchronized(counting) {
            if (overview?.isWhole != false) return
            val began = System.nanoTime()
            var tally: Tally? = null
            orElse("could not count the lines") {
                tally = Tally.here(folder, places) ?: Tally.find(game, places, language, if (isCodeKnown) code.lines() else null, folder)
            }
            synchronized(making) {
                if (isStopped) throw InterruptedException()
                val seen = overview ?: return
                val counted = tally?.let { seen.counted(it.parts(pack ?: return, language), it.unknown) } ?: seen.counted(seen.parts, NOT_COUNTED)
                overview = counted
                folder.write(OVERVIEW, counted.write())
                log.info("${counted.ours + counted.own} of ${counted.lines} lines are in $language, counted in ${(System.nanoTime() - began) / 1_000_000} ms")
            }
        }
    }

    private fun publish(made: Pack) {
        val whole = made.withEnglish(code.lines())
        val before = pack
        pack = whole
        if (whole.zip.contentEquals(before?.zip)) return
        keep(whole)
        val pages = whole.pagesUnlike(before)
        if (isUp.count == 0L && pages.any { it.contains(LATE_BOOK) }) areBooksLate = true
        changed(this, pages.isNotEmpty())
    }

    private fun findCode() {
        val scan = Code.scan() ?: return
        try {
            val isNew = code.find(scan)
            isCodeKnown = true
            if (!isNew) return
        } catch (missing: IOException) {
            log.info("nobody looks for texts in code here: ${missing.message}")
            return
        }
        synchronized(making) {
            val whole = (pack ?: Pack.Builder().build()).withEnglish(code.lines())
            keep(whole)
            // Lines in English change nothing a player sees, so the game need not read them now.
            pack = whole
        }
    }

    private companion object {
        const val PACK = "pack.zip"
        const val OVERVIEW = "overview.json.gz"
        const val INDEX = "index.json.gz"
        val NO_INDEX = Index(emptyMap(), emptyList(), emptyList())
        const val NONE = "none"
        const val YES = "yes"

        /** All that is not in the language files. */
        val NOT_COUNTED = Purpose.values().toSet() - Purpose.LANGUAGE
        const val INDEX_PATIENCE = 5_000L
        /** After a start that got no answer. The time for a network that is there, but not long enough to mind. */
        const val SHORT_PATIENCE = 1_500L
        const val LONG = 120_000L
        /** For the few files of what somebody chooses, who sits and waits. */
        const val FOR_ONE = 20_000L
        const val HALF_A_DAY = 12 * 3600 * 1000L
        const val AT_ONCE = 16

        /** Those of Tinkers' Construct and others that are made like it. */
        val LATE_BOOK = Regex("/books?/")

        /** For a game whose end of starting we do not see. */
        const val LONGEST_START = 600_000L
        const val REST = 5_000L
        const val LONGEST_PAUSE = 30 * 60 * 1000L
        const val GRACE = 200L
    }
}
