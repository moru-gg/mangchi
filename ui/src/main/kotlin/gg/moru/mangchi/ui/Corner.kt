package gg.moru.mangchi.ui

import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.BitSet

/** Finds the corner of a screen where a button covers nothing and nobody covers it. */
class Corner {
    private var screen: Any? = null
    private var across = 0
    private var down = 0
    private var width = 0
    private var since = 0L
    private val taken = ArrayList<IntArray>()
    /** Where something is that is no button. Nobody may see anything of it: a text can be empty. */
    private val claimed = ArrayList<IntArray>()
    private var last = -1

    /** When this screen came up in this size, how often somebody has looked since, and when it is time to. */
    private var opened = 0L
    private var looked = 0
    private var times = AGAIN
    private var hasFaded = false
    /** How much stands at each corner: where the button would be, and where the icon alone. Null until somebody has looked. */
    private var drawn: Array<IntArray>? = null
    /** The same for every screen there was, so that the button is where it was as soon as one comes again. */
    private val before = HashMap<List<Any>, Array<IntArray>>()

    /** False when there is no room anywhere, and until it is clear where there is. */
    var isFree = false
        private set

    /** Whether there is room for more than the icon. */
    var isWide = true
        private set
    var x = 0
        private set
    var y = 0
        private set

    /**
     * Some mods move what they have put on a screen, but asking each thing where it is takes longer than drawing
     * the button.
     *
     * @param width of the button
     * @param now in milliseconds
     * @return whether it is time to name what is on the screen with [take] and to [find]
     */
    fun begin(screen: Any, across: Int, down: Int, width: Int, now: Long): Boolean {
        val isNew = screen !== this.screen || across != this.across || down != this.down || width != this.width
        if (!isNew && now - since < OLD) return false
        if (isNew) {
            opened = now
            looked = 0
            drawn = before[listOf(screen.javaClass, across, down, width)]
        }
        this.screen = screen
        this.across = across
        this.down = down
        this.width = width
        since = now
        taken.clear()
        claimed.clear()
        return true
    }

    fun take(x: Int, y: Int, width: Int, height: Int) = add(taken, x, y, width, height)

    private fun add(places: MutableList<IntArray>, x: Int, y: Int, width: Int, height: Int) {
        // Something as large as the screen is a background.
        if (width > 0 && height > 0 && width.toLong() * height * 5 < across.toLong() * down * 4) places += intArrayOf(x, y, width, height)
    }

    /**
     * What is no button of the game, but may say where it is: FancyMenu's pictures and texts do. They are not
     * the game's, so nothing else of them is known here.
     */
    fun take(other: Any) {
        val ask = PLACES.get(other.javaClass) ?: return
        try {
            if (ask.size == 5 && ask[4].invoke(other) == false) return
            val (x, y, width, height) = ask.take(4).map { it.invoke(other) as Int }
            add(claimed, x, y, width, height)
        } catch (hidden: ReflectiveOperationException) {
            // One thing less to go out of the way of.
        }
    }

    /**
     * The game's own notices hang in the upper right over everything, and one that waits for the player stays:
     * Cobblemon's does until he has chosen his first. How many rows they take is in the only [BitSet] they have;
     * before 1.19 they have an array with a place for each row.
     */
    fun takeNotices(notices: Any) {
        val rows = ROWS.get(notices.javaClass) ?: return
        try {
            val used = when (val known = rows.get(notices)) {
                is BitSet -> known.length()
                else -> (known as Array<*>).indexOfLast { it != null } + 1
            }
            take(across - NOTICE, 0, NOTICE, used * NOTICE_ROW)
        } catch (hidden: ReflectiveOperationException) {
            // As above.
        }
    }

    /**
     * A title is often a picture, and nothing says where that is but the pixels. To read them makes the graphics card
     * wait, so it is done a few times and not in every frame, and never in the first one of a screen.
     *
     * @param isTitle the first one of a start fades in, which takes two seconds
     * @param isCovered whether the button is in the picture once it is there, so that nobody can look again
     * @return whether it is time for [look], once for each time
     */
    fun looks(now: Long, isTitle: Boolean, isCovered: Boolean): Boolean {
        if (looked == 0) times = if (isTitle && !hasFaded) FIRST else AGAIN
        if (isCovered && drawn != null) return false
        if (looked == times.size) {
            if (drawn == null && now - opened > times.last() + LATE) look { _, _, _, _ -> null }
            return false
        }
        if (now - opened < times[looked]) return false
        looked++
        hasFaded = hasFaded || isTitle
        return true
    }

