package gg.moru.mangchi.core

import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

/**
 * What the installed mods bring that a translation has to fit.
 *
 * @property namespaces every one there is a folder or a mod for
 * @property english lines by namespace and key, as a player gets them
 * @property blanks what stands around those of [english] that were read without it
 * @property rich those of [english] that are made of parts, whole
 * @property own what is there in the player's language already
 * @property renamed lines of the mods that a modpack says something else in, and for which [own] had only the old name
 * @property pages paths below `assets/` or `data/` of all files of guide books, in every language
 * @property laid those of [pages] that a modpack has put over the mods
 * @property originals what is in those of [pages] that are in English and JSON
 * @property translated the same for the player's language
 * @property mods one for each jar, in the order of their names
 * @property apart language files where the game has none, by their folder. A mod reads those itself, for what its server says
 * @property inner what is in resource packs that a mod has inside
 * @property broken namespaces with a file for the language that the game cannot read. It reads no other of that name then,
 *     ours neither
 * @property saved what can be read of those files all the same, line by line. Any other file knows better
 * @property ofLoader the namespaces that the loader itself has texts in
 */
internal class Installed {
    val mods = ArrayList<Mod>()
    val ofLoader = HashSet<String>()
    val namespaces = HashSet<String>()
    val english = HashMap<String, MutableMap<String, String>>()
    val blanks = HashMap<String, MutableMap<String, Lang.Blanks>>()
    val rich = HashMap<String, MutableMap<String, Any?>>()
    val own = HashMap<String, MutableMap<String, String>>()
    val renamed = HashMap<String, MutableSet<String>>()
    val pages = HashSet<String>()
    val laid = HashSet<String>()
    val originals = HashMap<String, String>()
    val translated = HashMap<String, String>()
    val apart = HashMap<String, Apart>()
    val inner by lazy(LazyThreadSafetyMode.NONE) { Installed() }
    val broken = HashSet<String>()
    val saved = HashMap<String, MutableMap<String, String>>()

    /** Lines by their keys, in both languages. */
    class Apart {
        val english = HashMap<String, String>()
        val own = HashMap<String, String>()
    }

    /**
     * Puts [over] over what is here.
     *
     * @param renames whether it is a modpack's, where another English is another name and not another version
     */
    fun add(over: Installed, renames: Boolean = false) {
        namespaces += over.namespaces
        for ((name, lines) in over.english) {
            val here = english.getOrPut(name) { HashMap() }
            if (renames) own[name]?.let { rename(name, here, lines, it) }
            here += lines
            blanks[name]?.keys?.removeAll(lines.keys)
            rich[name]?.keys?.removeAll(lines.keys)
        }
        for ((name, lines) in over.blanks) blanks.getOrPut(name) { HashMap() } += lines
        for ((name, lines) in over.rich) rich.getOrPut(name) { HashMap() } += lines
        for ((name, lines) in over.own) {
            own.getOrPut(name) { HashMap() } += lines
            renamed[name]?.removeAll(lines.keys)
        }
        for ((name, lines) in over.saved) {
            val here = own.getOrPut(name) { HashMap() }
            for ((key, line) in lines) if (here.putIfAbsent(key, line) == null) renamed[name]?.remove(key)
        }
        pages += over.pages
        if (renames) laid += over.pages
        originals += over.originals
        translated += over.translated
        for ((folder, lines) in over.apart) {
            val here = apart.getOrPut(folder) { Apart() }
            here.english += lines.english
            here.own += lines.own
        }
        broken += over.broken
        mods += over.mods
    }

    /**
     * Puts under what is here the lines that only [under] has. Whether a pack inside of a mod is switched on is up to
     * the player, but where a line has no other English nothing can be wrong with it.
     */
    fun addUnder(under: Installed) {
        for ((name, lines) in under.english) {
            if (name == GAME || name !in namespaces) continue
            val here = english.getOrPut(name) { HashMap() }
            val new = lines.keys.filter { here.putIfAbsent(it, lines.getValue(it)) == null }
            val said = under.saved[name].orEmpty() + under.own[name].orEmpty()
            own.getOrPut(name) { HashMap() } += new.filter { it in said }.associateWith(said::getValue)
            for ((key, line) in under.rich[name].orEmpty()) if (key !in here) rich.getOrPut(name) { HashMap() }.putIfAbsent(key, line)
        }
    }

