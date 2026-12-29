package gg.moru.mangchi.core

/** How many lines went in, and why the others did not. */
internal class Count {
    var used = 0
    /** The installed mod has no such line. */
    var missing = 0
    /** Its English is another one by now. */
    var changed = 0
    /** The mod says it in this language itself. */
    var own = 0
    /** `%s` and its kind do not fit, or nobody can tell which value is which. */
    var slots = 0
    /** Of [used], those whose values stood the wrong way round. */
    var turned = 0
    var pages = 0

    override fun toString() =
        "$used lines, $turned with their values put in order, $pages pages; left out: $missing not in the mods, " +
            "$changed for another English, $own the mods translate themselves, $slots with other placeholders"
}

/**
 * Fits translations to what is installed, line by line.
 *
 * @param order null when nobody here knows about it; then a line only has to have the same values
 */
internal class Join(private val installed: Installed, private val language: String, private val order: WordOrder? = null) {
    /** AE2's guide has learned languages with GuideME. The one before shows a page beside the English one as one more page. */
    private val guideIsEnglish get() = "guideme" !in installed.namespaces

    val count = Count()

    /** Lines with their values put right, and how the translation has them. */
    private val written = HashMap<String, String>()

    /** @param translations best first; the first that fits a line has it */
    fun lang(namespace: String, translations: List<Texts>): Map<String, String> {
        val english = installed.english[namespace].orEmpty()
        val own = installed.own[namespace].orEmpty()
        val lines = LinkedHashMap<String, String>()
        for (key in translations.flatMapTo(LinkedHashSet()) { it.lang.keys }) {
            if (key in lines) continue
            val rows = translations.flatMap { it.lang[key].orEmpty() }
            if (key.startsWith(IN_CODE)) {
                // Its English is part of the key.
                rows.firstOrNull()?.let { lines[key] = it.text }
                continue
            }
            val source = english[key]
            if (source == null) {
                count.missing++
                continue
            }
            fun saysItself(key: String) = own[key].let { it != null && it != english[key] && isIn(language, it) }
            val whole = rows.firstOrNull { sentence(key, it, english) != null }
            val sentence = whole?.let { sentence(key, it, english) }
            if (sentence != null && (whole.corrects || sentence.keys.none(::saysItself))) {
                lines += sentence
                continue
            }
            if (isTheSame(source, own[key]) && rows.none { it.corrects }) continue
            val row = fitting(source, rows) ?: continue
            if (saysItself(key) && !row.corrects) count.own++ else lines[key] = row.text
        }
        count.used += lines.size
        count.turned += lines.values.count { it in written }
        for (key in installed.renamed[namespace].orEmpty()) {
            val source = english[key] ?: continue
            when (lines[key]) {
                // Its own name in English says more than the Korean one of what it was before.
                null -> lines[key] = source
                source -> lines[SAME + key] = ""
            }
        }
        for ((key, blanks) in installed.blanks[namespace].orEmpty()) {
            val line = lines[key] ?: continue
            val whole = blanks.around(line)
            written[whole] = written[line] ?: line
            lines[key] = whole
        }
        return lines
    }

    /** @return which of [translations] most of [lines] are from; null when there are none */
    fun source(lines: Map<String, String>, translations: List<Texts>): Int? {
        val counts = IntArray(translations.size)
        for ((key, line) in lines) {
            val text = written[line] ?: line
            val from = translations.indexOfFirst { texts -> texts.lang[key].orEmpty().any { it.text == text } }
            if (from >= 0) counts[from]++
        }
        return counts.indices.maxByOrNull { counts[it] }?.takeIf { counts[it] > 0 }
    }

    /**
     * @param ours what [lang] has for it
     * @param by whose most of it is
     */
    fun part(namespace: String, ours: Map<String, String>, by: Credit?): Part {
        val own = installed.own[namespace].orEmpty()
        var lines = 0
        var fromUs = 0
        var fromIt = 0
        for ((key, english) in installed.english[namespace].orEmpty()) {
            val stand = stand(language, english, own[key])
            if (stand == LineScan.Stand.WORDLESS) continue
            lines++
            val isLeft = ours[key] == english && key in installed.renamed[namespace].orEmpty() && SAME + key !in ours
            if (key in ours && !isLeft) fromUs++ else if (stand == LineScan.Stand.THERE) fromIt++
        }
        return Part(namespace, lines, fromUs, fromIt, by)
    }

