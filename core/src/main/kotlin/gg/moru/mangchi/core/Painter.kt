package gg.moru.mangchi.core

import java.io.IOException
import java.nio.file.Path
import java.util.ServiceLoader

/** What became of a picture. */
sealed class Drawn {
    class Picture(val png: ByteArray) : Drawn()

    /** It takes fonts that are not here yet, or damaged. */
    class Fonts(val hashes: List<String>) : Drawn()

    /** It stays as it is. */
    class Not(val reason: String) : Drawn()
}

/** Draws pictures with other words in them. `scan` brings it as a service, out of the same library as [CodeScan]. */
interface Painter {
    /** Another one whenever a picture may be drawn in another way. Null when there is no library for this computer. */
    val version: String?

    /**
     * Has to come before the first [draw].
     *
     * @param folder of the mod's own, where a file may be kept
     * @throws IOException when there is no library for this computer
     */
    fun load(folder: Path)

    /**
     * Takes long, and one thread.
     *
     * @param picture a PNG
     * @param recipe the JSON of the site
     * @param fonts a folder with files called `<hash>.ttf`
     */
    fun draw(language: String, picture: ByteArray, recipe: String, fonts: Path): Drawn

    companion object {
        /** Null in a jar that was built without one. */
        internal fun here(): Painter? = ServiceLoader.load(Painter::class.java, Painter::class.java.classLoader).firstOrNull()
    }
}