    private fun rename(name: String, before: Map<String, String>, after: Map<String, String>, own: MutableMap<String, String>) {
        for ((key, line) in after) {
            if (key !in own || before[key].let { it == null || words(it) == words(line) }) continue
            own -= key
            renamed.getOrPut(name) { HashSet() } += key
        }
    }

    /** A modpack often has a copy of a mod's whole file, from a version that only wrote it a little differently. */
    private fun words(line: String) = line.replace(COLOR, "").filter { it.isLetterOrDigit() }.lowercase()

    /** The mods, each with the namespaces that are its own and nobody else's. What is written in its code goes by its id. */
    fun owners(): List<Mod> {
        val owner = HashMap<String, Mod>()
        for (mod in mods) for (name in mod.namespaces + mod.id) if (name == mod.id || name !in owner) owner[name] = mod
        return mods.map { mod -> Mod(mod.id, mod.name, mod.file, mod.logo, (mod.namespaces + mod.id).distinct().filter { owner[it] === mod }) }
    }

    private companion object {
        val COLOR = Regex("\u00A7.")
    }
}

/**
 * The places in a game folder that texts come from: the mods, with the jars inside them, and what a modpack
 * lays over them, which renames things and says them in other words.
 */
internal class Places(private val of: Game, private val language: String) {
    private val game = of.folder

    /** The mods themselves. */
    val jars: List<Path> = if (!of.isOld) children("mods").filter { it.toString().endsWith(".jar") }
    else (children("mods") + children("mods/${of.version}")).filter { it.toString().endsWith(".jar") || it.toString().endsWith(".zip") }

    private val loaderJar = of.loaderJar

    /** Jars, ZIPs and folders with an `assets` folder, the later over the earlier. */
    private val roots: List<Path> = listOfNotNull(loaderJar) + jars +
        PACKS.map(game::resolve).filter { Files.isDirectory(it) } +
        LOADED_FROM.flatMap { children(it) }.filter(::isPack)

    /** Those that are switched on in the game itself, by the modpack or by the player. */
    private val chosen: List<Path> = children("resourcepacks").filter(::isPack).associateBy { it.fileName.toString() }
        .let { packs -> Options.resourcePacks(game).mapNotNull(packs::get) }

    /** Where Resource Loader has what others have in an `assets` folder, under the mods and over them. */
    private val assets: List<Path> = if (of.isOld) listOf("resources", "oresources").map(game::resolve).filter { Files.isDirectory(it) } else emptyList()
    private val under = game.resolve("resources")

    /** Books that a modpack has beside its mods. Patchouli takes them for its own. */
    private val books = files(game.resolve("patchouli_books")).filter { it.toString().endsWith(".json") }

    private val ending = if (of.isOld) ".lang" else ".json"

    /** Where a mod has its texts, below its name. */
    val english = "lang/en_us$ending"

    /** The language files that some mods write beside their settings, for a modpack to change. */
    private val ofSettings = children("config").flatMap { children(it.resolve("lang")) }
        .filter { it.fileName.toString().let { name -> name == "en_us$ending" || name == "$language$ending" } }

    private fun isPack(file: Path) = Files.isDirectory(file) || file.toString().endsWith(".zip")

    private fun children(folder: String) = children(game.resolve(folder))

    /** Nothing in a folder that is not there or that nobody may read; a link to nowhere is nothing either. */
    private fun children(folder: Path): List<Path> = try {
        if (Files.isDirectory(folder)) Files.newDirectoryStream(folder).use { it.sorted() }.filter { Files.exists(it) }
        else emptyList()
    } catch (unreadable: IOException) {
        emptyList()
    }

    /** All files in a folder and the folders in it, not further down than anyone puts them. */
    private fun files(folder: Path, depth: Int = 12): List<Path> = children(folder).flatMap { child ->
        if (!Files.isDirectory(child)) listOf(child) else if (depth > 0) files(child, depth - 1) else emptyList()
    }

    /** Those somebody may have open: in the packs that are folders, also those a person has put in. */
    fun languageFiles(): List<Path> =
        ((roots + children("resourcepacks")).filter { Files.isDirectory(it) }.map { it.resolve("assets") } + assets)
            .flatMap { children(it) }.map { it.resolve("lang/$language$ending") }

