package gg.moru.mangchi.core

/** Guide books: text in files of their own, one for each page and language. All paths are below `assets/` or `data/`. */
internal object Pages {
    private val FOLDERS = setOf("patchouli_books", "ae2guide", "guides", "book", "books")

    private const val LANGUAGE = "[a-z]{2,3}_[a-z0-9]{2,8}"

    /**
     * English is a language beside the others in Patchouli's books, and what is there without one in GuideME's.
     * A template says nothing itself: it has the names of what a page fills in, `#title`, and with those translated
     * all pages it is for come out wrong. The last is a language file where the game has none, which the mod reads
     * itself: the journal of Blue Skies.
     */
    private val BESIDE = listOf(
        Regex("([a-z0-9_.-]+/patchouli_books/[^/]+/)($LANGUAGE)(/(?!templates/).+\\.json)"),
        Regex("([a-z0-9_.-]+/books?/(?:.+/)?)($LANGUAGE)(/.+\\.json)"),
        Regex("(?![^/]+/lang/)(?!.+/assets/)([a-z0-9_.-]+/(?:.+/)?)($LANGUAGE)(\\.json)"),
    )
    private val BELOW = listOf(
        Regex("([a-z0-9_.-]+/[a-z0-9_.-]+/)_($LANGUAGE)/(.+\\.md)"),
        Regex("([a-z0-9_.-]+/guides/[^/]+/[^/]+/)_($LANGUAGE)/(.+\\.md)"),
    )
    /** Oracle Index has English there without a language too, and the others below `translated`, or `.translated` in a book without `content` and `docs`. */
    private val ORACLE = Regex("(oracle_index/books/[^/]+/)\\.?translated/($LANGUAGE)/(.+\\.mdx|(?:.+/)?_meta\\.json)")
    private val ORACLE_TITLES = Regex("oracle_index/books/[^/]+/(?!\\.?translated/)(?:.+/)?_meta\\.json")
    private val PART = Regex("(?!\\.+$)[a-z0-9_.-]+")

    /** Pages of a mod's own kind. Whoever knows none of these names finds them by the language in the path. */
    private val OWN_KIND = listOf(".md", ".txt", ".xml")
    private val NUMBER = Regex("(?:_\\d+)?")
    private val IN_A_LANGUAGE = Regex("[/\\\\_.-]$LANGUAGE(?:_\\d+)?[/\\\\.]")

    /** Before the path of a book that lies in the game's folder. Patchouli takes it for its own. */
    const val OF_MODPACK = "patchouli/"
    private const val LONGEST = 255

    /**
     * Whether a file may be a page. A guide of GuideME can be in a folder of any name, so there all Markdown may be.
     *
     * @param folder the one of the namespace that it is in
     */
    fun mayBe(folder: String, file: String, language: String): Boolean {
        val name = file.substring(file.lastIndexOfAny(charArrayOf('/', '\\')) + 1)
        return folder in FOLDERS || name.endsWith(".md") || name == "en_us.json" || name == "$language.json" ||
            isOfOwnKind(file)
    }

    /** Whether [path] is a page in English, and in JSON. */
    fun isEnglish(path: String) =
        BESIDE.any { it.matchEntire(path)?.destructured?.component2() == "en_us" } || ORACLE_TITLES.matches(path)

    /**
     * Whether [path] is in English the kind of page that is a language file, with nothing in it but texts and their keys. In
     * `.assets` a book of Oracle Index has a copy of its mod's, which only the site for these books reads.
     */
    fun isLanguageFile(path: String) = path.endsWith("/en_us.json") && isEnglish(path) && "/.assets/" !in path

    /**
     * The installed page with what a translation says in it. That one may be for another version of the mod, where an
     * item, a chapter or a boss goes by another name, and with one name that the game doesn't know Patchouli shows
     * nothing of the whole book.
     *
     * @return [said] itself when it is different in nothing but its texts; null when it is no page
     */
    fun fitted(english: String, said: String): String? {
        val translation = read(said) ?: return null
        val page = read(english) ?: return said
        val fitted = fitted(page, translation)
        return if (fitted == translation) said else StringBuilder().also { Json.write(fitted, it) }.toString()
    }

    /**
     * The mod's own page, with what it has left in English, or does not say at all, from ours.
     *
     * @param ours fits [english]
     * @return [theirs] itself when ours leaves the same words in English, [ours] for a page that the game can't read; null when
     *     there is nothing left
     */
    fun completed(theirs: String, english: String, ours: String, isTranslated: (String) -> Boolean): String? {
        var added = false
        var isLeft = false
        fun completed(theirs: Any?, english: Any?, ours: Any?): Any? = when {
            theirs is Map<*, *> && english is Map<*, *> && ours is Map<*, *> -> {
                val more = english.keys.filter { it !in theirs && ours[it] != english[it] && names(ours[it]).isEmpty() }
                added = added || more.isNotEmpty()
                isLeft = isLeft || english.any { (name, value) -> name !in theirs && ours[name] == value && hasWords(value) }
                theirs.mapValues { (name, value) -> completed(value, english[name], ours[name]) } + more.associateWith { ours[it] }
            }
            theirs is List<*> && english is List<*> && ours is List<*> && english.size == ours.size && isBeginning(theirs, english) -> {
                // Made when the English one had no more.
                val isMore = ours.drop(theirs.size) != english.drop(theirs.size)
                added = added || isMore
                isLeft = isLeft || !isMore && hasWords(english.drop(theirs.size))
                theirs.mapIndexed { at, value -> completed(value, english[at], ours[at]) } + if (isMore) ours.drop(theirs.size) else emptyList()
            }
            theirs is String && theirs == english && ours is String && !isTranslated(theirs) -> {
                added = added || ours != english
                isLeft = isLeft || hasWords(theirs)
                ours
            }
            else -> theirs
        }
        val page = completed(read(theirs) ?: return ours, read(english), read(ours))
        return if (added) StringBuilder().also { Json.write(page, it) }.toString() else theirs.takeIf { isLeft }
    }

