package gg.moru.mangchi.core

/**
 * Where the newest parts have been seen to work: the version of the game, and its loader. A part is not shown at all anywhere else.
 * NeoForge on 1.20.1 still says it is Forge, so Forge's entry decides there.
 */
internal object Able {
    /** The versions we know, by [Game.like]. */
    private val KNOWN = listOf("1.12.2", "1.16.5", "1.18.2", "1.19.2", "1.20.1", "1.21.1", "26.1.2", "26.2", "26.3")

    private val FONT = setOf(
        "1.12.2 FORGE",
        "1.16.5 FORGE",
        "1.18.2 FORGE", "1.18.2 FABRIC",
        "1.19.2 FORGE", "1.19.2 FABRIC",
        "1.20.1 FORGE", "1.20.1 NEOFORGE", "1.20.1 FABRIC", "1.20.1 QUILT",
        "1.21.1 FORGE", "1.21.1 NEOFORGE", "1.21.1 FABRIC", "1.21.1 QUILT",
        "26.1.2 NEOFORGE", "26.1.2 FABRIC",
        "26.2 NEOFORGE", "26.2 FABRIC",
        "26.3 NEOFORGE", "26.3 FABRIC",
    )
    private val EDITS = setOf(
        "1.12.2 FORGE",
        "1.16.5 FORGE",
        "1.18.2 FORGE", "1.18.2 FABRIC",
        "1.19.2 FORGE", "1.19.2 FABRIC",
        "1.20.1 FORGE", "1.20.1 NEOFORGE", "1.20.1 FABRIC", "1.20.1 QUILT",
        "1.21.1 FORGE", "1.21.1 NEOFORGE", "1.21.1 FABRIC", "1.21.1 QUILT",
        "26.1.2 NEOFORGE", "26.1.2 FABRIC",
        "26.2 NEOFORGE", "26.2 FABRIC",
        "26.3 NEOFORGE", "26.3 FABRIC",
    )

    /** Whether the game can have a font from the computer. */
    fun hasFont(game: Game) = game.isIn(FONT)

    /** Whether somebody can change a text where he sees it. */
    fun hasEdits(game: Game) = game.isIn(EDITS)

    private fun Game.isIn(seen: Set<String>) = "${like(KNOWN)} $loader" in seen
}