    /** The same as long as nothing comes, goes or changes. */
    val signature: String by lazy {
        val list = StringBuilder(language)
        val packs = (roots + chosen).flatMap { if (Files.isDirectory(it)) texts(it.resolve("assets")) else listOf(it) } + assets.flatMap(::texts)
        for (file in packs + books + ofSettings + Quests.files(game) + ModpackFiles.menus(game)) {
            list.append('\n').append(name(file)).append(' ').append(stamp(file))
        }
        sha256(list.toString().toByteArray())
    }

    /** The loader is not in the game's folder, and may be on another drive. */
    private fun name(file: Path) = if (file == loaderJar) file else game.relativize(file)

    private fun path(file: Path) = game.relativize(file).joinToString("/")

    /** Those of [others] that have resources for the game, but are no mods. */
    val resources: Set<String> get() = (LOADED_FROM.flatMap(::children) + chosen).filter { !Files.isDirectory(it) }.mapTo(HashSet(), ::path)

    /**
     * By their paths from the game folder on: the mods, all packs, and every other file that may have something to read.
     * Of what is for FTB Quests, [Quests] knows better what somebody sees.
     */
    fun others(): List<String> {
        val packs = (LOADED_FROM + DATA_FROM).flatMap(::children).filter { it.toString().endsWith(".zip") } + chosen.filter { !Files.isDirectory(it) }
        val files = LOOSE.map(game::resolve).flatMap(::files) + chosen.filter { Files.isDirectory(it) }.flatMap(::files)
        return (jars + packs + files).map(::path).distinct().filter { "/ftbquests/" !in it }
    }

    /** What the game calls a file of a data pack that is a folder; null for one that is in none. */
    fun dataName(file: String): String? = DATA.matchEntire(file)?.groupValues?.get(1)

    /**
     * What a modpack's data packs have, by the names that the game has for their files, with the one of [files] that it
     * takes each from. They lie over what the mods have.
     *
     * @param files from [others]
     */
    fun data(files: List<String>): Map<String, String> {
        val data = HashMap<String, String>()
        for (file in files) {
            if (DATA_FROM.any { file.startsWith("$it/") } && file.endsWith(".zip")) try {
                ZipFile(game.resolve(file).toFile()).use { zip -> for (entry in zip.entries()) if (entry.name.startsWith("data/")) data[entry.name] = file }
            } catch (unreadable: IOException) {
                // Then the game can't either.
            } else dataName(file)?.let { data[it] = file }
        }
        return data
    }