    fun look(sight: Sight) {
        val screen = screen ?: return
        val drawn = Array(4) { corner ->
            val top = top(corner) - GAP
            val pixels = try {
                sight.at(left(corner, width) - GAP, top, width + 2 * GAP, SIDE + 2 * GAP)
            } catch (unreadable: Throwable) {
                // The button is worth more than its best place.
                null
            }
            if (pixels == null) IntArray(2) else {
                val scale = maxOf(1, pixels.height / (SIDE + 2 * GAP))
                val icon = minOf((SIDE + 2 * GAP) * scale, pixels.width)
                val isLeft = left(corner, SIDE) == MARGIN
                intArrayOf(
                    Sharp.edges(pixels, 0, pixels.width, scale),
                    Sharp.edges(pixels, if (isLeft) 0 else pixels.width - icon, if (isLeft) icon else pixels.width, scale),
                )
            }
        }
        this.drawn = drawn
        // As many as a window has sizes while somebody pulls at it.
        if (before.size > MOST) before.clear()
        before[listOf(screen.javaClass, across, down, width)] = drawn
        find()
    }

    private fun left(corner: Int, size: Int) = if (corner < 2) across - size - MARGIN else MARGIN

    private fun top(corner: Int) = if (corner % 2 == 0) MARGIN else down - SIDE - ABOVE_TEXT

    /**
     * Upper right, lower right above the line of copyright, upper left, lower left: the first that is free, and
     * the one of the last time as long as it is. When something is drawn at all of them, where there is least of it.
     */
    fun find() {
        isFree = false
        val drawn = drawn ?: return
        var least = Int.MAX_VALUE
        for (wide in booleanArrayOf(true, false)) {
            if (least < LETTER) return
            val size = if (wide) width else SIDE
            val order = if (last >= 0) listOf(last) + (0..3) else (0..3).toList()
            // The icon alone always covers less, but it is only better than the word where it covers nothing.
            if (isFree) least = LETTER
            for (corner in order) {
                if (isIn(taken, corner, size)) continue
                val seen = drawn[corner][if (wide) 0 else 1]
                val much = if (seen >= LETTER) seen else if (isIn(claimed, corner, size)) 1 else 0
                if (much >= least) continue
                isFree = true
                isWide = wide
                x = left(corner, size)
                y = top(corner)
                least = much
                if (much < LETTER) last = corner
                if (much == 0) return
            }
        }
    }

    private fun isIn(places: List<IntArray>, corner: Int, size: Int): Boolean {
        val left = left(corner, size)
        val top = top(corner)
        return places.any { (x, y, width, height) ->
            left < x + width + GAP && x < left + size + GAP && top < y + height + GAP && y < top + SIDE + GAP
        }
    }

    private companion object {
        /** How high every button of the game is. */
        const val SIDE = 20
        const val MARGIN = 5
        const val ABOVE_TEXT = 16
        const val GAP = 2
        const val OLD = 250
        /** As long as the edges of one letter are. */
        const val LETTER = 10
        /** In milliseconds since a screen came up. */
        val FIRST = longArrayOf(2_200, 5_000)
        val AGAIN = longArrayOf(100, 1_000, 5_000)
        const val LATE = 1_000
        const val MOST = 100
        const val NOTICE = 160
        const val NOTICE_ROW = 32

        val ROWS = object : ClassValue<Field?>() {
            override fun computeValue(type: Class<*>): Field? = try {
                val fields = generateSequence<Class<*>>(type) { it.superclass }.flatMap { it.declaredFields.asSequence() }
                (fields.firstOrNull { it.type == BitSet::class.java } ?: fields.firstOrNull { it.type.componentType?.isPrimitive == false })
                    ?.also { it.isAccessible = true }
            } catch (locked: RuntimeException) {
                null
            }
        }

        val PLACES = object : ClassValue<List<Method>?>() {
            override fun computeValue(type: Class<*>): List<Method>? = try {
                val place = listOf("getAbsoluteX", "getAbsoluteY", "getAbsoluteWidth", "getAbsoluteHeight").map(type::getMethod)
                val shown = type.methods.filter { it.name == "shouldRender" && it.parameterCount == 0 }
                (place + shown.take(1)).onEach { it.isAccessible = true }
            } catch (unknown: NoSuchMethodException) {
                null
            } catch (locked: RuntimeException) {
                null
            }
        }
    }
}