    private fun hasWords(value: Any?): Boolean = when (value) {
        is Map<*, *> -> value.values.any(::hasWords)
        is List<*> -> value.any(::hasWords)
        is String -> !isName(value) && Join.says(value)
        else -> false
    }

    /** Whether a list goes on where [theirs] ends: until there both are about the same things. */
    private fun isBeginning(theirs: List<*>, english: List<*>) =
        theirs.size == english.size || theirs.size < english.size && theirs.indices.all { names(theirs[it]) == names(english[it]) }

    private fun read(page: String): Any? = try {
        Json.readLenient(page)
    } catch (broken: JsonError) {
        null
    }

    private fun fitted(english: Any?, said: Any?): Any? = when {
        english is Map<*, *> && said is Map<*, *> -> english.mapValues { (name, value) -> if (name in said) fitted(value, said[name]) else value }
        english is List<*> && said is List<*> -> when {
            english.size == said.size -> english.zip(said, ::fitted)
            // One more or one less, and nobody can tell which it is. As a whole they do if they name nothing new.
            names(english).containsAll(names(said)) -> said
            else -> english
        }
        english is String && said is String && !isName(english) -> said
        else -> english
    }

    private fun names(value: Any?): Set<String> = when (value) {
        is Map<*, *> -> value.values.flatMapTo(HashSet(), ::names)
        is List<*> -> value.flatMapTo(HashSet(), ::names)
        is String -> if (isName(value)) setOf(value) else emptySet()
        else -> emptySet()
    }

    /** What stands for something in the game, such as `minecraft:stone`, a number or a color, and is read by nobody. */
    private fun isName(text: String) = text.all { it in '!'..'~' } && (text.none { it in 'A'..'Z' } || text.any { it in ":/_{}[]#=" })

    /** Whether it is a page of a kind that only its mod knows, in a folder or with a name for each language. */
    fun isOfOwnKind(path: String) = OWN_KIND.any(path::endsWith) && IN_A_LANGUAGE.containsMatchIn(path)

    /** Whether a translation of it can lie beside it. What a book says of itself is in one file for all languages. */
    fun hasPlace(path: String) = if (path.endsWith(".json")) isEnglish(path) else !path.endsWith(".lang")

    /** What a page is called here, by where its file lies: in a mod, in a pack, or beside them in the game's folder. */
    fun below(file: String): String? = when {
        "assets/" in file -> file.substringAfter("assets/")
        "data/" in file -> file.substringAfter("data/")
        file.startsWith("patchouli_books/") -> OF_MODPACK + file
        else -> null
    }

    /**
     * The English page [path] is a translation of; null when it is not a page in [language], or when it leads
     * out of its folder.
     */
    fun original(path: String, language: String): String? {
        if (path.length > LONGEST || !path.split('/').all { PART.matches(it) }) return null
        ORACLE.matchEntire(path)?.destructured?.let { (book, found, page) -> return if (found == language) book + page else null }
        for (place in BESIDE) {
            val (folder, found, page) = (place.matchEntire(path) ?: continue).destructured
            return if (found == language) "${folder}en_us$page" else null
        }
        for (place in BELOW) {
            val (folder, found, page) = (place.matchEntire(path) ?: continue).destructured
            return if (found == language) folder + page else null
        }
        return if (OWN_KIND.any(path::endsWith)) ofOwnKind(path.split('/'), language) else null
    }

    /**
     * The page in English where a mod has a folder for each language, `manual/ko_kr/drill.txt` or
     * `bestiary/ko_kr_0/drill.txt`, or a name, `text/drill_ko_kr.txt`. In Lavender's books English has no folder.
     */
    private fun ofOwnKind(parts: List<String>, language: String): String? {
        if (parts.size > 3 && parts[1] == "lavender" && (parts[2] == "entries" || parts[2] == "categories")) {
            return if (parts.size > 5 && parts[4] == language) (parts.take(4) + parts.drop(5)).joinToString("/") else null
        }
        for (at in 2 until parts.size) {
            val english = if (at == parts.lastIndex) ofName(parts[at], language) else ofFolder(parts[at], language)
            if (english != null) return (parts.take(at) + english + parts.drop(at + 1)).joinToString("/")
        }
        return null
    }

    private fun ofFolder(name: String, language: String): String? {
        val number = name.removePrefix(language)
        return if (number != name && NUMBER.matches(number)) "en_us$number" else null
    }

    private fun ofName(file: String, language: String): String? {
        val name = file.substringBeforeLast('.')
        val before = name.removeSuffix(language)
        val isApart = before != name && (before.isEmpty() || before.last() in "_-.")
        return if (isApart) before + "en_us" + file.substring(name.length) else null
    }
}
