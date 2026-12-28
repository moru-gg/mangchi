package gg.moru.mangchi.core

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.ArrayDeque
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit.MILLISECONDS
import java.util.concurrent.TimeUnit.SECONDS
import java.util.function.Consumer
import java.util.function.Function

/**
 * A text that the player has changed himself. It holds for as long as the game still has [source] in English there.
 *
 * @property key by which the game's language has it
 * @property before what the translation said; null when there was none
 */
class Edit(val key: String, val mod: String, val source: String, val before: String?, val text: String, val at: Long)

/** What somebody is writing and has not put in yet. */
class Draft(val key: String, val text: String)

/**
 * All of it at one time, to go back to: kept by the player, or a file that he got from somebody.
 *
 * @property name what he has called it, or the file; empty for one that has only a time
 */
class Saved internal constructor(val name: String, val at: Long, val modpack: String?, val edits: List<Edit>, internal val file: Path?) {
    constructor(name: String, at: Long, modpack: String?, edits: List<Edit>) : this(name, at, modpack, edits, null)
}

/** A text that another save would change. [now] and [then] are null where nobody has changed the translation. */
class EditChange(val key: String, val mod: String, val source: String, val now: String?, val then: String?)

/** A text that has not the same values, colors and tags in it as its English. */
class Unfit(val edit: Edit, val unlike: Unlike) : IllegalArgumentException("${edit.key} has not what its English has in it")

/**
 * A file that cannot be taken.
 *
 * @property language the one it is in, when that is why
 */
class Unreadable(val reason: Reason, val language: String? = null) : IOException(listOfNotNull(reason, language).joinToString(" ")) {
    enum class Reason {
        /** There is none, or nobody may read it. */
        GONE,

        /** It is something else, or damaged. */
        NOT_OURS,

        /** A later version of the mod has made it. */
        TOO_NEW,
        OTHER_LANGUAGE,
        TOO_LARGE,
        TOO_MANY,
    }
}

/**
 * What the player has changed in one language. It lies over every translation, and is kept as soon as he does it.
 *
 * A change is there when the method is back, and the file is written beside it. Only making one of these, and [saves], [save],
 * [forget], [write] and [read], takes as long as the disk does.
 */
class Edits internal constructor(private val folder: Folder, val language: String, private val log: Log) {
    private val name = "$FOLDER/$language.json"
    private val file = folder.path.resolve(name)
    private val ofSaves = folder.path.resolve("$FOLDER/saves/$language")

    private val edits = HashMap<String, Edit>()

    /** What was there before each step, for the keys that it has changed. The last one is the first. */
    private val steps = ArrayDeque<Map<String, Edit?>>()

    /** [edits] in their order, until something changes. */
    private var list: List<Edit>? = null
    private var begun: Draft? = null
    private var isKept = true
    private var isDraftDue = false

    /** Another number after every change. */
    @Volatile
    var turn = 0
        private set

    @Volatile
    private var whenChanged: Consumer<Set<String>>? = null

    /** Held by who reads or writes the file. The next two belong to that. */
    private val keeping = Any()

    /** What was in the file when this game had to do with it last, and by what we know whether it is still the same one. */
    private var seen = emptyMap<String, Edit>()
    private var stamp = ""
    private val later by lazy {
        // What somebody puts in right before he leaves gets there too.
        Runtime.getRuntime().addShutdownHook(Thread(::keep))
        ScheduledThreadPoolExecutor(1) { Thread(it, "${About.ID} edits").apply { isDaemon = true } }.apply {
            // Each language has its own, and nobody needs the thread once all is in the file.
            setKeepAliveTime(1, SECONDS)
            allowCoreThreadTimeOut(true)
        }
    }

    /** In the order they were made. */
    val all: List<Edit>
        @Synchronized get() = list ?: edits.values.sortedBy { it.at }.also { list = it }
    val canUndo: Boolean @Synchronized get() = steps.isNotEmpty()

    /** Written once in a second at most, for somebody is still at it. It is gone once the text is put in. */
    var draft: Draft?
        @Synchronized get() = begun
        @Synchronized set(draft) {
            if (draft?.key == begun?.key && draft?.text == begun?.text) return
            begun = draft
            isKept = false
            if (!isDraftDue) later.schedule(::keepDraft, A_MOMENT, MILLISECONDS)
            isDraftDue = true
        }

