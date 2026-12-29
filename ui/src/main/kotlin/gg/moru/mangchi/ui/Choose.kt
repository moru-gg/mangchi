package gg.moru.mangchi.ui

import gg.moru.mangchi.core.Candidate
import gg.moru.mangchi.core.Choosing
import gg.moru.mangchi.core.Credit
import kotlin.math.max
import kotlin.math.round

/** The wide page: all mods on the left, and on the right all translations there are of one of them. */
internal class Choose(
    private val shown: Shown, private val choosing: Choosing, private val home: () -> Unit, private val say: (Boolean, Thing?) -> Unit,
) : Page() {
    private enum class Filter { ALL, ENGLISH, CHOSEN }

    private enum class Column(val title: (Words) -> String, val share: Float) {
        WHO(Words::columnWho, 1.55f), WORKS(Words::columnWorks, 0.74f), STARS(Words::columnStars, 0.74f),
        VERSION(Words::columnVersion, 1f), LINES(Words::columnLines, 0.96f)
    }

    /** A row on the right. [candidate] is null for what is there without anybody choosing. */
    private class Option(val candidate: Candidate?, val who: String, val credit: Credit?, val of: String?, val lines: Int)

    private val words = shown.words
    private var query = ""
    private var filter = Filter.ALL
    private val modsAt = Scroll()
    private val optionsAt = Scroll()

    /** The id of the mod whose translations are shown; null for the modpack. */
    private var selected: String? = null
    private var options: List<Option> = emptyList()
    private var optionsFrom: Any? = null

    /** The one that is compared, the one the mouse has come to, and since when. */
    private var previewed: Option? = null
    private var pointed: Option? = null
    private var pointedAt = 0L
    private var example = 0

    /** What was clicked last, which is shown as chosen already while it is on its way. */
    private var pending: Option? = null

    init {
        choosing.prepare()
        shown.look()
        if (shown.credit == null) selected = shown.mods.firstOrNull { it.lines > 0 }?.mod?.id
    }

    override val isLarge get() = true
    override val hasArrows get() = true

    override val note
        get() = when {
            !shown.isOn -> words.moruOff
            choosing.isChanging -> words.changing
            choosing.hasFailed -> words.notReceived
            choosing.isOffline -> words.offline
            choosing.areBooksLate -> words.booksLater
            else -> words.atOnce
        }
    override val noteColor get() = if (!shown.isOn || !choosing.isChanging && (choosing.hasFailed || choosing.isOffline)) Color.WARN else Color.SUBTLE

    override fun width(m: Measures) = m.workAcross

    override fun height(m: Measures) = m.workDown - m.bar - m.foot - 2 * m.line

    override fun leave(): Boolean {
        val had = query.isNotEmpty()
        query = ""
        return had
    }

    override fun bar(c: Controls, left: Float, right: Float, y: Float, height: Float) {
        val m = c.m
        val pad = m.px(4)
        val gap = m.px(1.5f)
        val edge = m.px(1) + m.line
        val tall = m.bar - m.px(8)
        val count = Words.number(shown.mods.size)
        val names = listOf(words.home, words.choose, words.works, words.fails)
        val widths = names.mapIndexed { i, name ->
            round(c.painter.width(name, m.meta, isStrong = true)) + 2 * pad +
                if (i == HERE) m.px(2) + round(c.painter.width(count, m.meta, isStrong = true)) else 0f
        }
        val width = widths.sum() + gap * (names.size - 1) + 2 * edge
        val x = left + middle(right - left, width)
        val top = y + middle(height, tall + 2 * edge)
        c.painter.panel(x, top, width, tall + 2 * edge, m.roundInside, Color.DEEP)
        c.painter.border(x, top, width, tall + 2 * edge, m.roundInside, m.line, Color.LINE_SOFT)
        val text = top + edge + middle(tall, m.meta.line)
        var at = x + edge
        for ((i, name) in names.withIndex()) {
            val enabled = shown.isOn || i < 2
            val isOver = enabled && c.isOver(at, top + edge, widths[i], tall)
            if (i == HERE) c.painter.panel(at, top + edge, widths[i], tall, m.roundInside - m.line.toInt(), Color.SURFACE_2)
            val end = c.text(name, at + pad, text, m.meta, if (!enabled) Color.FAINT else if (i == HERE || isOver) Color.TEXT else Color.MUTED, isStrong = true)
            if (i == HERE) c.text(count, round(end) + m.px(2), text, m.meta, Color.CREAM, isStrong = true)
            if (enabled && c.isClicked(at, top + edge, widths[i], tall)) {
                when (i) {
                    0 -> home()
                    2, 3 -> say(i == 2, thing())
                }
            }
            at += widths[i] + gap
        }
    }

    /** The one whose translations are shown; null for a mod that is not there. */
    private fun thing(): Thing? = if (selected == null) shown.modpack else shown.mods.find { it.mod?.id == selected }

    override fun content(c: Controls, x: Float, y: Float, width: Float, height: Float) {
        shown.look()
        if (!shown.isOn) return moruOff(c, words, x, y, width, height, shown::enable)
        val left = c.m.list
        mods(c, x, y, left - c.m.line, height)
        c.painter.fill(x + left - c.m.line, y, c.m.line, height, Color.LINE_SOFT)
        translations(c, x + left, y, width - left, height)
    }

    // The mods.

    private fun mods(c: Controls, x: Float, y: Float, width: Float, height: Float) {
        val m = c.m
        var top = y
        if (shown.credit != null) {
            val tall = m.px(3.5f) * 2 + max(m.icon, m.body.line) + m.line
            val isOver = c.isOver(x, top, width, tall)
            c.painter.fill(x, top, width, tall - m.line, if (isOver) Color.SURFACE_2 else Color.SURFACE)
            row(c, shown.modpack, x, top, width, tall, isOver)
            c.painter.fill(x, top + tall - m.line, width, m.line, Color.LINE)
            top += tall
        }

        val pad = round(m.padX * 0.7f)
        val chip = m.smallButton - m.px(2)
        val all = c.buttonWidth(words.allAutomatic, Icon.RESET, 3.5f)
        val line = top + m.px(3.5f)
        query = c.search(query, words.find(shown.mods.size), x + pad, line, width - 2 * pad - all - m.px(2.5f))
        val isAny = choosing.isAnythingChosen && !choosing.isChanging
        if (c.button(words.allAutomatic, Icon.RESET, x + width - pad - all, line, Dress.PLAIN, 3.5f, isOn = isAny)) {
            pending = null
            choosing.leaveAllToTheSite()
        }
        val chips = line + m.smallButton + m.px(3)
        var at = x + pad
        for ((kind, name) in listOf(
            Filter.ALL to words.all(shown.mods.size), Filter.ENGLISH to words.inEnglish(shown.english), Filter.CHOSEN to words.chosen(shown.chosen),
        )) {
            if (c.button(name, null, at, chips, if (filter == kind) Dress.CHIP_ON else Dress.CHIP, height = chip)) {
                filter = kind
                modsAt.at = 0f
            }
            at += c.buttonWidth(name, null, 3f) + m.px(2)
        }
        val list = chips + chip + m.px(3.5f)
        c.painter.fill(x, list, width, m.line, Color.LINE_SOFT)

        val seen = seen()
        val listTop = list + m.line
        val room = y + height - listTop
        if (seen.isEmpty()) {
            val said = when {
                query.isNotBlank() -> words.nothingFound
                filter == Filter.ENGLISH -> words.nothingInEnglish
                else -> words.nothingChosen
            }
            c.text(said, x + pad, listTop + m.px(6), m.body, Color.SUBTLE)
        }
        arrows(c, seen, room)
        c.list(x, listTop, width, room, modsAt, seen.size, m.row) { i, rowTop ->
            val isOver = seen[i].lines > 0 && c.isOver(x, rowTop, width, m.row)
            row(c, seen[i], x, rowTop, width, m.row, isOver)
            c.painter.fill(x, rowTop + m.row - m.line, width, m.line, Color.LINE_SOFT)
        }
    }

    private fun seen(): List<Thing> {
        val wanted = query.trim().lowercase()
        return shown.mods.filter { thing ->
            when (filter) {
                Filter.ALL -> true
                Filter.ENGLISH -> thing.isEnglish
                Filter.CHOSEN -> choosing.chosen(thing.mod) != null
            } && (wanted.isEmpty() || wanted in thing.name.lowercase() || wanted in thing.mod!!.id)
        }
    }

    private fun arrows(c: Controls, seen: List<Thing>, room: Float) {
        val all = (if (shown.credit == null) emptyList() else listOf(shown.modpack)) + seen.filter { it.lines > 0 }
        val page = (room / c.m.row).toInt()
        var step = 0
        while (c.keys.take(Key.DOWN)) step++
        while (c.keys.take(Key.UP)) step--
        while (c.keys.take(Key.PAGE_DOWN)) step += page
        while (c.keys.take(Key.PAGE_UP)) step -= page
        if (step == 0 || all.isEmpty()) return
        val to = all[(all.indexOfFirst { it.mod?.id == selected } + step).coerceIn(0, all.size - 1)]
        select(to)
        val at = seen.indexOf(to)
        if (at >= 0) modsAt.show(at * c.m.row, c.m.row, room)
    }

    private fun select(thing: Thing) {
        selected = thing.mod?.id
        optionsAt.at = 0f
        optionsFrom = null
    }

    private fun row(c: Controls, thing: Thing, x: Float, y: Float, width: Float, height: Float, isOver: Boolean) {
        val m = c.m
        val pad = round(m.padX * 0.75f)
        val tall = height - m.line
        val isSelected = thing.lines > 0 && selected == thing.mod?.id
        c.row(x, y, width, tall, isOver, Color.SURFACE_2, if (isSelected) Color.CREAM else 0)
        thing.badge(c, x + pad, y + middle(tall, m.icon), m.icon)

        var right = x + width - pad
        val text = y + middle(tall, m.meta.line)
        if (thing.lines == 0) {
            right = c.textFromRight("—", right, text, m.meta, Color.FAINT)
        } else {
            val isChosen = choosing.chosen(thing.mod) != null
            val tag = if (isChosen) words.isChosen else words.isAutomatic
            right -= c.tagWidth(tag)
            val (color, back) = when {
                isChosen -> Color.CREAM to Color.CREAM_SOFT
                thing.mod == null -> Color.SAGE to Color.SAGE_SOFT
                else -> Color.TEXT_2 to Color.SURFACE_2
            }
            c.tag(tag, right, y + middle(tall, c.tagHeight), color, back)
            val percent = thing.percent?.let { "$it%" } ?: "…"
            right = c.textFromRight(percent, right - m.px(2.2f), text, m.meta, if (thing.isEnglish) Color.WARN else Color.SAGE, isStrong = true)
        }
        var left = x + pad + m.icon + m.px(3)
        if (thing.mod == null) left = c.tag(words.modpack, left, y + middle(tall, c.tagHeight), Color.CREAM, Color.CREAM_SOFT) + m.px(3)
        val name = c.painter.fit(thing.name, right - m.px(2.5f) - left, m.body, isStrong = true)
        c.text(name, left, y + middle(tall, m.body.line), m.body, if (thing.lines == 0) Color.SUBTLE else Color.TEXT, isStrong = true)
        if (isOver && c.isClicked(x, y, width, height)) select(thing)
    }

    // The translations of one of them.

    private fun translations(c: Controls, x: Float, y: Float, width: Float, height: Float) {
        val m = c.m
        val thing = thing() ?: return
        gather(thing)
        val head = head(c, thing, x, y, width)
        val columns = columns()
        val places = places(c, columns, width - 2 * m.padX)
        val names = y + head
        c.painter.fill(x, names, width, m.px(12) - m.line, Color.DEEP)
        c.painter.fill(x, names + m.px(12) - m.line, width, m.line, Color.LINE_SOFT)
        for ((i, column) in columns.withIndex()) {
            c.text(column.title(words), x + m.padX + places[i], names + middle(m.px(12) - m.line, m.meta.line), m.meta, Color.SUBTLE, isStrong = true)
        }

        val top = names + m.px(12)
        val preview = previewed
        val low = if (preview?.candidate == null) 0f else compareHeight(m)
        val room = y + height - low - top
        if (options.isEmpty()) {
            val said = if (choosing.isKnown) words.nothingYet else words.loading
            c.text(said, x + m.padX, top + m.px(6), m.body, Color.SUBTLE)
        }
        val tall = 2 * m.px(3.6f) + m.body.line + m.px(1) + c.tagHeight + m.line
        var isAnyPointed = false
        c.list(x, top, width, room, optionsAt, options.size, tall) { i, rowTop ->
            val isOver = c.isOver(x, rowTop, width, tall)
            if (isOver) {
                isAnyPointed = true
                point(options[i])
            }
            option(c, thing, options[i], x, rowTop, width, tall, isOver, columns, places)
        }
        if (!isAnyPointed) pointed = null
        if (preview?.candidate != null) compare(c, thing, preview, preview.candidate, x, y + height - low, width, low)
    }

    /** What is in use comes first when a mod is opened; after that each stays where it is. */
    private fun gather(thing: Thing) {
        val candidates = if (thing.mod == null) choosing.ofModpack() else choosing.candidates(thing.mod)
        if (optionsFrom === candidates && candidates.isNotEmpty()) return
        if (optionsFrom != null && candidates.isEmpty()) return
        optionsFrom = candidates
        val by = thing.by
        val all = candidates.map { candidate ->
            val credit = candidate.of.credit
            Option(candidate, words.author(credit), credit, credit.name.takeIf { it != thing.name }, candidate.lines)
        }
        val none = when {
            thing.lines == 0 -> null
            by == null && thing.own > 0 -> Option(null, words.ownWords, null, null, thing.own)
            by != null && candidates.none { it.of.credit.id == by.id } ->
                Option(null, words.author(by), by, by.name.takeIf { it != thing.name }, thing.ours)
            else -> null
        }
        options = (listOfNotNull(none) + all).sortedBy { !isNow(thing, it) }
        previewed = options.firstOrNull { it.candidate != null && !isNow(thing, it) } ?: options.firstOrNull { it.candidate != null }
        example = 0
    }

    private fun isNow(thing: Thing, option: Option): Boolean {
        val pending = pending
        if (pending != null && choosing.isChanging && pending in options) return option === pending
        val now = choosing.chosen(thing.mod) ?: (if (thing.mod == null) shown.credit else thing.by)?.id
        return if (option.candidate == null) options.none { it.candidate != null && it.candidate.of.credit.id == now }
        else option.candidate.of.credit.id == now
    }

    /** Comparing takes a file from the site, so the mouse has to stay for a moment. */
    private fun point(option: Option) {
        val now = System.nanoTime()
        if (pointed !== option) {
            pointed = option
            pointedAt = now
        }
        if (option.candidate != null && previewed !== option && now - pointedAt > MOMENT) {
            previewed = option
            example = 0
        }
    }

    private fun head(c: Controls, thing: Thing, x: Float, y: Float, width: Float): Float {
        val m = c.m
        val pad = round(m.padY * 0.78f)
        val height = 2 * pad + m.head.line + m.px(0.5f) + m.meta.line + m.px(2) + m.line
        thing.badge(c, x + m.padX, y + middle(height - m.line, m.icon), m.icon)
        val isOn = choosing.chosen(thing.mod) != null && !choosing.isChanging
        val right = x + width - m.padX - c.buttonWidth(words.automatic, Icon.RESET, 3.5f)
        if (c.button(words.automatic, Icon.RESET, right, y + middle(height - m.line, m.smallButton), Dress.PLAIN, 3.5f, isOn = isOn)) {
            pending = null
            choosing.choose(thing.mod, null)
        }
        val left = x + m.padX + m.icon + m.px(3.5f)
        val name = c.painter.fit(thing.name, right - m.px(3) - left, m.head, isStrong = true)
        c.text(name, left, y + pad, m.head, Color.TEXT, isStrong = true)
        val below = y + pad + m.head.line + m.px(1.5f)
        val version = shown.translation?.version?.takeIf { thing.mod == null }
        val count = options.count { it.candidate != null }
        val about = listOfNotNull(version?.let(words::version), words.lines(thing.lines), words.options(count)).joinToString(" · ")
        val end = c.text(about, left, below, m.meta, Color.MUTED)
        if (shown.isGone(thing)) c.text(" · ${words.gone}", end, below, m.meta, Color.WARN)
        c.painter.fill(x, y + height - m.line, width, m.line, Color.LINE_SOFT)
        return height
    }

    /** How a translation is has a column only when somebody has said so; the version has the room otherwise. */
    private fun columns(): List<Column> {
        val said = listOfNotNull(
            Column.WORKS.takeIf { options.any { it.candidate?.of?.checks != null } },
            Column.STARS.takeIf { options.any { it.candidate?.of?.reviews?.stars != null } },
        )
        return listOf(Column.WHO) + said + (if (said.size < 2) listOf(Column.VERSION) else emptyList()) + Column.LINES
    }

    /** Where each begins. */
    private fun places(c: Controls, columns: List<Column>, width: Float): FloatArray {
        val gap = c.m.px(2.5f)
        val share = (width - gap * (columns.size - 1)) / columns.map { it.share }.sum()
        val places = FloatArray(columns.size)
        for (i in 1 until columns.size) places[i] = round(places[i - 1] + share * columns[i - 1].share + gap)
        return places
    }

    private fun option(
        c: Controls, thing: Thing, option: Option, x: Float, y: Float, width: Float, height: Float, isOver: Boolean,
        columns: List<Column>, places: FloatArray,
    ) {
        val m = c.m
        val isNow = isNow(thing, option)
        val isPreviewed = !isNow && option === previewed
        c.row(
            x, y, width, height - m.line, isOver, if (isNow) Color.SAGE_SOFT else Color.SURFACE,
            if (isNow) Color.SAGE else if (isPreviewed) Color.CREAM else 0,
        )
        c.painter.fill(x, y + height - m.line, width, m.line, Color.LINE_SOFT)
        val left = x + m.padX
        val dot = m.px(5.5f)
        radio(c, left, y + middle(height - m.line, dot), dot, isNow)

        val first = left + dot + m.px(3)
        val end = left + places[1] - m.px(2.5f)
        val top = y + m.px(3.6f)
        val second = top + m.body.line + m.px(1)
        c.text(c.painter.fit(option.who, end - first, m.body, isStrong = true), first, top, m.body, Color.TEXT, isStrong = true)
        val of = option.candidate?.of
        c.painter.within(first, second, end - first, c.tagHeight) {
            var at = first
            option.credit?.let { credit ->
                val isByHand = credit.kind == "hand"
                at = c.tag(words.kind(credit), at, second, if (isByHand) Color.CREAM else Color.TEXT_2, if (isByHand) Color.CREAM_SOFT else Color.SURFACE_2) + m.px(1.5f)
            }
            if (isNow) {
                val said = if (choosing.isChanging) words.changing else if (choosing.chosen(thing.mod) != null) words.inUse else words.isAutomatic
                at = c.tag(said, at, second, Color.SAGE, Color.SAGE_SOFT) + m.px(1.5f)
            }
            if (of?.isOfModpack == true && thing.mod != null) at = c.tag(words.modpack, at, second) + m.px(1.5f)
            option.of?.let { c.text(it, at + m.px(1), second + middle(c.tagHeight, m.meta.line), m.meta, Color.SUBTLE) }
        }

        fun column(i: Int, above: String?, below: String, color: Int = Color.TEXT, icon: Icon? = null) {
            var at = left + places[i]
            if (above == null) {
                c.text("—", at, top, m.body, Color.FAINT, isStrong = true)
                return
            }
            val room = (if (i + 1 < places.size) left + places[i + 1] - m.px(2.5f) else x + width - m.padX) - at
            if (icon != null) {
                val size = round(m.meta.size * 0.85f)
                c.painter.icon(icon, at, top + middle(m.body.line, size), size, color)
                at += size + m.px(1)
            }
            c.text(c.painter.fit(above, room, m.body, isStrong = true), at, top, m.body, color, isStrong = true)
            c.text(c.painter.fit(below, room, m.meta), left + places[i], second + middle(c.tagHeight, m.meta.line), m.meta, Color.SUBTLE)
        }
        for ((i, column) in columns.withIndex()) {
            when (column) {
                Column.WHO -> {}
                Column.WORKS -> column(i, of?.checks?.let { "${it.percent}%" }, words.people(of?.checks?.count ?: 0), Color.SAGE)
                Column.STARS -> column(i, of?.reviews?.stars?.toString(), words.ratings(of?.reviews?.count ?: 0), Color.STAR, Icon.STAR)
                Column.VERSION -> column(i, of?.version, of?.games.orEmpty().joinToString(", "))
                Column.LINES -> column(i, words.lines(option.lines), of?.date.orEmpty())
            }
        }
        if (isOver && !isNow && !choosing.isChanging && c.isClicked(x, y, width, height)) choose(thing, option)
    }

    private fun radio(c: Controls, x: Float, y: Float, size: Float, isOn: Boolean) {
        val round = (size / 2).toInt()
        if (!isOn) return c.painter.border(x, y, size, size, round, c.m.line, Color.LINE_STRONG)
        c.painter.panel(x, y, size, size, round, Color.SAGE)
        val inner = size - 2 * round((size - c.m.px(2)) / 2)
        c.painter.panel(x + (size - inner) / 2, y + (size - inner) / 2, inner, inner, (inner / 2).toInt(), Color.ON_SAGE)
    }

    private fun choose(thing: Thing, option: Option) {
        pending = option
        previewed = if (option.candidate == null) previewed else option
        choosing.choose(thing.mod, option.candidate)
    }

    // How it is now and how it would be.

    private fun compareHeight(m: Measures) = m.line + 2 * m.px(4) + m.body.line + m.px(2.5f) + boxHeight(m)

    private fun boxHeight(m: Measures) = 2 * m.px(2.5f) + 2 * m.line + m.meta.line + m.px(2) + m.px(GAME_LINE)

    private fun compare(c: Controls, thing: Thing, option: Option, candidate: Candidate, x: Float, y: Float, width: Float, height: Float) {
        val m = c.m
        c.painter.fill(x, y, width, height, Color.DEEP)
        c.painter.fill(x, y, width, m.line, Color.LINE)
        val left = x + m.padX
        var right = x + width - m.padX
        val top = y + m.line + m.px(4)
        val line = top + middle(m.body.line, m.meta.line)
        val difference = choosing.difference(candidate)
        val isOther = !isNow(thing, option)
        val shownChange = difference?.some?.getOrNull(example)

        val said = when {
            difference == null -> if (choosing.isMissing(candidate)) words.notTaken else words.receiving
            !isOther -> words.sameTexts
            difference.count == 0 -> words.noChange
            else -> words.changes(difference.count)
        }
        val end = c.text(said, left, line, m.meta, Color.CREAM, isStrong = true)
        val count = difference?.some?.size ?: 0
        if (count > 1) {
            val side = c.tagHeight + m.px(1)
            val at = top + middle(m.body.line, side)
            right -= side
            if (arrow(c, Icon.RIGHT, right, at, side)) example = (example + 1) % count
            right -= side + m.px(1)
            if (arrow(c, Icon.LEFT, right, at, side)) example = (example + count - 1) % count
            right -= m.px(2.5f)
        }
        // Of the one that is in use the first box has this.
        if (shownChange != null && isOther) {
            c.textFromRight(c.painter.fit(plain(shownChange.english), right - end - m.px(4), m.meta), right, line, m.meta, Color.SUBTLE)
        }

        val boxes = top + m.body.line + m.px(2.5f)
        val apply = c.buttonWidth(words.use, null, 5f, m.body)
        val gap = m.px(3)
        val size = round(m.body.size * 0.8f)
        val wide = round((x + width - m.padX - left - apply - size - 3 * gap) / 2)
        val tall = boxHeight(m)
        val now = options.find { isNow(thing, it) }?.who ?: words.nobodys
        if (isOther) box(c, left, boxes, wide, tall, words.now, now, shownChange?.now, Color.MUTED, isNew = false)
        else box(c, left, boxes, wide, tall, words.original, "", shownChange?.english, Color.MUTED, isNew = false)
        c.painter.icon(Icon.ARROW, left + wide + gap, boxes + middle(tall, size), size, Color.CREAM)
        val then = left + wide + 2 * gap + size
        box(c, then, boxes, wide, tall, if (isOther) words.then else words.inUse, option.who, shownChange?.then, if (isOther) Color.SAGE else Color.TEXT, isOther)
        val button = then + wide + gap
        val isOn = isOther && !choosing.isChanging
        val isEntered = isOn && c.keys.take(Key.ENTER)
        if (c.button(words.use, null, button, boxes + middle(tall, m.button), Dress.SAGE, 5f, m.button, m.body, isOn) || isEntered) choose(thing, option)
    }

    private fun arrow(c: Controls, icon: Icon, x: Float, y: Float, side: Float): Boolean {
        val isOver = c.isOver(x, y, side, side)
        if (isOver) c.painter.panel(x, y, side, side, c.m.px(1.6f).toInt(), Color.SURFACE_2)
        val size = round(c.m.meta.size)
        c.painter.icon(icon, x + middle(side, size), y + middle(side, size), size, if (isOver) Color.TEXT else Color.MUTED)
        return c.isClicked(x, y, side, side)
    }

    private fun box(
        c: Controls, x: Float, y: Float, width: Float, height: Float, name: String, who: String, text: String?, color: Int, isNew: Boolean,
    ) {
        val m = c.m
        val pad = m.px(3.5f)
        c.painter.panel(x, y, width, height, m.px(1.8f).toInt(), Color.GAME)
        c.painter.border(x, y, width, height, m.px(1.8f).toInt(), m.line, if (isNew) Color.SAGE_LINE else Color.GAME_LINE)
        val top = y + m.line + m.px(2.5f)
        val end = c.text(name, x + pad, top, m.meta, if (isNew) Color.SAGE else Color.SUBTLE)
        val room = x + width - pad - end - m.px(2)
        c.textFromRight(c.painter.fit(who, room, m.meta), x + width - pad, top, m.meta, Color.SUBTLE)
        if (text == null) return
        c.painter.within(x + m.line, y, width - 2 * m.line, height) {
            c.painter.asInGame(plain(text), x + pad, top + m.meta.line + m.px(2), width - 2 * pad, m.unit.toFloat(), color)
        }
    }

    /** On one line, and without the game's codes for colors. */
    private fun plain(text: String) = text.replace(CODE, "").replace('\n', ' ').trim()

    private companion object {
        val CODE = Regex("§.")
        const val MOMENT = 150_000_000L

        /** This page among those in the bar. */
        const val HERE = 1

        /** The game's letters are 8 high and some reach below. */
        const val GAME_LINE = 10
    }
}
