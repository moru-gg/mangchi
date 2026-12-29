package gg.moru.mangchi.ui

import gg.moru.mangchi.core.News
import kotlin.math.max
import kotlin.math.round

/** The small first screen: how much is translated, by whom, and where to go from here. */
internal class Home(
    private val shown: Shown, private val choose: () -> Unit, private val say: (Boolean) -> Unit, private val settings: () -> Unit,
) : Page() {
    private val words = shown.words

    /** What was newer when somebody looked. It stays to be read after it is taken. */
    private var news: News? = shown.choosing?.news
    private var isTaken = false
    private val keepRoom = !shown.isOn

    override val note = "moru.gg · $VERSION"

    override fun width(m: Measures) = m.home

    override fun height(m: Measures) =
        if (shown.isOn && shown.instead != null && !keepRoom) emptyHeight(m)
        else packHeight(m) + countHeight(m) + (if (news == null) 0f else newsHeight(m)) + actionHeight(m)

    override fun bar(c: Controls, left: Float, right: Float, y: Float, height: Float) {
        val m = c.m
        val button = right - c.buttonWidth(words.settings, Icon.SETTINGS, 3f)
        if (c.button(words.settings, Icon.SETTINGS, button, y + middle(height, m.smallButton), Dress.PLAIN)) settings()
        val name = c.painter.fit(shown.modpack.name, button - left - m.px(4), m.meta)
        c.text(name, left, y + middle(height, m.meta.line) + m.px(0.5f), m.meta, Color.MUTED)
    }

    private fun titleHeight(m: Measures) = m.head.line + m.px(1.2f) + max(m.meta.line, round(m.meta.size * 1.15f) + 2 * m.px(0.8f))

    private fun badge(m: Measures) = round(m.icon * 1.3f)

    private fun packHeight(m: Measures) = m.padY + max(titleHeight(m), badge(m)) + round(m.padY * 0.8f) + m.line

    private fun countHeight(m: Measures) = round(m.padY * 0.9f) + m.hero.line + 2 * m.px(3.5f) + m.px(2.5f) + m.meta.line +
        (if (shown.unknown.isEmpty()) 0f else m.px(2) + m.meta.line) + m.padY + m.line

    private fun actionHeight(m: Measures) = 2 * round(m.padY * 0.95f) + m.body.line + m.px(1.2f) + m.meta.line

    private fun emptyHeight(m: Measures) = 2 * m.padY + max(badge(m), m.head.line + m.px(1.2f) + m.meta.line)

    private fun newsHeight(m: Measures) = 2 * round(m.padY * 0.72f) + m.body.line + m.px(0.5f) + m.meta.line + m.line

    override fun content(c: Controls, x: Float, y: Float, width: Float, height: Float) {
        shown.look()
        if (shown.isOn) shown.instead?.let { return empty(c, it, x, y, width) }
        shown.choosing?.news?.let { news = it }
        pack(c, x, y, width)
        var top = y + packHeight(c.m)
        count(c, x, top, width)
        top += countHeight(c.m)
        news?.let {
            if (shown.isOn) band(c, it, x, top, width)
            top += newsHeight(c.m)
        }
        actions(c, x, top, width)
    }

    /** Nothing to count: the game is in English, or what there is has not come. */
    private fun empty(c: Controls, said: String, x: Float, y: Float, width: Float) {
        val m = c.m
        val pack = shown.modpack
        val left = x + m.padX
        val tall = emptyHeight(m) - 2 * m.padY
        val badge = badge(m)
        pack.badge(c, left, y + m.padY + middle(tall, badge), badge, 2.5f, Color.LINE)
        var end = x + width - m.padX
        if (shown.choosing == null) {
            end -= c.buttonWidth(words.language, null, 5f, m.body)
            if (c.button(words.language, null, end, y + m.padY + middle(tall, m.button), Dress.SAGE, 5f, m.button, m.body)) {
                c.last = c.painter.canvas::chooseLanguage
            }
            end -= m.px(4)
        }
        val at = left + badge + m.px(4)
        val top = y + m.padY + middle(tall, m.head.line + m.px(1.2f) + m.meta.line)
        c.text(c.painter.fit(pack.name, end - at, m.head, isStrong = true), at, top, m.head, Color.TEXT, isStrong = true)
        c.text(c.painter.fit(said, end - at, m.meta), at, top + m.head.line + m.px(1.2f), m.meta, Color.MUTED)
    }

    /** That there is something newer, which waits for somebody to take it. */
    private fun band(c: Controls, news: News, x: Float, y: Float, width: Float) {
        val m = c.m
        val choosing = shown.choosing ?: return
        val isOpen = choosing.news != null
        val height = newsHeight(m)
        c.painter.fill(x, y, width, height, Color.SAGE_SOFT)
        c.painter.fill(x, y + height - m.line, width, m.line, Color.SAGE_LINE)
        val left = x + m.padX
        val top = y + round(m.padY * 0.72f)
        val said = when {
            !isOpen -> words.taken
            isTaken && choosing.isChanging -> words.taking
            isTaken && choosing.hasFailed -> words.notTaken
            else -> words.news
        }
        c.text(said, left, top, m.body, if (isTaken && choosing.hasFailed) Color.WARN else Color.SAGE, isStrong = true)
        val about = words.newsOf(news.modpack?.let(words::author), news.mods)
        c.text(about, left, top + m.body.line + m.px(0.5f), m.meta, Color.TEXT_2)
        if (!isOpen) return
        val button = x + width - m.padX - c.buttonWidth(words.take, Icon.DOWNLOAD, 3.5f)
        val isOn = !choosing.isChanging
        if (c.button(words.take, Icon.DOWNLOAD, button, y + middle(height - m.line, m.smallButton), Dress.SAGE, 3.5f, isOn = isOn)) {
            isTaken = true
            choosing.takeNews()
        }
    }

    /** Which modpack it is, and whose translation. */
    private fun pack(c: Controls, x: Float, y: Float, width: Float) {
        val m = c.m
        val pack = shown.modpack
        val left = x + m.padX
        val tall = max(titleHeight(m), badge(m))
        val top = y + m.padY
        pack.badge(c, left, top + middle(tall, badge(m)), badge(m), 2.5f, Color.LINE)
        val at = left + badge(m) + m.px(4)
        val enableWidth = if (shown.isOn) 0f else c.buttonWidth(words.enableMoru, null, 5f, m.body) + m.px(4)
        val across = x + width - m.padX - at - enableWidth
        if (!shown.isOn && c.button(words.enableMoru, null, x + width - m.padX - enableWidth + m.px(4),
                top + middle(tall, m.button), Dress.SAGE, 5f, m.button, m.body)) shown.enable()
        val titleY = top + middle(tall, titleHeight(m))
        val title = if (shown.isOn) pack.name else words.moruOff
        c.text(c.painter.fit(title, across, m.head, isStrong = true), at, titleY, m.head, if (shown.isOn) Color.TEXT else Color.WARN, isStrong = true)
        c.painter.within(at, titleY, across, titleHeight(m)) { credit(c, at, titleY + m.head.line + m.px(1.2f), across) }
        c.painter.fill(x, y + packHeight(m) - m.line, width, m.line, Color.LINE_SOFT)
    }

    /** How much of all there is to read is translated. */
    private fun count(c: Controls, x: Float, y: Float, width: Float) {
        val m = c.m
        val painter = c.painter
        if (!shown.isOn) {
            c.text(words.modsOnly, x + m.padX, y + middle(countHeight(m), m.body.line), m.body, Color.MUTED)
            painter.fill(x, y + countHeight(m) - m.line, width, m.line, Color.LINE_SOFT)
            return
        }
        val pack = shown.modpack
        val left = x + m.padX
        val right = x + width - m.padX
        val across = right - left
        val top = y + round(m.padY * 0.9f)
        if (pack.percent == null) {
            c.text(words.counting, left, top + middle(m.hero.line, m.body.line), m.body, Color.MUTED, isStrong = true)
        } else {
            val at = c.text("${pack.percent}%", left, top, m.hero, Color.SAGE, isStrong = true) + m.px(3.5f)
            c.text(words.ofAll, at, top + painter.baseline(m.hero) - painter.baseline(m.body), m.body, Color.TEXT_2, isStrong = true)
        }

        val bar = top + m.hero.line + m.px(3.5f)
        val thick = m.px(2.5f)
        val round = (thick / 2).toInt()
        painter.panel(left, bar, across, thick, round, Color.SURFACE_3)
        if (pack.percent != null) {
            painter.panel(left, bar, round(across * (pack.ours + pack.own) / pack.lines), thick, round, Color.SAGE_DIM)
            painter.panel(left, bar, round(across * pack.ours / pack.lines), thick, round, Color.SAGE)
        }

        val facts = bar + thick + m.px(3.5f)
        if (pack.percent != null) fact(c, words.left, words.lines(pack.left), left, facts, Color.TEXT)
        shown.pictures.let { if (it > 0) fact(c, words.pictures, words.pictures(it), null, facts, Color.TEXT, right) }
        if (shown.unknown.isNotEmpty()) {
            val names = shown.unknown.sorted().joinToString(", ", transform = words::purpose)
            fact(c, words.notCounted, names, left, facts + m.meta.line + m.px(2), Color.SUBTLE)
        }
        painter.fill(x, y + countHeight(m) - m.line, width, m.line, Color.LINE_SOFT)
    }

    private fun credit(c: Controls, x: Float, y: Float, width: Float) {
        val m = c.m
        if (!shown.isOn) {
            c.text(c.painter.fit(shown.modpack.name, width, m.meta), x, y + middle(c.tagHeight, m.meta.line), m.meta, Color.MUTED)
            return
        }
        val credit = shown.credit ?: return
        val text = y + middle(c.tagHeight, m.meta.line)
        var at = c.text(words.author(credit), x, text, m.meta, Color.TEXT, isStrong = true) + m.px(2.5f)
        at = c.tag(words.kind(credit), round(at), y) + m.px(2.5f)
        val about = shown.translation ?: return
        about.reviews?.stars?.let { stars ->
            val size = round(m.meta.size * 0.8f)
            c.painter.icon(Icon.STAR, at, y + middle(c.tagHeight, size), size, Color.STAR)
            at = c.text("$stars", at + size + m.px(1), text, m.meta, Color.STAR, isStrong = true) + m.px(2.5f)
        }
        about.version?.let { c.text(words.version(it), at, text, m.meta, Color.MUTED) }
    }

    /** @param x null for one that ends at [right] */
    private fun fact(c: Controls, name: String, value: String, x: Float?, y: Float, color: Int, right: Float = 0f) {
        val m = c.m
        val isNumber = color != Color.SUBTLE
        val gap = m.px(1.5f)
        val from = x ?: (right - c.painter.width(name, m.meta) - gap - c.painter.width(value, m.meta, isNumber))
        val at = c.text(name, from, y, m.meta, Color.MUTED, isStrong = !isNumber)
        c.text(value, at + gap, y, m.meta, color, isNumber)
    }

    private fun actions(c: Controls, x: Float, y: Float, width: Float) {
        val m = c.m
        val first = round(width * 1.38f / 3)
        val second = round(width * 0.81f / 3)
        val height = actionHeight(m)
        val mods = if (shown.isOn) words.modsAndChosen(shown.mods.size, shown.chosen) else words.moruOff
        if (action(c, Icon.LAYERS, Color.CREAM, words.choose, mods, x, y, first, height, goesOn = true)) choose()
        val good = shown.translation?.checks?.let { words.worksFor(it.percent) } ?: words.worksUnknown
        c.painter.faded(if (shown.isOn) 1f else 0.4f) {
            if (action(c, Icon.GOOD, Color.SAGE, words.works, good, x + first, y, second, height, isOn = shown.isOn)) say(true)
            if (action(c, Icon.FLAG, Color.CREAM, words.fails, words.failsHow, x + first + second, y, width - first - second, height, isOn = shown.isOn)) say(false)
        }
        c.painter.fill(x + first, y, m.line, height, Color.LINE_SOFT)
        c.painter.fill(x + first + second, y, m.line, height, Color.LINE_SOFT)
    }

    private fun action(
        c: Controls, icon: Icon, iconColor: Int, title: String, below: String,
        x: Float, y: Float, width: Float, height: Float, goesOn: Boolean = false, isOn: Boolean = true,
    ): Boolean {
        val m = c.m
        if (isOn && c.isOver(x, y, width, height)) c.painter.fill(x, y, width, height, Color.SURFACE)
        val top = y + round(m.padY * 0.95f)
        val size = round(m.body.size * 0.82f)
        val left = x + m.padX
        c.painter.icon(icon, left, top + middle(m.body.line, size), size, iconColor)
        c.text(title, left + size + m.px(2.5f), top, m.body, Color.TEXT, isStrong = true)
        if (goesOn) c.painter.icon(Icon.RIGHT, x + width - m.padX - size, top + middle(m.body.line, size), size, Color.MUTED)
        c.text(below, left, top + m.body.line + m.px(1.2f), m.meta, Color.MUTED)
        return isOn && c.isClicked(x, y, width, height)
    }
}
