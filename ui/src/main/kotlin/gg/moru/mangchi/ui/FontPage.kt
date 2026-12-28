package gg.moru.mangchi.ui

import gg.moru.mangchi.core.Font
import gg.moru.mangchi.core.FontChoice
import gg.moru.mangchi.core.Fonts
import java.util.concurrent.CompletableFuture
import kotlin.math.round

internal enum class FontWeight(val range: IntRange, private val usual: Int) {
    LIGHT(100..300, 300), REGULAR(350..500, 400), BOLD(600..900, 700);

    fun of(weights: List<Int>): Int? = weights.filter { it in range }.minByOrNull { kotlin.math.abs(it - usual) }
}

internal class FontPage(
    private val fonts: Fonts, words: Words, home: () -> Unit, fontList: CompletableFuture<List<Font>> = fonts.all(),
) : WorkPage(words, home) {
    private val read = Later(fontList)
    private val scroll = Scroll()
    private val settingsAt = Scroll()
    private val size = Slider()
    private val lift = Slider()
    private var query = ""
    private var found: List<Font> = emptyList()
    private var searched = ""
    private var from: List<Font>? = null
    private var seenChoice: String? = null
    private var weighted: Font? = null
    private var weights: List<Pair<FontWeight, Int>> = emptyList()

    override val title get() = words.font

    override fun content(c: Controls, x: Float, y: Float, width: Float, height: Float) {
        read.take()
        val m = c.m
        val pad = m.padX
        val left = round((width - 3 * pad) / 2.18f)
        val top = y + m.padY
        val bottom = y + height - m.padY
        list(c, x + pad, top, left, bottom - top)
        preview(c, x + 2 * pad + left, top, width - left - 3 * pad, bottom - top)
    }

    override fun footer(c: Controls, x: Float, y: Float, width: Float, height: Float): Boolean {
        val m = c.m
        val reset = c.buttonWidth(words.resetAll, Icon.RESET, 4f, m.body)
        val at = x + width - m.padX - reset
        if (c.button(words.resetAll, Icon.RESET, at, y + middle(height, m.smallButton), Dress.PLAIN, 4f, m.smallButton, m.body, fonts.choice != null)) fonts.use(null)
        val label = if (fonts.isMissing) words.missingFont else fonts.choice?.name ?: words.minecraftFont
        c.text(c.painter.fit(label, at - x - 2 * m.padX, m.meta), x + m.padX, y + middle(height, m.meta.line), m.meta, if (fonts.isMissing) Color.WARN else Color.MUTED)
        return true
    }

    private fun list(c: Controls, x: Float, y: Float, width: Float, height: Float) {
        val m = c.m
        c.text(words.computerFonts, x, y, m.body, Color.TEXT, true)
        val searchY = y + m.body.line + m.px(5)
        query = c.search(query, words.findFont, x, searchY, width)
        val all = read.value.orEmpty()
        val refreshed = from !== all
        if (refreshed || searched != query) {
            found = if (query.isBlank()) all else all.filter { it.name.contains(query.trim(), ignoreCase = true) }
            from = all
            searched = query
            scroll.at = 0f
        }
        val top = searchY + m.smallButton + m.px(5)
        val row = m.px(28)
        val choice = fonts.choice?.name
        if (choice != seenChoice || refreshed) {
            seenChoice = choice
            val index = found.indexOfFirst { it.name == choice }
            if (index >= 0) scroll.show((index + 1) * row, row, height - (top - y))
        }
        c.list(x, top, width, height - (top - y), scroll, found.size + 1, row) { i, at ->
            val font = if (i == 0) null else found[i - 1]
            val isIt = font?.name == fonts.choice?.name
            c.row(x, at, width, row, c.isOver(x, at, width, row), Color.SURFACE_2, if (isIt) Color.CREAM else 0)
            val name = font?.name ?: words.minecraftFont
            val missing = font != null && !font.hasLanguage
            val mark = if (missing) c.tagWidth(words.missingLetters) + m.px(3) else 0f
            c.text(c.painter.fit(name, width - m.px(10) - mark, m.body), x + m.px(5), at + m.px(4), m.body, Color.TEXT)
            if (missing) c.tag(words.missingLetters, x + width - m.px(5) - c.tagWidth(words.missingLetters), at + m.px(4), Color.WARN)
            if (isIt) c.text(words.inUse, x + m.px(5), at + m.px(5) + m.body.line, m.meta, Color.SUBTLE)
            c.painter.fill(x, at + row - m.line, width, m.line, Color.LINE_SOFT)
            if (c.isClicked(x, at, width, row)) {
                fonts.use(font?.let { FontChoice(it.name, FontWeight.REGULAR.of(it.weights) ?: it.weights.minByOrNull { weight -> kotlin.math.abs(weight - 400) } ?: 400) })
            }
        }
        val state = when {
            read.isBusy -> words.loading
            read.problem != null -> words.failedRead
            found.isEmpty() -> words.noFonts
            else -> null
        }
        if (state != null) {
            status(c, state, x, top + row, width, m.px(35), if (read.problem != null) Color.WARN else Color.SUBTLE)
            if (read.problem != null && c.button(words.retry, null, x + m.px(5), top + row + m.px(35), Dress.PLAIN)) read.begin(fonts.all())
        }
    }

    private fun preview(c: Controls, x: Float, y: Float, width: Float, height: Float) {
        val m = c.m
        val chosen = fonts.choice
        val font = read.value?.find { it.name == chosen?.name }
        if (weighted !== font) {
            weighted = font
            weights = FontWeight.values().mapNotNull { kind -> kind.of(font?.weights.orEmpty())?.let { kind to it } }
        }
        val warning = if (fonts.isMissing) words.missingFont else font?.takeUnless { it.hasLanguage }?.let { words.missingLetters }
        val total = m.px(if (warning == null) 148 else 160)
        val hidden = (total - height).coerceAtLeast(0f)
        if (c.isOver(x, y, width, height)) settingsAt.at = (settingsAt.at - c.wheel() * m.px(15)).coerceIn(0f, hidden)
        c.painter.within(x, y, width, height) {
            var top = y - round(settingsAt.at)
            c.text(words.preview, x, top, m.body, Color.TEXT, true)
            top += m.body.line + m.px(4)
            c.painter.panel(x, top, width, m.px(71), 0, Color.GAME)
            c.painter.border(x, top, width, m.px(71), m.line.toInt(), m.line, Color.GAME_LINE)
            val lines = listOf(words.example.first, words.example.second, "Minecraft · 20 FE", "가나다 · 日本語 · 中文", "% + → ★")
            for ((i, line) in lines.withIndex()) c.painter.asInGame(line, x + m.px(4), top + m.px(5 + i * 12), width - m.px(8), m.px(1), if (i == 0) Color.WARN else Color.TEXT)
            top += m.px(77)
            if (warning != null) {
                c.text(warning, x, top, m.meta, Color.WARN)
                top += m.meta.line + m.px(3)
            }
            val label = m.px(49)
            val right = x + width
            fun slider(name: String, value: Int, suffix: String, control: Slider, range: IntRange, change: (Int) -> Unit) {
                c.text(name, x, top + middle(m.px(16), m.body.line), m.body, Color.TEXT)
                c.textFromRight("$value$suffix", right, top + middle(m.px(16), m.meta.line), m.meta, Color.CREAM)
                control.paint(c, x + label, top + m.px(2), (width - label - m.px(30)).coerceAtLeast(m.px(12)), value, range, chosen != null, change)
                top += m.px(17)
            }
            slider(words.fontSize, chosen?.size ?: 100, "%", size, 75..150) { value ->
                if (chosen != null) fonts.use(FontChoice(chosen.name, chosen.weight, value, chosen.lift))
            }
            slider(words.fontLift, chosen?.lift ?: 0, "", lift, -16..16) { value ->
                if (chosen != null) fonts.use(FontChoice(chosen.name, chosen.weight, chosen.size, value))
            }
            if (chosen != null && weights.size > 1) {
                c.text(words.fontWeight, x, top + middle(m.smallButton, m.body.line), m.body, Color.TEXT)
                var at = x + label
                for ((kind, weight) in weights) {
                    val name = words.weight(kind)
                    if (c.button(name, null, at, top, if (chosen.weight in kind.range) Dress.CHIP_ON else Dress.CHIP)) {
                        fonts.use(FontChoice(chosen.name, weight, chosen.size, chosen.lift))
                    }
                    at += c.buttonWidth(name, null, 3f) + m.px(2)
                }
            }
        }
        if (hidden > 0f) c.bar(x + width, y, height, settingsAt, hidden)
    }
}
