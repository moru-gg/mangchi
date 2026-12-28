package gg.moru.mangchi.core

import java.util.function.Supplier

/** Puts together all that a game has to say, with whose each text is and what it is there for. */
internal class AllTexts(private val game: Game, private val language: String) {
    /**
     * See [Supply.rows].
     *
     * @param code the texts in the mods' code by mod and key, which the game may have read before they were found
     */
    fun rows(
        english: Map<*, *>, packs: Packs, shown: Map<*, *>, edits: List<Edit>, code: Map<String, Map<String, String>>, seen: Supplier<Set<String>>,
    ): TextRows {
        val owners = owners(packs)
        fun row(key: String, mod: String, kind: TextKind, source: String): TextRow {
            val text = shown[key] as? String ?: source
            val isTranslated = if (text == source) !Join.says(source) else Join.isIn(language, text) || !Join.says(source)
            return TextRow(key, mod, kind, source, text, isTranslated, null)
        }
        val rows = ArrayList<TextRow>(english.size)
        for ((key, source) in english) {
            if (key !is String || source !is String || source.isBlank() || key.startsWith(OUR_KEYS) || key.startsWith(Join.IN_CODE)) continue
            rows += row(key, owners[key] ?: game.loader.name.lowercase(), kind(key), source)
        }
        for ((mod, texts) in code) for ((key, source) in texts) rows += row(key, mod, TextKind.CODE, source)
        val ofModpack = ofModpack(shown)
        for ((source, kind) in ofModpack) rows += row(modpackKey(source), "", kind, source)
        // These have a hash for a key, so nobody would know any more what they are of.
        for (edit in edits) if (edit.key.startsWith(Join.IN_CODE) && code[edit.mod]?.get(edit.key) == null && edit.source !in ofModpack) {
            rows += row(edit.key, edit.mod, if (edit.mod.isEmpty()) TextKind.OTHER else TextKind.CODE, edit.source)
        }
        // For whoever goes through them one by one. Quests stay in the order in which the modpack tells them.
        rows.sortWith(compareBy({ it.mod }, { it.kind }, { if (it.mod.isEmpty() || it.kind == TextKind.CODE) "" else it.key }))
        val texts = TextRows(rows)
        // Java takes several times as long for the first ones, and the pointer rests on something then.
        for (i in rows.indices step rows.size / 64 + 1) texts.find("${rows[i].shown} x1", emptyList())
        texts.seen = {
            seen.get().asSequence().flatMap { sequenceOf(it, it.trim(), it.replace('§', '&')) }.distinct()
                .filter { modpackKey(it) in shown }.map { row(modpackKey(it), "", TextKind.OTHER, it) }.toList()
        }
        return texts
    }

    /** Which mod has a file with each text in it, by the keys. The game itself puts all of them into one. */
    private fun owners(packs: Packs): Map<String, String> {
        val places = Places(game, language)
        val owners = HashMap<String, String>()
        for (name in packs.names) for (file in packs.files(name, places.english)) for (key in places.keys(file)) owners[key] = name
        return owners
    }

    /** What the modpack says itself and has no key for, as far as it is known here what that is in English. */
    private fun ofModpack(shown: Map<*, *>): Map<String, TextKind> {
        val texts = LinkedHashMap<String, TextKind>()
        fun isShown(text: String) = modpackKey(text) in shown
        for (text in Quests(game.folder).texts(::isShown)) texts[text] = TextKind.QUEST
        // A layout is full of names and numbers, and only a translation tells which of them are read.
        for (text in ModpackFiles.menuTexts(game.folder)) if (isShown(text)) texts.putIfAbsent(text, TextKind.SCREEN)
        return texts
    }

    private fun modpackKey(text: String) = Join.SHOWN + SourceHash.hex(text)

    private fun kind(key: String): TextKind {
        val steps = key.split('.')
        val of = OF_KEY[steps[0]]
        // `item.create.wrench` is the name of a thing whatever that is called, and what comes behind it is about it.
        for (i in (if (of == null) 1 else 3) until steps.size) IN_KEY[steps[i].trimEnd { it.isDigit() || it in "_[]" }]?.let { return it }
        return of ?: TextKind.OTHER
    }

    private companion object {
        const val OUR_KEYS = "key.${About.ID}."
        val IN_KEY = mapOf(
            "tooltip" to TextKind.TOOLTIP, "tooltips" to TextKind.TOOLTIP, "desc" to TextKind.TOOLTIP, "description" to TextKind.TOOLTIP,
            "lore" to TextKind.TOOLTIP, "flavor" to TextKind.TOOLTIP, "flavour" to TextKind.TOOLTIP, "book" to TextKind.BOOK, "guide" to TextKind.BOOK,
            "guidebook" to TextKind.BOOK, "lexicon" to TextKind.BOOK, "page" to TextKind.BOOK, "pages" to TextKind.BOOK, "entry" to TextKind.BOOK,
            "entries" to TextKind.BOOK, "quest" to TextKind.QUEST, "quests" to TextKind.QUEST, "gui" to TextKind.SCREEN, "screen" to TextKind.SCREEN,
            "button" to TextKind.SCREEN, "config" to TextKind.SCREEN, "configuration" to TextKind.SCREEN,
        )
        val OF_KEY = mapOf(
            "item" to TextKind.ITEM, "block" to TextKind.BLOCK, "tile" to TextKind.BLOCK, "tooltip" to TextKind.TOOLTIP, "gui" to TextKind.SCREEN,
            "screen" to TextKind.SCREEN, "container" to TextKind.SCREEN, "button" to TextKind.SCREEN, "menu" to TextKind.SCREEN, "options" to TextKind.SCREEN,
            "config" to TextKind.SCREEN, "key" to TextKind.SCREEN, "quest" to TextKind.QUEST, "quests" to TextKind.QUEST, "ftbquests" to TextKind.QUEST,
            "book" to TextKind.BOOK, "guide" to TextKind.BOOK, "patchouli" to TextKind.BOOK,
            "entity" to TextKind.OTHER, "effect" to TextKind.OTHER, "enchantment" to TextKind.OTHER, "biome" to TextKind.OTHER, "itemGroup" to TextKind.OTHER,
        )
    }
}
