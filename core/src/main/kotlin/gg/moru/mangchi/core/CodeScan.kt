package gg.moru.mangchi.core

import java.nio.file.Path

/**
 * Finds the texts in mods' code. `scan` brings it as a service. Its library may be missing for a computer; then
 * nobody finds new texts there, and everything else goes on.
 */
interface CodeScan {
    /**
     * Reads the jars, as many at once as it likes. One call for all of them.
     *
     * @param folder of the mod's own, where a file may be kept
     * @return for each jar, in the same order, its English by key; null for one that can't be read
     * @throws InterruptedException when this thread is interrupted, which ends the work between two jars
     */
    fun texts(jars: List<Path>, folder: Path): List<Map<String, String>?>
}