    init {
        try {
            val known = known()
            known?.edits?.associateByTo(edits) { it.key }
            seen = HashMap(edits)
            begun = known?.draft
        } catch (unreadable: IOException) {
            log.warn("what was changed by hand is not here", unreadable)
        }
    }

    @Synchronized
    operator fun get(key: String): Edit? = edits[key]

    /**
     * What the game shows of them: a text whose English is another one by now rests until that comes back.
     *
     * @param english what the game has for a key; null where nobody knows
     */
    fun shown(english: Function<String, String?>): Map<String, String> =
        all.filter { holds(it, english) }.associate { it.key to it.text }

    private fun holds(edit: Edit, english: Function<String, String?>) =
        // Of a text without a key of its own the key has the English in it.
        if (edit.key.startsWith(Join.IN_CODE)) edit.key.endsWith("." + SourceHash.hex(edit.source)) else english.apply(edit.key) == edit.source

    /**
     * Puts [text] in for all of [rows] at once, which is one step back too.
     *
     * @throws Unfit when it has not all that the English has, and then nothing changes
     */
    fun put(rows: Collection<TextRow>, text: String) {
        val now = System.currentTimeMillis()
        put(rows.map { Edit(it.key, it.mod, it.source, it.translation, text, now) })
    }

    /** The same with a text for each. */
    fun put(edits: List<Edit>) {
        val news = HashMap<String, Edit?>()
        for (edit in edits) {
            val text = Pieces.readable(edit.source, edit.text)
            Pieces.unlike(edit.source, text)?.let { throw Unfit(edit, it) }
            // Nothing is changed by what the game says anyway.
            val isNothing = text == (edit.before ?: edit.source)
            news[edit.key] = if (isNothing) null else Edit(edit.key, edit.mod, edit.source, edit.before, text, edit.at)
        }
        if (draft?.key in news) draft = null
        change(news)
    }

    /** These say again what the translation has. */
    fun drop(keys: Collection<String>) = change(keys.associateWith { null })

    /** Takes the last step back. */
    fun undo() {
        synchronized(this) { steps.poll() }?.let { change(it, isStep = false) }
    }

    /** @param news null for what the translation has again */
    private fun change(news: Map<String, Edit?>, isStep: Boolean = true) {
        val before = HashMap<String, Edit?>()
        synchronized(this) {
            for ((key, edit) in news) {
                val last = edits[key]
                if (last?.text == edit?.text && last?.source == edit?.source) continue
                before[key] = last
                if (edit == null) edits -= key else edits[key] = edit
            }
            if (before.isEmpty()) return
            if (isStep) steps.push(before)
            if (steps.size > MOST_STEPS) steps.removeLast()
            list = null
            isKept = false
            turn++
        }
        later.execute(::keep)
        whenChanged?.accept(before.keys)
    }

    private fun keepDraft() {
        synchronized(this) { isDraftDue = false }
        keep()
    }

    /** What has changed is in the file when this is back. */
    internal fun keep(): Unit = synchronized(keeping) {
        if (synchronized(this) { isKept }) return
        if (stamp(file) != stamp) try {
            known()?.let(::join)
        } catch (unreadable: IOException) {
            // Nobody knows what is in it now. With the next change it is looked at again.
            return
        }
        val (all, draft) = synchronized(this) {
            isKept = true
            all to begun
        }
        val bytes = EditFile(all, draft).bytes(language)
        val before = stamp(file)
        folder.write(name, bytes)
        stamp = stamp(file)
        // Nothing can be written on a full disk. With the next change, and at the end, it is tried again.
        if (stamp == before && !readOrNull(file).contentEquals(bytes)) synchronized(this) { isKept = false } else seen = all.associateBy { it.key }
    }

