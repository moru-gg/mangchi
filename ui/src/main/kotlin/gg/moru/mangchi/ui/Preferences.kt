package gg.moru.mangchi.ui

import gg.moru.mangchi.core.NameStyle
import gg.moru.mangchi.core.PictureKind
import gg.moru.mangchi.core.Supply
import gg.moru.mangchi.core.Switch
import java.util.EnumMap
import kotlin.math.max
import kotlin.math.round

/** What can be turned on and off, one below the other in groups, and the names of these on the left lead to them. */
internal class Preferences(
    private val supply: Supply, private val words: Words, key: KeyChoice?, typingKey: KeyChoice, private val editKey: KeyChoice?,
    private val font: () -> Unit, private val texts: () -> Unit, private val saves: () -> Unit,
    private val home: () -> Unit, private val capable: Boolean = supply.canEdit,
) : Page() {
    private class Group(val name: String, vararg rows: Row?) {
        private val all = rows.filterNotNull()
        val rows get() = all.filter { it.isVisible }
    }

    private val groups = listOf(
        Group(words.translating, Turning(Switch.MORU), Turning(Switch.UPDATES), Turning(Switch.CODE), Turning(Switch.QUESTS), PictureKinds()),
        Group(words.names, Naming(), Turning(Switch.SEARCH)),
        Group(words.typing, Turning(Switch.TYPING), KeyRow(typingKey, words.typingKey, words.typingKeys), key?.let { KeyRow(it, words.key, words.keyDoes) }),
        Group(words.us, Turning(Switch.NOTICES),
            Link(words.font, { supply.fonts != null }, { supply.fonts?.choice?.name ?: words.minecraftFont }, font),
            Turning(Switch.TRANSLATOR),
            editKey?.let { KeyRow(it, words.editKey, "", translatorOnly = true) },
            Link(words.textList, ::hasTranslator, { words.open }, texts),
            Link(words.saves, ::hasTranslator, { words.open }, saves)),
    )
    private val at = Scroll()

    /** The group that somebody went to, for as long as he stays there. */
    private var led: Group? = null

    /** When each was turned, for as long as that is seen. */
    private val turned = EnumMap<Switch, Long>(Switch::class.java)

    override val isLarge get() = true
    override val title get() = words.settings
    override val hint get() = words.turned
    override val note get() = "${words.us} $VERSION"

    override fun back() = home()

    override fun width(m: Measures) = m.workAcross

    override fun height(m: Measures) = m.workDown - m.bar - m.foot - 2 * m.line

    override fun content(c: Controls, x: Float, y: Float, width: Float, height: Float) {
        val m = c.m
        val left = m.rail
        rail(c, x, y, left - m.line, height)
        c.painter.fill(x + left - m.line, y, m.line, height, Color.LINE_SOFT)
        rows(c, x + left, y, width - left, height)
    }

    // The names of the groups.

    private fun rail(c: Controls, x: Float, y: Float, width: Float, height: Float) {
        val m = c.m
        c.painter.fill(x, y, width, height, Color.DEEP)
        val room = height - m.px(1)
        val hidden = max(top(m, groups.lastIndex), groups.sumOf { tall(m, it).toDouble() }.toFloat() + m.px(6) - room)
        val here = led ?: groups.withIndex().last { (i, _) -> i == 0 || top(m, i) <= at.at + room / 3 }.value
        val tall = m.px(18)
        var top = y + m.px(4)
        for ((i, group) in groups.withIndex()) {
            val isOver = c.isOver(x, top, width, tall)
            c.row(x, top, width, tall, isOver, Color.SURFACE_2, if (group === here) Color.CREAM else 0)
            val color = if (group === here || isOver) Color.TEXT else Color.MUTED
            c.text(group.name, x + m.px(6), top + middle(tall, m.body.line), m.body, color, isStrong = true)
            if (c.isClicked(x, top, width, tall)) {
                led = group
                at.at = top(m, i).coerceAtMost(hidden)
            }
            top += tall + m.px(1)
        }
    }

    /** Where a group begins. */
    private fun top(m: Measures, group: Int) = groups.take(group).map { tall(m, it) }.sum()

    private fun tall(m: Measures, group: Group) = headHeight(m, group) + group.rows.map { it.height(m) + m.line }.sum()

    private fun headHeight(m: Measures, group: Group) = m.px(if (group === groups[0]) 4.5f else 6.5f) + m.meta.line + m.px(2) + m.line

    // What can be turned.

    private fun rows(c: Controls, x: Float, y: Float, width: Float, height: Float) {
        val m = c.m
        val room = height - m.px(1)
        val hidden = max(top(m, groups.lastIndex), groups.sumOf { tall(m, it).toDouble() }.toFloat() + m.px(6) - room)
        if (c.isOver(x, y, width, room)) {
            val lines = c.wheel()
            if (lines != 0f) led = null
            at.at -= lines * m.px(18) * Controls.ROWS_AT_ONCE
        }
        if (at.grip >= 0) led = null
        at.at = round(at.at.coerceIn(0f, hidden))
        c.painter.within(x, y, width, room) {
            var top = y - at.at
            for (group in groups) {
                val head = headHeight(m, group)
                c.text(group.name, x + m.padX, top + head - m.line - m.px(2) - m.meta.line, m.meta, Color.CREAM, isStrong = true)
                c.painter.fill(x + m.padX, top + head - m.line, width - 2 * m.padX, m.line, Color.LINE)
                top += head
                for (row in group.rows) {
                    val tall = row.height(m)
                    if (top < y + room && top + tall > y) row.paint(c, x, top, width, tall)
                    top += tall + m.line
                    if (row !== group.rows.last()) c.painter.fill(x + m.padX, top - m.line, width - 2 * m.padX, m.line, Color.LINE_SOFT)
                }
            }
        }
        if (hidden > 0) c.bar(x + width, y, room, at, hidden)
    }

    /** One thing to turn, over the whole width. */
    private interface Row {
        val isVisible: Boolean get() = true
        fun height(m: Measures): Float
        fun paint(c: Controls, x: Float, y: Float, width: Float, height: Float)
    }

    private fun pad(m: Measures) = round(m.px(3.6f))

    private fun nameHeight(m: Measures, about: String?) = m.body.line + if (about == null) 0f else m.px(0.8f) + m.meta.line

    /** What it is called and does, in the middle of [height]. */
    private fun name(c: Controls, name: String, about: String?, x: Float, y: Float, height: Float, color: Int = Color.MUTED) {
        val m = c.m
        val top = y + middle(height, nameHeight(m, about))
        c.text(name, x + m.padX, top, m.body, Color.TEXT, isStrong = true)
        if (about != null) c.text(about, x + m.padX, top + m.body.line + m.px(0.8f), m.meta, color)
    }

    private inner class Turning(private val switch: Switch) : Row {
        override val isVisible get() = switch != Switch.TRANSLATOR || capable
        override fun height(m: Measures) = 2 * pad(m) + nameHeight(m, words.about(switch))

        override fun paint(c: Controls, x: Float, y: Float, width: Float, height: Float) = turning(c, switch, x, y, width, height)
    }

    private fun resting(switch: Switch) = !supply.isOn(Switch.MORU) && when (switch) {
        Switch.CODE, Switch.QUESTS, Switch.PICTURES, Switch.GUIDE_PICTURES, Switch.MENU_PICTURES, Switch.LOGOS -> true
        else -> false
    }

    private fun turning(c: Controls, switch: Switch, x: Float, y: Float, width: Float, height: Float) {
        val m = c.m
        val enabled = !resting(switch)
        if (switch == Switch.MORU) c.row(x, y, width, height, false, Color.CREAM_SOFT, Color.CREAM)
        else if (enabled && c.isOver(x, y, width, height)) c.painter.fill(x, y, width, height, Color.SURFACE)
        c.painter.faded(if (enabled) 1f else 0.4f) {
            name(c, words.switch(switch), words.about(switch), x, y, height)
            c.toggle(x + width - m.padX - m.px(18), y + middle(height, m.px(10)), way(switch))
        }
        if (enabled && c.isClicked(x, y, width, height)) turn(switch)
    }

    private fun turn(switch: Switch) {
        if (resting(switch)) return
        turned[switch] = System.nanoTime()
        supply.turn(switch, !supply.isOn(switch))
        if (switch == Switch.TRANSLATOR) editKey?.refresh()
    }

    /** How far a switch has gone to its right end. */
    private fun way(switch: Switch): Float {
        val way = turned[switch]?.let { ease((System.nanoTime() - it) / TURNING) } ?: 1f
        return if (supply.isOn(switch)) way else 1 - way
    }

    /** Whether pictures are translated, and below it which. */
    private inner class PictureKinds : Row {
        override fun height(m: Measures) = above(m) + m.px(14) + pad(m)

        private fun above(m: Measures) = pad(m) + m.body.line + m.px(2.5f)

        override fun paint(c: Controls, x: Float, y: Float, width: Float, height: Float) {
            val m = c.m
            val isOn = supply.isOn(Switch.MORU) && supply.isOn(Switch.PICTURES)
            turning(c, Switch.PICTURES, x, y, width, 2 * pad(m) + m.body.line)
            var at = x + m.padX
            c.painter.faded(if (isOn) 1f else 0.44f) {
                for (kind in PictureKind.values()) at += chip(c, kind.switch, isOn, at, y + above(m)) + m.px(2.5f)
            }
        }

        /** @return how wide it is */
        private fun chip(c: Controls, switch: Switch, canTurn: Boolean, x: Float, y: Float): Float {
            val m = c.m
            val isOn = canTurn && supply.isOn(switch)
            val said = words.switch(switch)
            val dot = m.px(3.5f)
            val height = m.px(14)
            val width = round(2 * m.px(4) + dot + m.px(2) + c.painter.width(said, m.meta, isStrong = true))
            val isOver = canTurn && c.isOver(x, y, width, height)
            c.painter.panel(x, y, width, height, m.roundInside, if (isOn) Color.SAGE_SOFT else Color.DEEP)
            val line = if (isOn) (if (isOver) Color.SAGE else Color.SAGE_LINE) else if (isOver) Color.LINE_STRONG else Color.LINE
            c.painter.border(x, y, width, height, m.roundInside, m.line, line)
            val left = x + m.px(4)
            val top = y + middle(height, dot)
            if (isOn) {
                c.painter.panel(left, top, dot, dot, (dot / 2).toInt(), Color.SAGE)
                val check = round(dot * 0.72f)
                c.painter.icon(Icon.CHECK, left + middle(dot, check), top + middle(dot, check), check, Color.ON_SAGE)
            } else {
                c.painter.border(left, top, dot, dot, (dot / 2).toInt(), m.line, if (canTurn && supply.isOn(switch)) Color.MUTED else Color.LINE_STRONG)
            }
            val color = if (isOn) Color.SAGE else if (isOver) Color.TEXT else Color.MUTED
            c.text(said, left + dot + m.px(2), y + middle(height, m.meta.line), m.meta, color, isStrong = true)
            if (canTurn && c.isClicked(x, y, width, height)) turn(switch)
            return width
        }
    }

    /** How names are shown, with one that is shown so. */
    private inner class Naming : Row {
        override fun height(m: Measures) = above(m) + m.px(17) + pad(m)

        private fun above(m: Measures) = pad(m) + headHeight(m) + m.px(2.5f)

        private fun headHeight(m: Measures) = max(nameHeight(m, words.named(supply.names)), tipHeight(m, 2))

        private fun tipHeight(m: Measures, lines: Int) = 2 * m.px(1.5f) + m.px(GAME_LINE * lines - 1)

        override fun paint(c: Controls, x: Float, y: Float, width: Float, height: Float) {
            val m = c.m
            name(c, words.showNames, words.named(supply.names), x, y + pad(m), headHeight(m))
            tip(c, x + width - m.padX, y + pad(m))
            val left = x + m.padX
            val top = y + above(m)
            val across = width - 2 * m.padX
            c.painter.panel(left, top, across, m.px(17), m.roundInside, Color.DEEP)
            c.painter.border(left, top, across, m.px(17), m.roundInside, m.line, Color.LINE_SOFT)
            val styles = NameStyle.values()
            val gap = m.px(1.5f)
            val one = (across - gap * (styles.size + 1)) / styles.size
            for ((i, style) in styles.withIndex()) {
                val from = round(left + gap + i * (one + gap))
                choice(c, style, from, top + gap, round(left + gap + i * (one + gap) + one) - from, m.px(17) - 2 * gap)
            }
        }

        private fun choice(c: Controls, style: NameStyle, x: Float, y: Float, width: Float, height: Float) {
            val m = c.m
            val isIt = supply.names == style
            val isOver = c.isOver(x, y, width, height)
            val round = m.roundInside - m.line.toInt()
            if (isIt || isOver) c.painter.panel(x, y, width, height, round, if (isIt) Color.SURFACE_2 else Color.SURFACE)
            if (isIt) c.painter.border(x, y, width, height, round, m.line, Color.CREAM)
            val said = c.painter.fit(words.names(style), width - m.px(2), m.meta, isStrong = true)
            val left = x + middle(width, c.painter.width(said, m.meta, isStrong = true))
            c.text(said, left, y + middle(height, m.meta.line), m.meta, if (isIt || isOver) Color.TEXT else Color.MUTED, isStrong = true)
            if (c.isClicked(x, y, width, height)) supply.names = style
        }

        /** What the game shows about a diamond. */
        private fun tip(c: Controls, right: Float, y: Float) {
            val m = c.m
            val (name, english) = words.example
            val lines = when (supply.names) {
                NameStyle.ALONE -> listOf(name)
                NameStyle.BESIDE -> listOf("$name ($english)")
                NameStyle.BELOW -> listOf(name, english)
            }
            val canvas = c.painter.canvas
            val across = lines.maxOf(canvas::gameTextWidth) * m.px(1)
            val width = across + 2 * m.px(3.5f)
            val height = tipHeight(m, lines.size)
            val top = y + middle(headHeight(m), height)
            val left = right - width
            c.painter.panel(left, top, width, height, m.px(1.6f).toInt(), Color.GAME)
            c.painter.border(left, top, width, height, m.px(1.6f).toInt(), m.line, Color.GAME_LINE)
            for ((i, line) in lines.withIndex()) {
                val color = if (i == 0) Color.TEXT else Color.MUTED
                c.painter.asInGame(line, left + m.px(3.5f), top + m.px(1.5f) + m.px(GAME_LINE * i), across + 1, m.px(1), color)
            }
        }
    }

    private fun hasTranslator() = capable && supply.isOn(Switch.TRANSLATOR)

    private inner class Link(
        private val label: String, private val visible: () -> Boolean, private val value: () -> String, private val open: () -> Unit,
    ) : Row {
        override val isVisible get() = visible()
        override fun height(m: Measures) = 2 * pad(m) + nameHeight(m, null)
        override fun paint(c: Controls, x: Float, y: Float, width: Float, height: Float) {
            val m = c.m
            name(c, label, null, x, y, height)
            val text = c.painter.fit(value(), width / 2, m.meta, true)
            val left = x + width - m.padX - c.buttonWidth(text, Icon.RIGHT, 3f)
            if (c.button(text, Icon.RIGHT, left, y + middle(height, m.smallButton), Dress.PLAIN)) open()
        }
    }

    private inner class KeyRow(private val key: KeyChoice, private val name: String, private val does: String, private val translatorOnly: Boolean = false) : Row {
        override val isVisible get() = !translatorOnly || hasTranslator()
        override fun height(m: Measures) = 2 * pad(m) + nameHeight(m, does.takeIf { it.isNotEmpty() })

        override fun paint(c: Controls, x: Float, y: Float, width: Float, height: Float) {
            val m = c.m
            val other = key.other
            if (c.isOver(x, y, width, height)) c.painter.fill(x, y, width, height, Color.SURFACE)
            name(c, name, other?.let(words::keyAlso) ?: does.takeIf { it.isNotEmpty() }, x, y, height, if (other == null) Color.MUTED else Color.WARN)
            val said = if (key.isWaiting) words.pressKey else listOfNotNull(key.name, words.changeKey).joinToString(" ")
            val left = x + width - m.padX - c.buttonWidth(said, null, 3.5f)
            val dress = if (key.isWaiting) Dress.CHIP_ON else Dress.PLAIN
            c.button(said, null, left, y + middle(height, m.smallButton), dress, 3.5f)
            if (c.isClicked(x, y, width, height)) key.isWaiting = true
        }
    }

    private companion object {
        const val TURNING = 140e6f

        /** From one line of the game's to the next. */
        const val GAME_LINE = 9
    }
}
