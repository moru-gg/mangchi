package gg.moru.mangchi.core

/**
 * What belongs to no mod, so that the site has nothing for it: the texts that Forge and NeoForge have in English only,
 * and the names of the tags that all mods share. Each line has the English beside it that it is for.
 */
internal object LoaderTexts {
    /** @return by namespace, for those of [english] that have such lines */
    fun of(language: String, english: Map<String, Map<String, String>>): Map<String, Texts> {
        val file = LoaderTexts::class.java.getResourceAsStream("loaders/$language.json") ?: return emptyMap()
        val lines = Json.read(String(file.use { it.readBytes() }, Charsets.UTF_8)) as Map<*, *>
        val found = HashMap<String, Texts>()
        for ((name, installed) in english) {
            val rows = LinkedHashMap<String, List<Row>>()
            for ((key, line) in lines) if (key in installed) rows[key as String] = rows(line as List<*>)
            if (rows.isNotEmpty()) found[name] = Texts(rows, emptyMap())
        }
        return found
    }

    /** @param line the text, and then each English it is right for */
    private fun rows(line: List<*>) = line.drop(1).map { Row(line[0] as String, SourceHash.hex(it as String), corrects = false) }
}
