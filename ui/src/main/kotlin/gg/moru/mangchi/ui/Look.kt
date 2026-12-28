package gg.moru.mangchi.ui

import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/** moru's colors, as in its app and on its site. ARGB. */
internal object Color {
    const val DEEP = 0xFF_1A_19_17.toInt()
    const val PANEL = 0xFF_20_1F_1C.toInt()
    const val SURFACE = 0xFF_2A_29_25.toInt()
    const val SURFACE_2 = 0xFF_34_33_2E.toInt()
    const val SURFACE_3 = 0xFF_3D_3B_36.toInt()
    const val OUTLINE = 0xFF_11_10_0E.toInt()
    const val LINE_SOFT = 0xFF_34_33_2E.toInt()
    const val LINE = 0xFF_45_43_3C.toInt()
    const val LINE_TOP = 0xFF_54_51_49.toInt()
    const val LINE_STRONG = 0xFF_57_55_4F.toInt()
    const val TEXT = 0xFF_F3_F0_E7.toInt()
    const val TEXT_2 = 0xFF_CE_C9_BB.toInt()
    const val MUTED = 0xFF_AA_A6_9B.toInt()
    const val SUBTLE = 0xFF_97_94_8A.toInt()
    const val CREAM = 0xFF_DE_D5_BD.toInt()
    const val CREAM_SOFT = 0xFF_3A_38_30.toInt()
    const val CREAM_STRONG = 0xFF_EC_E4_CF.toInt()
    const val FAINT = 0xFF_6B_68_5F.toInt()
    const val SAGE = 0xFF_A6_C8_75.toInt()
    /** For what is in the player's language already, though not from us. */
    const val SAGE_DIM = 0xFF_7E_98_5B.toInt()
    const val SAGE_STRONG = 0xFF_B9_D8_8D.toInt()
    const val ON_SAGE = 0xFF_1B_24_10.toInt()
    const val SAGE_SOFT = 0xFF_2F_38_26.toInt()
    const val SAGE_LINE = 0xFF_5B_72_40.toInt()
    const val INFO = 0xFF_93_B4_D6.toInt()
    const val INFO_SOFT = 0xFF_2A_33_3D.toInt()
    const val WARN = 0xFF_E3_B8_6A.toInt()
    const val STAR = 0xFF_E9_C4_6A.toInt()
    const val DANGER = 0xFF_E3_87_6F.toInt()
    const val DANGER_SOFT = 0xFF_3B_2D_29.toInt()
    const val DANGER_LINE = 0xFF_7A_4B_3F.toInt()
    const val ON_DANGER = 0xFF_1F_14_12.toInt()
    const val DIM = 0x47_10_0F_0D

    /** Where something is shown as the game has it. */
    const val GAME = 0xFF_14_12_16.toInt()
    const val GAME_LINE = 0xFF_3C_37_42.toInt()
}

/** The icons, which are letters of our font. In the order that the script which makes the font has them. */
internal enum class Icon {
    HAMMER, SEARCH, CLOSE, CHECK, RIGHT, LEFT, ARROW, GOOD, FLAG, RESET, STAR, SEND, LAYERS, DOWNLOAD, SETTINGS;

    val letter: Int get() = 0xE000 + ordinal
}

/** A size of text and how high a line of it is, in pixels. */
internal class Style(val size: Float, val line: Float)

/**
 * How large everything is. Lengths are in the game's own pixels, so that no text is smaller than the game's;
 * how many of them the window has decides which of four sets it is.
 */
internal class Measures(val across: Int, val down: Int, gameScale: Int) {
    /** Pixels for one of the game's. In a small window that is set to large ones, less. */
    val unit: Int = generateSequence(gameScale) { it - 1 }.first { it <= 1 || across / it >= 400 && down / it >= 224 }

    private val wide = across / unit
    private val high = down / unit
    private val sizes = when {
        wide >= 800 && high >= 450 -> ROOMY
        wide >= 560 && high >= 315 -> USUAL
        wide >= 440 && high >= 255 -> TIGHT
        else -> NARROW
    }

    fun px(units: Float): Float = round(units * unit)
    fun px(units: Int): Float = (units * unit).toFloat()

    /** As thin as a line gets. */
    val line: Float = ((unit + 1) / 2).toFloat()

    val meta = Style(px(sizes.meta), px(sizes.metaLine))
    val body = Style(px(sizes.body), px(sizes.bodyLine))
    val head = Style(px(sizes.head), px(sizes.headLine))
    val hero = Style(px(sizes.hero), px(sizes.heroLine))

    val home = min(px(sizes.home), across - px(8))
    val small = min(px(sizes.sub), across - px(8))
    val workAcross = px(if (wide >= 640) min(wide * 0.625f, 600f) else min(wide - 16f, 448f))
    val workDown = px(if (high >= 360) min(high * 0.75f, 405f) else min(high - 14f, 248f))
    val list = px(sizes.list)

    /** The names of the groups beside the settings. */
    val rail = px(sizes.rail)

    val round = px(4).toInt()
    val roundInside = px(2.5f).toInt()
    val bar = px(sizes.bar)
    val foot = px(sizes.foot)
    val row = px(sizes.row)
    val button = px(sizes.button)
    val smallButton = px(sizes.smallButton)
    val icon = px(sizes.icon)
    val padX = px(sizes.padX)
    val padY = px(sizes.padY)

    private class Sizes(
        val meta: Float, val metaLine: Float, val body: Float, val bodyLine: Float,
        val head: Float, val headLine: Float, val hero: Float, val heroLine: Float,
        val home: Float, val sub: Float, val list: Float, val rail: Float, val bar: Float, val foot: Float, val row: Float,
        val button: Float, val smallButton: Float, val icon: Float, val padX: Float, val padY: Float,
    )

    private companion object {
        val ROOMY = Sizes(7f, 9f, 8.5f, 11f, 10.5f, 13f, 17f, 19f, 370f, 390f, 245f, 102f, 28f, 20f, 24f, 19f, 16f, 14f, 11f, 8f)
        val USUAL = Sizes(6f, 8f, 8f, 10f, 9f, 11f, 14f, 15.3f, 288f, 304f, 174f, 80f, 24f, 16f, 20f, 15.3f, 12.7f, 12f, 8f, 6f)
        val TIGHT = Sizes(6f, 7.5f, 8f, 9.5f, 9f, 11f, 13f, 14f, 312f, 330f, 189f, 80f, 22f, 14f, 19f, 15f, 12f, 11f, 7f, 5f)
        val NARROW = Sizes(6.5f, 8.5f, 8f, 10.5f, 9f, 11.5f, 14f, 16f, 320f, 338f, 172f, 76f, 22f, 16f, 19f, 17f, 14f, 12f, 7f, 5.5f)
    }
}

/** The two weights of our font. */
internal class Typefaces(val regular: Typeface, val strong: Typeface) {
    /** Of the strong one the jar has the usual letters only; the others look a little thinner. */
    fun of(isStrong: Boolean, letter: Int): Typeface? =
        if (isStrong && strong.glyph(letter) != 0) strong else if (regular.glyph(letter) != 0) regular else null

    companion object {
        fun load() = Typefaces(read("all-400.ttf"), read("common-600.ttf"))

        private fun read(name: String) =
            Typeface(Typefaces::class.java.getResourceAsStream(name)!!.use { it.readBytes() })
    }
}

/** The middle of [size] pixels in [room], on a pixel. */
internal fun middle(room: Float, size: Float): Float = round(max(0f, room - size) / 2)