    /**
     * A sentence that goes over several lines, `tooltip.1` and those after it, stands at the first of them
     * with the hash of them all.
     *
     * @return each line's part; null when [row] is no such sentence, or not of these lines
     */
    private fun sentence(key: String, row: Row, english: Map<String, String>): Map<String, String>? {
        if (row.source == null || '\n' !in row.text) return null
        val parts = row.text.split('\n')
        val keys = generateSequence(key, ::next).take(parts.size).toList()
        val sources = keys.map { english[it] ?: return null }
        if (sources.size < parts.size || SourceHash.hex(sources.joinToString("\n")) != row.source) return null
        return keys.indices.associate { keys[it] to (right(sources[it], parts[it]) ?: return null) }
    }

    /** `tooltip.1` → `tooltip.2`, `lore[0]` → `lore[1]`, `line_09` → `line_10`. */
    private fun next(key: String): String? {
        val (before, number, after) = NUMBERED.matchEntire(key)?.destructured ?: return null
        return before + (number.toInt() + 1).toString().padStart(number.length, '0') + after
    }

    fun pages(namespace: String, translations: List<Texts>): Map<String, String> {
        val pages = LinkedHashMap<String, String>()
        for (texts in translations) {
            for ((below, text) in texts.pages) {
                val path = "$namespace/$below"
                val original = Pages.original(path, language) ?: continue
                if (original !in installed.pages) continue
                val english = installed.originals[original]
                var page = if (english == null) text else Pages.fitted(english, text) ?: continue
                if (path in installed.pages) {
                    val theirs = installed.translated[path]
                    if (english == null || theirs == null) continue
                    page = Pages.completed(theirs, english, page) { isIn(language, it) } ?: continue
                }
                pages.putIfAbsent(if (guideIsEnglish && "/ae2guide/" in original) original else path, page)
            }
        }
        count.pages += pages.size
        return pages
    }

    /**
     * Lines for texts that have no key of their own, as in quests and scripts, by the hash of their English.
     *
     * @param modpacks best first
     */
    fun shown(modpacks: List<ModpackTexts>, quests: Quests, files: ModpackFiles): Map<String, String> {
        val lines = LinkedHashMap<String, String>()
        for (modpack in modpacks) {
            for ((hash, text) in quests.byHash(modpack.quests)) lines.putIfAbsent(SHOWN + hash, text)
            for ((hash, text) in modpack.shown) lines.putIfAbsent(SHOWN + hash, text)
            for ((hash, text) in files.byHash(modpack.files)) lines.putIfAbsent(SHOWN + hash, text)
        }
        count.used += lines.size
        for (word in modpacks.flatMapTo(HashSet()) { it.words }) lines[SHOWN + word]?.let { lines[ONE_WORD + word] = it }
        for (two in modpacks.flatMapTo(HashSet()) { it.signs }) lines[ON_SIGN + two] = ""
        return lines
    }

    private fun fitting(source: String, rows: List<Row>): Row? {
        val hash by lazy(LazyThreadSafetyMode.NONE) { SourceHash.hex(source) }
        if (rows.isEmpty()) return null
        val same = rows.filter { it.source == null || it.source == hash }
        if (same.isEmpty()) {
            count.changed++
            return null
        }
        for (row in same) {
            val text = right(source, row.text) ?: continue
            return if (text == row.text) row else Row(text, row.source, row.corrects)
        }
        count.slots++
        return null
    }

    /** [line] as the game may show it for [source]; null when it may not. */
    private fun right(source: String, line: String): String? {
        val slots = Slots.of(source)
        val text = if (order == null || slots.size < 2) line else order.right(language, source, line)
        if (text == null || Slots.of(text) != slots) return null
        if (slots.isNotEmpty() && Slots.hasLoose(text) && !Slots.hasLoose(source)) return null
        if (text != line) written[text] = line
        return text
    }

    /** What a player sees without us. */
    fun own(namespace: String, key: String): String? =
        installed.own[namespace]?.get(key)?.takeIf { isIn(language, it) } ?: installed.english[namespace]?.get(key)

