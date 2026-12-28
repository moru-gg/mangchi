package gg.moru.mangchi.core

import java.io.IOException
import java.net.HttpURLConnection
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

/** What can be wrong with a translation, in the site's words. */
enum class Fault(internal val word: String) {
    UNCHANGED("unchanged"), MEANING("meaning"), LETTERS("letters"), CRASH("crash")
}

/**
 * Tells the site how a translation is, when somebody says so and never by itself. What does not arrive waits
 * in a file for the next time there is a network, also after the game has ended.
 */
class Checks internal constructor(private val game: Game, private val folder: Folder, private val address: String) {
    enum class State { NOTHING, SENDING, SENT, REFUSED, WAITING }

    private class Answer(val state: State, val pause: Long = 0)

    /** Of what was said since the last [begin]. */
    @Volatile
    var state = State.NOTHING
        private set

    /** What the site has not heard yet, the oldest first. The file has the same. */
    private val waiting by lazy { saved().toMutableList() }
    private var sender: Thread? = null

    /** Ends a pause when somebody says something new. */
    private val hurry = Semaphore(0)

    /**
     * What is sent, to the letter. There is nothing in it of who plays or which mods there are.
     *
     * @param faults none when it works
     */
    fun text(translation: Credit, faults: Set<Fault>, at: Instant = Instant.now()): String {
        fun quoted(text: String) = StringBuilder().also { Json.write(text, it) }.toString()
        val why = faults.sorted().joinToString(", ") { quoted(it.word) }
        return listOfNotNull(
            "\"translation\": ${quoted(translation.id)}",
            "\"works\": ${faults.isEmpty()}",
            if (faults.isEmpty()) null else "\"why\": [$why]",
            "\"minecraft\": ${quoted(game.version)}",
            "\"loader\": ${quoted(game.loader.name.lowercase())}",
            "\"client\": ${quoted(About.VERSION)}",
            "\"at\": ${quoted(at.truncatedTo(ChronoUnit.SECONDS).toString())}",
        ).joinToString(",\n    ", "{\n  \"checks\": [{\n    ", "\n  }]\n}")
    }

    /** Somebody is about to say something else. */
    fun begin() {
        state = State.NOTHING
    }

    /** @param text from [text] */
    fun send(text: String) {
        state = State.SENDING
        change {
            // Of two about the same translation only the later one counts, so the earlier need not go at all.
            removeAll { translation(it) == translation(text) }
            if (size == MOST) removeAt(0)
            add(text)
        }
        if (!deliver()) hurry.release()
    }

    /** Sends what has waited, unless that is being done. */
    @Synchronized
    internal fun deliver(): Boolean {
        if (sender != null || waiting.isEmpty()) return false
        sender = Thread(::work, "${About.ID} checks").apply { isDaemon = true }.also { it.start() }
        return true
    }

    private fun work() {
        while (true) {
            val next = next() ?: return
            val answer = try {
                post(next)
            } catch (offline: IOException) {
                game.log.info("the site has not heard it yet: $offline")
                Answer(State.WAITING, LATER)
            }
            if (answer.state == State.WAITING) {
                state = State.WAITING
                hurry.tryAcquire(answer.pause, TimeUnit.MILLISECONDS)
            } else {
                change { remove(next) }
                if (isDone()) state = answer.state
            }
        }
    }

    @Synchronized
    private fun next(): String? = waiting.firstOrNull().also { if (it == null) sender = null }

    @Synchronized
    private fun isDone() = waiting.isEmpty()

    private fun post(text: String): Answer {
        val reply = post(address, text)
        return when {
            reply.status == HttpURLConnection.HTTP_OK -> Answer(State.SENT)
            reply.status == TOO_MANY || reply.status >= 500 -> Answer(State.WAITING, reply.pause ?: LATER)
            else -> Answer(State.REFUSED).also { game.log.info("the site does not take it: HTTP ${reply.status}") }
        }
    }

    private fun translation(text: String): Any? = try {
        (((Json.read(text) as? Map<*, *>)?.get("checks") as? List<*>)?.firstOrNull() as? Map<*, *>)?.get("translation")
    } catch (damaged: JsonError) {
        null
    }

    private fun saved(): List<String> = try {
        (folder.read(NAME)?.let { Json.read(String(it, Charsets.UTF_8)) } as? List<*>).orEmpty().filterIsInstance<String>()
    } catch (damaged: JsonError) {
        emptyList()
    }

    @Synchronized
    private fun change(change: MutableList<String>.() -> Unit) {
        waiting.change()
        if (waiting.isEmpty()) return folder.delete(NAME)
        folder.write(NAME, StringBuilder().also { Json.write(waiting, it) }.toString().toByteArray())
    }

    private companion object {
        const val NAME = "checks.json"
        const val MOST = 50
        const val TOO_MANY = 429
        const val LATER = 600_000L
    }
}