    /**
     * What is in the file now; null when there is none.
     *
     * @throws IOException when there is one that must not be written over
     */
    private fun known(): EditFile? {
        val now = stamp(file)
        if (!Files.exists(file)) return null
        val aside = file.resolveSibling("$language ${time(System.currentTimeMillis())}.json")
        val known = try {
            EditFile.read(file, language, isOwn = true)
        } catch (unreadable: Unreadable) {
            if (unreadable.reason == Unreadable.Reason.GONE) throw unreadable
            // It may be all that somebody has written, or for a later version of the mod.
            Files.move(file, aside)
            log.warn("${file.fileName} makes no sense and is ${aside.fileName} now", unreadable)
            return null
        }
        if (known.left > 0) {
            Files.copy(file, aside)
            log.info("${known.left} of the texts in ${file.fileName} have not what their English has in them; ${aside.fileName} has them still")
            // Else there would be another one at every start.
            synchronized(this) { isKept = false }
            later.execute(::keep)
        }
        stamp = now
        return known
    }

    /** Another game has written the file since. What only one of the two has changed is as that one has it, and else the later one counts. */
    private fun join(others: EditFile) {
        val theirs = others.edits.associateBy { it.key }
        val news = HashMap<String, Edit?>()
        for (key in seen.keys + theirs.keys) {
            val last = seen[key]
            val their = theirs[key]
            val own = this[key]
            if (!isSame(their, last) && (isSame(own, last) || their != null && their.at > (own?.at ?: 0))) news[key] = their
        }
        change(news, isStep = false)
    }

    private fun isSame(one: Edit?, other: Edit?) = one?.text == other?.text && one?.at == other?.at

    /** The newest first. */
    val saves: List<Saved>
        get() = try {
            Files.newDirectoryStream(ofSaves, "*.json").use { it.toList() }.mapNotNull {
                try {
                    read(it, isOwn = true)
                } catch (damaged: IOException) {
                    null
                }
            }.sortedByDescending { it.at }
        } catch (none: IOException) {
            emptyList()
        }

    /** @throws IOException when it cannot be written */
    @JvmOverloads
    fun save(modpack: String?, name: String = ""): Saved {
        var at = System.currentTimeMillis()
        // Its name is its time to the second.
        while (Files.exists(ofSaves.resolve("${time(at)}.json"))) at += 1000
        val saved = Saved(name, at, modpack, all, ofSaves.resolve("${time(at)}.json"))
        EditFile(saved.edits, name = name, modpack = modpack, at = at).write(saved.file!!, language)
        return saved
    }

    /** @throws IOException when it cannot be deleted */
    fun forget(saved: Saved) {
        saved.file?.let(Files::deleteIfExists)
    }

    /** What the player would see another text for if he went on with [saved]. */
    fun compare(saved: Saved): List<EditChange> {
        val theirs = saved.edits.associateBy { it.key }
        return (all + saved.edits).distinctBy { it.key }.mapNotNull {
            val now = this[it.key]?.text
            val then = theirs[it.key]?.text
            if (now == then) null else EditChange(it.key, it.mod, it.source, now, then)
        }
    }

    /** Goes on with [saved] and with nothing else. Is one step back as well. */
    fun load(saved: Saved) = change(all.associate { it.key to null } + saved.edits.associateBy { it.key })

    /** Writes a file for somebody else. */
    @Throws(IOException::class)
    fun write(to: Path, modpack: String?) =
        EditFile(all, name = to.fileName.toString().removeSuffix(".json"), modpack = modpack, at = System.currentTimeMillis()).write(to, language)

    /** @throws Unreadable when it is none for this */
    @Throws(IOException::class)
    fun read(from: Path): Saved = read(from, isOwn = false)

    private fun read(from: Path, isOwn: Boolean): Saved {
        val file = EditFile.read(from, language, isOwn)
        val at = file.at ?: file.edits.maxOfOrNull { it.at } ?: 0
        return Saved(file.name ?: from.fileName.toString().removeSuffix(".json"), at, file.modpack, file.edits, from.takeIf { isOwn })
    }

    /** Runs with the keys of what has changed, on the thread that did it. There is one for the whole game; a screen looks at [turn]. */
    fun whenChanged(action: Consumer<Set<String>>) {
        whenChanged = action
    }

    private companion object {
        const val FOLDER = "edits"
        const val MOST_STEPS = 200
        const val A_MOMENT = 1000L

        /** As a file is called by it. */
        fun time(at: Long): String = DateTimeFormatter.ofPattern("yyyy-MM-dd HH-mm-ss").format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()))
    }
}
