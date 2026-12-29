package gg.moru.mangchi.core

/**
 * What a player is told without wanting to know: once that there are translations, and once for each of the
 * modpack, a few days later, whether it is any good.
 *
 * @param isShown whether he sees those translations at the moment
 */
class Notices internal constructor(
    private val state: State, private val clock: () -> Long, private val isOn: () -> Boolean, private val isShown: () -> Boolean,
    private val overview: () -> Overview?,
) {
    enum class Notice { THERE, GOOD }

    @Volatile
    private var began: Long? = null

    /** The game has started, and all that was here for it is in it. */
    internal fun begin() {
        began = clock()
        val now = overview()?.modpack?.id?.takeIf { isShown() } ?: return
        val before = if (state.text(State.STARTS_WITH) == now) state.number(State.STARTS) else 0L
        state.save(State.STARTS_WITH to now, State.STARTS to before + 1)
    }

    /** He has turned them on: what he saw before was none of them. */
    internal fun turnedOn() {
        if (began != null) began = clock()
    }

    /** What there is to say now, if anything. */
    fun due(): Notice? = when {
        !isOn() -> null
        state.text(State.TOLD) == null -> Notice.THERE.takeIf { overview().let { it != null && it.isWhole && it.ours > 0 } }
        isTried() -> Notice.GOOD.takeIf { overview()?.modpack?.id == state.text(State.STARTS_WITH) }
        else -> null
    }

    private fun isTried(): Boolean {
        val time = clock() - (began ?: return false)
        return isShown() && time > A_WHILE && state.number(State.STARTS) >= ENOUGH_STARTS && state.text(State.ASKED) != state.text(State.STARTS_WITH)
    }

    /** The player has seen it, or has said by himself what it asks for. */
    fun end(notice: Notice) = when (notice) {
        Notice.THERE -> state.save(State.TOLD to "yes")
        Notice.GOOD -> state.save(State.ASKED to state.text(State.STARTS_WITH))
    }

    /** Not now. */
    fun askLater() = state.save(State.STARTS to 0L)

    private companion object {
        const val ENOUGH_STARTS = 3

        /** In a game that has gone wrong nobody gets this far. */
        const val A_WHILE = 20 * 60 * 1_000_000_000L
    }
}
