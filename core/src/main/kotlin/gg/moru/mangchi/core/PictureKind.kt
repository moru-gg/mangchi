package gg.moru.mangchi.core

import java.util.Locale

/** What a picture is for. Whoever wants only some of them in his language turns the others off. */
enum class PictureKind(internal val id: String, val switch: Switch) {
    /** In quests and guide books. */
    GUIDE("guide", Switch.GUIDE_PICTURES),

    /** On menus and other screens: whatever is neither of the two others. */
    MENU("menu", Switch.MENU_PICTURES),

    /** The name of the game, of a modpack or of a mod, as its makers have drawn it. */
    LOGO("logo", Switch.LOGOS);

    internal companion object {
        fun of(id: Any?): PictureKind? = values().firstOrNull { it.id == id }
    }
}

/**
 * Finds out what a picture is for. A recipe may say it itself, in `kind`. For one that does not, its name tells, and what
 * the modpack has: whose quests show it, and which mods there are for a picture to be named after.
 *
 * @param mods those that are installed
 * @param modpack what the player's launcher calls the modpack, if anybody knows
 * @param ofQuests names of the pictures that its quests show
 */
internal class PictureKinds(mods: List<Mod>, modpack: () -> String?, private val ofQuests: Set<String>) {
    /** What something is called, as a picture's file may be, and how many letters its name has. */
    private class Called(val names: Set<String>, val letters: Int)

    private val called by lazy {
        (mods.map { it.name to it.id } + listOfNotNull(modpack()?.let { it to null })).map { (name, id) ->
            val words = words(name.replace(HUMP, " ")).let { if (it.size > 1 && it[0] == "the") it.drop(1) else it }
            val letters = name.removePrefix("The ").count(Char::isLetterOrDigit)
            Called(setOfNotNull(words.joinToString(""), id?.let(::bare), words.joinToString("") { it.take(1) }.takeIf { it.length > 1 }), letters)
        }
    }

    /** @param name `create:textures/gui/title.png`, or the path of one that lies in the game's folder */
    fun of(name: String, recipes: List<Recipe>): PictureKind {
        recipes.firstNotNullOfOrNull { it.kind }?.let { return it }
        val path = name.substringAfter(':').removeSuffix(".png")
        val file = words(path.substringAfterLast('/'))
        return when {
            file.any(LOGO::containsMatchIn) || TITLE.matches(path) || path.startsWith(MENUS) && "title" in file && file.all { it in PLAIN } -> PictureKind.LOGO
            // Before the names: a heading of a quest book says "Storage" too, and may be called as a mod is.
            BOOK.containsMatchIn(path) || QUESTS.containsMatchIn(path) || name in ofQuests -> PictureKind.GUIDE
            recipes.any { isAName(path, file, it) } -> PictureKind.LOGO
            else -> PictureKind.MENU
        }
    }

    /**
     * Whether what is translated in it is the name of a mod or of the modpack. A recipe does not have the original, only
     * how many letters that is; so the file has to be named after it too: `occultism_title.png`, or `title.png` in a
     * folder that is.
     */
    private fun isAName(path: String, file: List<String>, recipe: Recipe): Boolean {
        val words = file.filter { it !in PLAIN }.ifEmpty { words(path.substringBeforeLast('/').substringAfterLast('/')) }.joinToString("")
        return words.isNotEmpty() && called.any { thing ->
            (recipe.isTitle || recipe.letters == thing.letters) && (words in thing.names || words.length >= ENOUGH && thing.names.any { words in it })
        }
    }

    private companion object {
        /** Not `logout`. */
        val LOGO = Regex("logo(?!ut|n$|ff)|wordmark")

        /** The title screen of the game, and of mods that have one: `edition.png`, `aether.png`. */
        val TITLE = Regex("textures/gui/title/[^/]+")
        const val MENUS = "config/fancymenu/"
        val BOOK = Regex("(?:^|/)(?:ae2guide|guides?|books?|manuals?|lexicon|patchouli\\w*|entries)/")
        val QUESTS = Regex("(?:^|/)quest\\w*/")

        /** What a file is called besides what is in it. */
        val PLAIN = setOf("title", "titles", "name", "text", "header", "banner", "image", "img", "pic", "picture", "icon", "main", "big", "small", "new", "old")

        /** Letters for a part of a name: `router` for Modular Routers. */
        const val ENOUGH = 4
        val HUMP = Regex("(?<=[a-z])(?=[A-Z])")
        val NO_LETTERS = Regex("[^\\p{L}]+")

        fun words(name: String) = name.lowercase(Locale.ROOT).split(NO_LETTERS).filter { it.isNotEmpty() }

        fun bare(name: String) = words(name).joinToString("")
    }
}
