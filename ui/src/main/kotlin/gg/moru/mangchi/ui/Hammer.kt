package gg.moru.mangchi.ui

/** The hammer on the game's own button, in the game's points. */
object Hammer {
    private val ROWS = listOf(
        "...#........",
        "...###......",
        "....###.....",
        "....####....",
        "....#####...",
        "...########.",
        "...###..####",
        "..###...####",
        ".###....###.",
        "###.........",
        "###.........",
        ".#..........",
    )

    /** Left, top, right and bottom of one line after the other, as the game fills them. */
    @JvmField
    val LINES: IntArray = ROWS.flatMapIndexed { y, row ->
        Regex("#+").findAll(row).toList().flatMap { listOf(it.range.first, y, it.range.last + 1, y + 1) }
    }.toIntArray()
}
