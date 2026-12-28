package gg.moru.mangchi.core

import java.io.IOException

/** The file of everything there is to choose from: here from the last time, and on the site. */
internal class Catalog(private val site: Site, private val folder: Folder, private val state: State, private val list: () -> Listed) {
    /** As it was the last time; null when it has not been here. */
    fun here(): Choices? {
        val list = list()
        return if (state.text(State.CHOICES_OF) == list.choices) folder.read(NAME)?.let { read(it, list) } else null
    }

    /**
     * @return whether there is another one now
     * @throws IOException when the site does not answer
     */
    fun ask(until: Deadline): Boolean {
        val list = list()
        val path = list.choices
        val tag = if (here() == null) null else state.text(State.CHOICES_TAG)
        // One that was there is not gone for good; the site is having a bad moment.
        val answer = site.get(path, MOST_CHOICES, until, tag) ?: throw IOException("$path is not there")
        val body = answer.body ?: return false
        if (read(body, list) == null) throw IOException("$path makes no sense")
        folder.write(NAME, body)
        state.save(State.CHOICES_OF to path, State.CHOICES_TAG to answer.tag)
        return true
    }

    private fun read(body: ByteArray, list: Listed): Choices? = try {
        Choices.read(unpack(body, MOST_CHOICES), list.isOfOtherGame)
    } catch (damaged: Exception) {
        null
    }

    private companion object {
        const val NAME = "choices.json.gz"
    }
}