    fun read(): Installed {
        val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 8)
        val pool = Executors.newFixedThreadPool(threads) { work ->
            Thread(work, "${About.ID} mods").apply { isDaemon = true }
        }
        try {
            val all = Installed()
            val read = (roots + assets + chosen).map { it to pool.submit(Callable { read(it) }) }
            for ((root, found) in read) {
                all.add(found.get(), renames = root !in jars && root != loaderJar && root != under)
                if (root == loaderJar) all.ofLoader += found.get().english.keys
            }
            for ((_, found) in read) all.addUnder(found.get().inner)
            fun each(files: List<Path>, take: (Path) -> Unit) = files.forEach { file ->
                try {
                    take(file)
                } catch (unreadable: IOException) {
                    of.log.warn("could not read ${game.relativize(file)}", unreadable)
                }
            }
            each(books) { page ->
                addPage(Pages.OF_MODPACK + path(page), all) { Files.newInputStream(page) }
                all.laid += Pages.OF_MODPACK + path(page)
            }
            each(ofSettings) { file -> takeApart(path(file), all) { Files.newInputStream(file) } }
            return all
        } finally {
            pool.shutdownNow()
        }
    }

    /** What cannot be read has nothing to translate; the loader will say what is wrong with it. */
    private fun read(root: Path): Installed {
        val found = Installed()
        try {
            if (Files.isDirectory(root)) {
                val from = if (root in assets) root else root.resolve("assets")
                for (file in texts(from)) {
                    take("assets/" + from.relativize(file).joinToString("/"), found) { Files.newInputStream(file) }
                }
            } else {
                ZipFile(root.toFile()).use { zip ->
                    for (entry in zip.entries()) take(entry.name, found) { zip.getInputStream(entry) }
                    if (root in jars) {
                        found.mods += Mod.read(zip, game.relativize(root).joinToString("/"), found.english.filterValues { it.isNotEmpty() }.keys)
                    }
                }
            }
        } catch (problem: Exception) {
            of.log.warn("could not read ${name(root)}", problem)
        }
        if (root in chosen || root == loaderJar) {
            // Many bring textures for mods that are not here, or a copy of the game's own file, which it knows better.
            found.english -= GAME
            found.own -= GAME
            found.saved -= GAME
            found.namespaces.retainAll(found.english.keys + found.own.keys + found.saved.keys + found.pages.map { it.substringBefore('/') })
        }
        return found
    }

    /** The files of an `assets` folder that may matter. */
    private fun texts(assets: Path): List<Path> =
        children(assets).flatMap { children(it) }.flatMap { folder ->
            when (val name = folder.fileName.toString()) {
                "lang" -> files(folder)
                in WITHOUT_TEXTS -> emptyList()
                else -> files(folder).filter { Pages.mayBe(name, it.toString(), language) }
            }
        }

    private fun take(path: String, found: Installed, open: () -> InputStream) {
        val inner = path.lastIndexOf("/assets/")
        when {
            inner >= 0 && LANGUAGE_FILE.matches(path.substring(inner)) -> take(path.substring(inner + 1), found.inner, open)
            path.startsWith("assets/") -> {
                val parts = path.split('/', limit = 4)
                if (parts.size < 3 || parts[1].isEmpty()) return
                val namespace = parts[1]
                found.namespaces += namespace
                if (parts[2] == "lang" && parts.size == 4 && '/' !in parts[3]) {
                    when (parts[3].lowercase()) {
                        "en_us$ending" -> found.english.getOrPut(namespace) { HashMap() } += lines(
                            text(open()), if (of.isOld) found.blanks.getOrPut(namespace) { HashMap() } else HashMap(),
                            found.rich.getOrPut(namespace) { HashMap() },
                        ).orEmpty()
                        "$language$ending" -> {
                            val file = text(open())
                            val own = lines(file, HashMap(), HashMap())
                            if (own == null) found.broken += namespace
                            (if (own == null) found.saved else found.own).getOrPut(namespace) { HashMap() } += own ?: whole(file)
                        }
                    }
                } else if (Pages.mayBe(parts[2], path, language)) {
                    addPage(path.substring("assets/".length), found, open)
                }
            }
            // Patchouli has its books there until 1.16, and until 1.19 it takes them from there too.
            path.startsWith("data/") && "/patchouli_books/" in path ->
                addPage(path.substring("data/".length), found, open)
            path.startsWith("data/") -> takeApart(path, found, open)
            path == "fabric.mod.json" -> {
                val about = Json.readLenient(text(open())) as? Map<*, *>
                (about?.get("id") as? String)?.let { found.namespaces += it }
            }
            path == "mcmod.info" -> found.namespaces += Mod.old(text(open())).mapNotNull { (it["modid"] as? String)?.lowercase() }
            path == "META-INF/mods.toml" || path == "META-INF/neoforge.mods.toml" ->
                MOD_ID.find(text(open()))?.let { found.namespaces += it.groupValues[1] }
            path.endsWith(".jar") && NESTED.any { path.startsWith(it) } ->
                ZipInputStream(open()).use { inner ->
                    while (true) {
                        val entry = inner.nextEntry ?: break
                        // Jars in the jar's jars are libraries.
                        if (!entry.name.endsWith(".jar")) take(entry.name, found) { Unclosed(inner) }
                    }
                }
        }
    }

    private fun takeApart(path: String, found: Installed, open: () -> InputStream) {
        val (folder, name) = (APART.matchEntire(path) ?: return).destructured
        val isEnglish = name.equals("en_us$ending", ignoreCase = true)
        if (!isEnglish && !name.equals("$language$ending", ignoreCase = true)) return
        val here = found.apart.getOrPut(folder) { Installed.Apart() }
        (if (isEnglish) here.english else here.own) += lines(text(open()), HashMap(), HashMap()).orEmpty()
    }

    /** What the game calls a page, by where its file lies. Until 1.12 it asks for every file in small letters. */
    fun page(file: String): String? = Pages.below(file)?.let(::asked)

    private fun asked(path: String) = if (of.isOld) path.lowercase() else path

    private fun addPage(file: String, found: Installed, open: () -> InputStream) {
        val path = asked(file)
        found.pages += path
        when {
            Pages.isEnglish(path) -> found.originals[path] = text(open())
            path.endsWith(".json") && Pages.original(path, language) != null -> found.translated[path] = text(open())
        }
    }

    private fun text(from: InputStream) = String(from.use { read(it, MOST_FILE) }, Charsets.UTF_8)

    /** Null when the game cannot read the file either. */
    private fun lines(file: String, blanks: MutableMap<String, Lang.Blanks>, rich: MutableMap<String, Any?>): Map<String, String>? {
        if (of.isOld) return Lang.read(file, blanks)
        val lines = HashMap<String, String>()
        val values = try {
            Json.readLenient(file) as? Map<*, *>
        } catch (broken: JsonError) {
            null
        }
        for ((key, value) in values ?: return null) {
            if (key !is String) continue
            Rich.lines(key, value, lines)
            if (value is List<*> || value is Map<*, *>) rich[key] = value
        }
        return lines
    }

    /**
     * The translations in a file that the game cannot read. Mostly there is a comma too few, and each line for itself is
     * as its author wrote it. Where the letters are broken too, nothing of the language is left in it.
     */
    private fun whole(file: String): Map<String, String> {
        val lines = HashMap<String, String>()
        for (line in file.lineSequence()) {
            val entry = line.trim().removeSuffix(",")
            if (!entry.startsWith('"')) continue
            val values = try {
                Json.readLenient("{$entry}") as Map<*, *>
            } catch (broken: JsonError) {
                continue
            }
            for ((key, value) in values) if (key is String && value is String && Join.isIn(language, value)) lines[key] = value
        }
        return lines
    }

    /** What is in a language file that the game has open. */
    fun keys(file: InputStream?): Set<String> = file?.let { lines(text(it), HashMap(), HashMap())?.keys }.orEmpty()

    /** One file inside a stream of many. */
    private class Unclosed(private val from: InputStream) : InputStream() {
        override fun read() = from.read()
        override fun read(buffer: ByteArray, offset: Int, length: Int) = from.read(buffer, offset, length)
        override fun close() {}
    }

    private companion object {
        /** Each a resource pack itself: of the script mods, of PackMenu's title screen, and of the classes in DawnCraft. */
        val PACKS = listOf("kubejs", "kubegroovy", "packmenu/resources", "config/dcclasses")
        /** Where Open Loader, Paxi and Global Packs have the resource packs of a modpack. */
        val LOADED_FROM = listOf(
            "config/openloader/resources", "config/openloader/packs", "config/paxi/resourcepacks", "global_packs/required_resources",
        )

        /** And those with its data packs, for every world. */
        val DATA_FROM = listOf(
            "config/openloader/data", "config/paxi/datapacks", "openloader/data", "paxi/datapacks", "global_packs/required_data", "datapacks",
        )

        /** Where a modpack has files that only this mod or that one knows. */
        val LOOSE = listOf(
            "config", "kubejs", "kubegroovy", "scripts", "patchouli_books", "datapacks", "openloader", "paxi", "global_packs", "resources", "oresources",
        )

        /** Nearly all files of a modpack's resource pack are in these. */
        val WITHOUT_TEXTS = setOf("textures", "models", "blockstates", "sounds")
        val LANGUAGE_FILE = Regex("/assets/[^/]+/lang/[^/]+")
        val NESTED = listOf("META-INF/jars/", "META-INF/jarjar/")
        val APART = Regex("((?:data|config)/[^/]+/lang)/([^/]+)")
        val DATA = Regex("(?:kubejs|kubegroovy|(?:${DATA_FROM.joinToString("|")})/[^/]+)/(data/.+)")
        val MOD_ID = Regex("""(?m)^\s*modId\s*=\s*["']([a-z0-9_.-]+)["']""")
    }
}

internal const val GAME = "minecraft"

/** Another one when a file has changed, or has gone while we look. */
internal fun stamp(file: Path): String = try {
    "${Files.size(file)} ${Files.getLastModifiedTime(file).toMillis()}"
} catch (gone: IOException) {
    "gone"
}