    companion object {
        /** Whether there is anything to translate in it. */
        fun says(english: String) = WORD.containsMatchIn(english.replace(CODES, ""))

        /**
         * A letter, an icon or a color is no word. What a translation has for one is from another place with the same letter,
         * where S was the south. And an abbreviation that a mod's own translation has as well stays: a number may stand
         * right behind it, with no room for a longer word.
         */
        private fun isTheSame(english: String, own: String?): Boolean {
            val text = english.replace(CODES, "")
            return Slots.of(english).isEmpty() && !IN_ANY_LANGUAGE.containsMatchIn(text) || COLOR.matches(text) ||
                own == english && !IN_ANY_LANGUAGE.containsMatchIn(text.replace(ABBREVIATION, ""))
        }

        /** What a [LineScan] says of a line, as near as one gets without it. */
        fun stand(language: String, english: String, said: String?): LineScan.Stand = when {
            !says(english) -> LineScan.Stand.WORDLESS
            said != null && said != english && isIn(language, said) -> LineScan.Stand.THERE
            else -> LineScan.Stand.OPEN
        }

        /** A mod's own language file is often a copy of the English one, of an older version too, or has empty lines. */
        fun isIn(language: String, line: String) =
            line.isNotBlank() && (LETTERS[language.substringBefore('_')]?.containsMatchIn(line) ?: true)

        private val CYRILLIC = Regex("[\\u0400-\\u04ff]")

        /** For languages in Latin letters nobody can tell. */
        private val LETTERS = mapOf(
            "ko" to Regex("[\\u1100-\\u11ff\\u3130-\\u318f\\uac00-\\ud7a3]"),
            "ja" to Regex("[\\u3040-\\u30ff\\u4e00-\\u9fff]"),
            "zh" to Regex("[\\u4e00-\\u9fff]"),
            "ru" to CYRILLIC, "uk" to CYRILLIC, "be" to CYRILLIC, "bg" to CYRILLIC, "kk" to CYRILLIC,
            "el" to Regex("[\\u0370-\\u03ff]"),
            "he" to Regex("[\\u0590-\\u05ff]"),
            "ar" to Regex("[\\u0600-\\u06ff]"), "fa" to Regex("[\\u0600-\\u06ff]"),
            "th" to Regex("[\\u0e00-\\u0e7f]"),
        )
        /** Placeholders and colors, which are the same in every language, and so are single letters. */
        private val CODES = Regex("%(?:\\d+\\$)?[a-zA-Z]|§.")
        private val WORD = Regex("[a-zA-Z]{2}")
        private val IN_ANY_LANGUAGE = Regex("\\p{L}{2}|[\\u3040-\\u30ff\\u3400-\\u9fff\\uac00-\\ud7a3]")
        private val ABBREVIATION = Regex("\\b[a-zA-Z]{1,3}\\.")
        private val COLOR = Regex("#?(?=[a-fA-F]*\\d)[0-9a-fA-F]{6}")
        private val NUMBERED = Regex("(.*?)(\\d{1,8})(]?)")
        const val IN_CODE = "moru."
        const val SHOWN = "moru.shown."
        /** Says of a text among [SHOWN] that it is known by one word. */
        const val ONE_WORD = "moru.word."
        /** Says of two texts, with a break between them, that a sign has them one below the other. */
        const val ON_SIGN = "moru.sign."
        /** Says that nobody wants to see any of these now. */
        const val OFF = "moru.off"
        /** Says that a translation leaves a new name by a modpack in English. Without one we do that too. */
        const val SAME = "${About.ID}.same."
    }
}

/** What a line leaves open for the game to fill in. A mod that fills in more than a line takes can crash. */
internal object Slots {
    // Anyone can upload a line, so no two parts of this may read the same character: that takes n² steps.
    private val SLOT = Regex("%(?:(\\d+)\\$)?[-#+,(<]*\\d*(?:\\.\\d+)?([a-zA-Z%])")
    private val READ = Regex("%%|%(?:\\d+\\$)?[-#+,(<]*\\d*(?:\\.\\d+)?[a-zA-Z]")
    private val PERCENT = Regex("${READ.pattern}|%")

    /** Whether a `%` in it belongs to nothing. The game shows such a line as it is written, `%s` and all. */
    fun hasLoose(text: String) = '%' in READ.replace(text, "")

    /** [text] with two for each of these, which the game shows as one. */
    fun doubled(text: String) = PERCENT.replace(text) { if (it.value == "%") "%%" else it.value }

    /** Which value goes in and as what; the order is a language's own business. */
    fun of(text: String): Set<String> {
        if ('%' !in text) return emptySet()
        val slots = HashSet<String>()
        var next = 1
        for (slot in SLOT.findAll(text)) {
            val (index, kind) = slot.destructured
            if (kind == "%") continue
            slots += (index.ifEmpty { (next++).toString() }) + kind
        }
        return slots
    }
}
