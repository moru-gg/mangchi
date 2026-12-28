package gg.moru.mangchi.core

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingDeque
import java.util.concurrent.TimeUnit.MILLISECONDS

/** The game's side of [Pictures]. */
interface Textures {
    /** The file the game has under a name such as `create:textures/gui/title.png`; null when there is none. */
    @Throws(IOException::class)
    fun file(name: String): ByteArray?

    /** There is another picture for a name than the game was given, if it has loaded one. */
    fun changed(name: String)
}

/**
 * Pictures with their words in the player's language. They belong to those who made the mods, so the site sends
 * only how they are drawn, and that is done here: out of the files that are installed, while the game runs, on a
 * thread that leaves the game alone. What is drawn once is kept.
 *
 * @param game its folder
 * @param isUp it has started
 * @param rest how long the game is left alone after that
 * @param now the language and the pack of this moment; null when there is none
 */
class Pictures internal constructor(
    private val game: Path, private val folder: Folder, private val site: Site, private val log: Log, private val isUp: CountDownLatch,
    private val rest: Long = REST, private val now: () -> Pair<String, Pack>?,
) {
    /** All there is to draw for one language. */
    private class Known(val language: String, val recipes: Map<String, List<Recipe>>) {
        /** Guide books have the same pages for other languages, `ae2guide/_ja_jp/`, too. */
        private val ours = recipes.keys.filter { name -> LANGUAGE.find(name).let { it == null || it.groupValues[1] == language } }.sorted()

        /** Those that nobody has asked for yet. */
        val left = ConcurrentLinkedQueue(ours)

        /** By the hash of the file. Where two have the same one, it is ours. */
        val names = (recipes.keys + ours).flatMap { name -> recipes.getValue(name).map { it.of to name } }.toMap()
        val drawn: MutableSet<String> = ConcurrentHashMap.newKeySet()

        fun kind(name: String) = recipes[name]?.firstNotNullOfOrNull { it.kind } ?: PictureKind.MENU

        // Only for the thread that draws.

        val keys = HashSet<String>()

        /** Those whose files nobody could read the first time, and those of them that wait for the second. */
        val again = HashSet<String>()
        val unread = ArrayList<String>()

        /** Why a picture stays as it is, by its name. */
        val reasons = LinkedHashMap<String, String>()

        /** The same for as long as the file is what it is. */
        val unlike = LinkedHashMap<String, String>()
        var isThrough = false
    }

    private val painter by lazy { Painter.here() }

    @Volatile
    private var known = Known("", emptyMap())

    @Volatile
    private var textures: Textures? = null

    /** What the game has loaded and is not drawn yet; in front is what somebody has just come to. */
    private val asked = LinkedBlockingDeque<String>()

    /** What the game has under a name: the key of a drawn one, or nothing for the original. */
    private val given = ConcurrentHashMap<String, String>()

    /** Those that somebody wants in his language. */
    @Volatile
    private var on = PictureKind.values().toSet()

    private var await = Runnable {}

    /** @param await until there is a pack, or nobody waits for one any more */
    fun start(textures: Textures, await: Runnable) {
        this.textures = textures
        this.await = await
        val work = Runnable {
            try {
                await.run()
                look()
                isUp.await(LONGEST_START, MILLISECONDS)
                Thread.sleep(rest)
                while (true) next()
            } catch (stopped: InterruptedException) {
                // The game ends.
            } catch (problem: Throwable) {
                log.warn("pictures stay as they are from now on", problem)
            }
        }
        Thread(work, "${About.ID} pictures").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
        }.start()
    }

    /** @return whether that is something else than before */
    @Synchronized
    fun turn(on: Set<PictureKind>): Boolean {
        val more = on - this.on
        val isSame = on == this.on
        this.on = on
        // Whatever was left out meanwhile has its turn now.
        if (more.isNotEmpty()) known = Known(known.language, known.recipes)
        if (!isSame) asked.putFirst(NOTHING)
        return !isSame
    }

    /** Whether there may be another picture under a name. Asked for all that the game loads. */
    fun has(name: String) = name in known.recipes

    /** How many are drawn. */
    val count get() = known.drawn.size

    /** Whether somebody wants to see that one, if there is one. */
    fun isOn(name: String) = known.kind(name) in on

    /** The name of a file that somebody has under another one. */
    fun nameOf(original: ByteArray) = known.names[sha256(original)]

    /** Whether there is one now for the file that is installed. */
    fun isDrawn(name: String) = name in known.drawn

    /**
     * What the game should load under a name.
     *
     * @param original the file it is about to load
     * @return null for just that file, also as long as the other one is not drawn
     */
    fun instead(name: String, original: ByteArray): ByteArray? {
        val known = known
        val (key, _) = find(known, name, original) ?: return null
        val drawn = drawn(key)
        given[name] = if (drawn == null) NOTHING else key
        if (drawn == null) {
            // Somebody may have deleted what was there.
            known.drawn -= name
            ask(name)
        }
        return drawn
    }

    /** The game has loaded the original, since somebody wants to see that. He may want the other one soon. */
    fun leave(name: String) {
        given[name] = NOTHING
        ask(name)
    }

    private fun ask(name: String) {
        if (!isDrawn(name)) asked.putFirst(name)
    }

    /** The file that is installed under a name; null when there is none. */
    @Throws(IOException::class)
    fun original(name: String): ByteArray? =
        if (':' in name) textures?.file(name) else find(name)?.let(Files::readAllBytes)

    /** Recipes know a path in small letters only. */
    private fun find(path: String): Path? {
        var at = game
        for (name in path.split('/')) {
            at = at.resolve(name).takeIf { Files.exists(it) }
                ?: (if (Files.isDirectory(at)) Files.newDirectoryStream(at).use { all -> all.find { it.fileName.toString().lowercase(Locale.ROOT) == name } } else null)
                ?: return null
        }
        return at.takeIf { Files.isRegularFile(it) }
    }

    /** The game goes on in another language, whose pack is on its way. */
    internal fun lookLater() = asked.putFirst(LATER)

    /** There may be other recipes now. */
    @Synchronized
    internal fun look() {
        val now = now()
        val language = now?.first.orEmpty()
        val recipes = now?.second?.pictures.orEmpty()
        if (known.language == language && known.recipes == recipes || painter?.version == null) return
        known = Known(language, recipes)
        asked.putFirst(NOTHING)
        // Not all that the game has loaded is loaded again for another language.
        for ((name, key) in given) if (key != NOTHING && name !in recipes) {
            given -= name
            textures?.changed(name)
        }
    }

    private var pause = 0L

    private fun next() {
        // Nobody looks at the others yet, and somebody plays on this computer. So half of the time belongs to him.
        val name = asked.pollFirst(pause, MILLISECONDS) ?: known.left.poll()
        val began = System.nanoTime()
        if (name == LATER) {
            await.run()
            look()
        } else if (name != null) {
            draw(known, name)
        } else if (known.unread.isNotEmpty()) {
            // The game reads its packs again, and that takes a while.
            val first = asked.pollFirst(rest, MILLISECONDS)
            if (first != null) return asked.putFirst(first)
            known.left += known.unread
            known.unread.clear()
        } else {
            if (!known.isThrough) end(known)
            asked.putFirst(asked.takeFirst())
        }
        pause = minOf((System.nanoTime() - began) / 1_000_000, LONGEST_PAUSE)
    }

    private fun draw(known: Known, name: String) {
        if (name !in known.recipes || name in known.reasons) return
        known.unlike -= name
        val original = try {
            original(name) ?: return
        } catch (closed: IOException) {
            if (known.again.add(name)) known.unread += name else known.unlike[name] = "nobody could read it: ${closed.message ?: closed.cause}"
            return
        }
        val (key, recipe) = find(known, name, original) ?: return run { known.unlike[name] = "it is another picture here" }
        // What was drawn before is kept for the day it is wanted again.
        known.keys += key
        if (!isOn(name)) return
        if (drawn(key) == null) {
            val reason = folder.read(why(key))?.let { String(it, Charsets.UTF_8) } ?: make(key, recipe, known.language, original)
            if (reason != null) {
                known.reasons[name] = reason
                return
            }
        }
        known.drawn += name
        if (given[name] != key) textures?.changed(name)
    }

    /** @return why there is none now */
    private fun make(key: String, recipe: Recipe, language: String, original: ByteArray): String? {
        val painter = painter ?: return "nobody draws"
        painter.load(folder.path)
        val fonts = folder.path.resolve(FONTS)
        var drawn = painter.draw(language, original, recipe.json, fonts)
        if (drawn is Drawn.Fonts) {
            // There may be a network the next time, so this is not written down.
            if (!drawn.hashes.all(::fetch)) return "a font did not come"
            drawn = painter.draw(language, original, recipe.json, fonts)
        }
        return when (drawn) {
            is Drawn.Picture -> {
                folder.write(file(key), drawn.png + digest(drawn.png))
                if (drawn(key) == null) "nothing can be kept" else null
            }
            is Drawn.Fonts -> "a font is damaged"
            is Drawn.Not -> drawn.reason.also { folder.write(why(key), it.toByteArray()) }
        }
    }

    private fun fetch(font: String): Boolean {
        val here = Launcher(folder).font(font) ?: return fetchFromSite(font)
        folder.write("$FONTS/$font.ttf", here)
        return true
    }

    private fun fetchFromSite(font: String): Boolean = try {
        val until = Deadline.after(LONG)
        val file = site.get("$FONTS/$font.gz", MOST_FONT, until)?.body?.let { unpacked(it, MOST_FONT) }
        val isRight = file != null && sha256(file) == font
        if (isRight) {
            // Whoever has a font has its licence with it.
            site.get("$FONTS/$font.txt", MOST_LICENCE, until)?.body?.let { folder.write("$FONTS/$font.txt", it) }
            folder.write("$FONTS/$font.ttf", file)
        }
        isRight
    } catch (silent: IOException) {
        false
    }

    /** Each one has had its turn. */
    private fun end(known: Known) {
        known.isThrough = true
        if (known.recipes.isEmpty() || on.isEmpty()) return
        folder.forgetAllBut(FOLDER, known.keys.flatMap { listOf(file(it), why(it)) }.map { it.substringAfter('/') })
        val reasons = known.reasons + known.unlike
        val why = reasons.entries.take(MOST_REASONS).joinToString("") { (name, reason) -> "\n  $name: $reason" }
        val off = known.recipes.keys.count { !isOn(it) }
        log.info(
            "${known.drawn.size} of ${known.recipes.size} pictures are in ${known.language}, $off are turned off, " +
                "${reasons.size} stay as they are, the others are not here$why",
        )
    }

    /** What a picture is kept under, which is another one for another file, other words or another library. */
    private fun find(known: Known, name: String, original: ByteArray): Pair<String, Recipe>? {
        val recipes = known.recipes[name] ?: return null
        val hash = sha256(original)
        val recipe = recipes.firstOrNull { it.of == hash } ?: return null
        return sha256("$hash ${known.language} ${painter?.version} ${recipe.json}".toByteArray()) to recipe
    }

    /** Its hash lies behind it. Half a file would be a hole where the picture was. */
    private fun drawn(key: String): ByteArray? {
        val kept = folder.read(file(key)) ?: return null
        val size = kept.size - HASH_SIZE
        if (size <= 0) return null
        val png = kept.copyOf(size)
        return png.takeIf { digest(it).contentEquals(kept.copyOfRange(size, kept.size)) }
    }

    private fun digest(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)

    private fun file(key: String) = "$FOLDER/$key.png"

    private fun why(key: String) = "$FOLDER/$key.txt"

    internal companion object {
        private const val FOLDER = "pictures"
        private const val FONTS = "fonts"
        private const val HASH_SIZE = 32
        private const val MOST_FONT = 32 shl 20
        private const val MOST_LICENCE = 1 shl 20
        private const val MOST_REASONS = 20
        private const val LONG = 120_000L

        /** For a game whose end of starting we do not see. */
        private const val LONGEST_START = 600_000L
        const val REST = 5_000L
        private const val LONGEST_PAUSE = 1_000L

        private val LANGUAGE = Regex("/_([a-z]{2,3}_[a-z]{2,4})/")

        /** No key and no name. As something asked for, it only ends the waiting. */
        private const val NOTHING = ""

        /** No name either: there may be other recipes soon. */
        private const val LATER = "?"
    }
}
