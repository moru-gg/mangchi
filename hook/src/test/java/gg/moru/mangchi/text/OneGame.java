package gg.moru.mangchi.text;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.core.About;
import gg.moru.mangchi.core.Edit;
import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Loader;
import gg.moru.mangchi.core.Pack;
import gg.moru.mangchi.core.Supply;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/** A game that reads its language as the real one does, out of files that a test writes. */
final class OneGame {
    private static final String LANGUAGE = "net.minecraft.client.resources.language";
    private static final String RESOURCES = "net.minecraft.server.packs.resources";

    final Game about;
    final Supply translations;
    private final StandIn classes;

    /** @param settings what else is in the settings, as {@code "on": ["translator"]} */
    OneGame(Path folder, String settings) throws Exception {
        write(folder.resolve("mangchi/settings.json"), "{\"format\": 1, " + settings + "}");
        about = new Game(Loader.FORGE, "1.20.1", folder, StandIn.LOG);
        translations = supply();
        translations.remember("ko_kr");
        classes = new StandIn(TextInCode.start(about, Collections::emptyMap), "java.util", "net.minecraft.client", LANGUAGE, "net.minecraft.locale", "net.minecraft.resources",
                RESOURCES);
        classes.add("net.minecraft.client.Minecraft implements java.util.concurrent.Executor", "public static Minecraft only;"
                + " private final Thread thread = Thread.currentThread(); private final Queue<Runnable> tasks = new java.util.concurrent.ConcurrentLinkedQueue<>();"
                + " public void execute(Runnable task) { if (Thread.currentThread() == thread) task.run(); else tasks.add(task); }"
                + " public void frame() { for (Runnable task = tasks.poll(); task != null; task = tasks.poll()) task.run(); }");
        classes.add("net.minecraft.resources.ResourceLocation", "public final String file; private ResourceLocation(String namespace, String path) { file = namespace + ':' + path; }");
        classes.add(RESOURCES + ".Resource", "private final String text; Resource(String text) { this.text = text; }"
                + " public java.io.InputStream open() { return new java.io.ByteArrayInputStream(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }");
        classes.addInterface(RESOURCES + ".ResourceManager",
                "Set<String> getNamespaces(); List<Resource> getResourceStack(ResourceLocation place); Map<String, String> read(String namespace, String language);");
        classes.add(RESOURCES + ".Packs implements ResourceManager", "public static final Packs ONLY = new Packs(); public int times;"
                + " public final Map<String, Map<String, String>> files = new TreeMap<>();"
                + " public static Set<String> namesOfOurs = Collections.emptySet();"
                + " public static java.util.function.Function<String, Map<String, String>> ours = file -> Collections.emptyMap();"
                + " public void put(String namespace, String language, String key, String text) { files.computeIfAbsent(namespace + ':' + language, any -> new HashMap<>()).put(key, text); }"
                + " public Set<String> getNamespaces() { Set<String> all = new LinkedHashSet<>(); for (String file : files.keySet()) all.add(file.split(\":\")[0]); all.addAll(namesOfOurs); return all; }"
                + " public List<Resource> getResourceStack(ResourceLocation place) {"
                + "  Map<String, String> rows = files.get(place.file.replace(\"lang/\", \"\").replace(\".json\", \"\")); if (rows == null) return Collections.emptyList();"
                + "  StringJoiner all = new StringJoiner(\", \", \"{\", \"}\"); rows.forEach((key, text) -> all.add('\"' + key + \"\\\": \\\"\" + text + '\"'));"
                + "  return Collections.singletonList(new Resource(all.toString())); }"
                + " public Map<String, String> read(String namespace, String language) { times++;"
                + "  Map<String, String> all = new HashMap<>(files.getOrDefault(namespace + ':' + language, Collections.emptyMap()));"
                + "  all.putAll(ours.apply(\"assets/\" + namespace + \"/lang/\" + language + \".json\")); return all; }");
        classes.add("net.minecraft.locale.Language", "public static final Language DEFAULT_INSTANCE = new Language();"
                + " private static Language on; public static Language getInstance() { return on; }"
                + " public static void inject(Language language) { on = language; }"
                + " public String getOrDefault(String key) { return getOrDefault(key, key); }"
                + " public String getOrDefault(String key, String otherwise) { return otherwise; }");
        // NeoForge has rows here that are made of parts.
        classes.add(LANGUAGE + ".ClientLanguage extends Language", "private final Map<String, String> rows; private final boolean isRightToLeft; private final Map<String, Object> parts;"
                + " public String mixedIn;"
                + " private ClientLanguage(Map<String, String> rows, boolean isRightToLeft, Map<String, Object> parts) {"
                + "  this.rows = rows; this.isRightToLeft = isRightToLeft; this.parts = parts; }"
                + " public static ClientLanguage loadFrom(ResourceManager packs, List<String> languages, boolean isRightToLeft) {"
                + "  Map<String, String> rows = new HashMap<>(); Map<String, Object> parts = new HashMap<>();"
                + "  for (String language : languages) for (String namespace : packs.getNamespaces()) packs.read(namespace, language).forEach((key, text) -> {"
                + "   rows.put(new String(key), new String(text.replaceAll(\"%(\\\\d+\\\\$)?[\\\\d.]*[df]\", \"%$1s\"))); if (key.startsWith(\"rich.\")) parts.put(key, new StringBuilder(text)); });"
                + "  return new ClientLanguage(rows, isRightToLeft, parts); }"
                + " public String getOrDefault(String key, String otherwise) { return rows.getOrDefault(key, otherwise); }"
                + " public Object part(String key) { return parts.get(key); }"
                + " public Map<String, String> rows() { return rows; }");
        // What a mod puts around it.
        classes.add(LANGUAGE + ".Levels extends Language", "private final Language inner; public Levels(Language inner) { this.inner = inner; }"
                + " public String getOrDefault(String key, String otherwise) { return key.startsWith(\"level.\") ? key.substring(6) : inner.getOrDefault(key, otherwise); }");
        classes.add(LANGUAGE + ".I18n", "private static Language language; static void setLanguage(Language to) { language = to; } public static Language on() { return language; }"
                + " public static String get(String key) { return language.getOrDefault(key); }");
        classes.add(LANGUAGE + ".LanguageManager", "public static final LanguageManager ONLY = new LanguageManager(); public String code = \"ko_kr\";"
                + " public void onResourceManagerReload(ResourceManager packs) { ClientLanguage read = ClientLanguage.loadFrom(packs, Arrays.asList(\"en_us\", code), false);"
                + "  I18n.setLanguage(read); Language.inject(read); }");
        run("Minecraft.only = new Minecraft(); return null;");
    }

    private Supply supply() {
        // Nobody answers there.
        return new Supply(about, "http://127.0.0.1:1/", 100);
    }

    static void write(Path file, String text) throws IOException {
        Files.createDirectories(file.getParent());
        Files.write(file, text.getBytes(StandardCharsets.UTF_8));
    }

    /** As a file of edits has it. */
    static String edit(String key, String source, String text) {
        return "{\"key\": \"" + key + "\", \"mod\": \"create\", \"source\": \"" + source + "\", \"text\": \"" + text + "\", \"at\": 1}";
    }

    static String edits(String... edits) {
        return "{\"format\": 1, \"language\": \"ko_kr\", \"edits\": [" + String.join(", ", edits) + "]}";
    }

    String run(String code) {
        return classes.run(code);
    }

    /** Puts a row into a file. */
    void file(String namespace, String language, String key, String text) {
        run("Packs.ONLY.put(\"" + namespace + "\", \"" + language + "\", \"" + key + "\", \"" + text + "\"); return null;");
    }

    /** Puts our pack over the others. The game asks only once what it may have files for, and here that was before it came. */
    void withOurs() throws Exception {
        until(() -> translations.getPack() != null);
        Class<?> packs = classes.loadClass(RESOURCES + ".Packs");
        packs.getField("namesOfOurs").set(null, supply().getNamespaces());
        packs.getField("ours").set(null, (Function<String, Map<String, String>>) file -> {
            Pack pack = translations.getPack();
            return pack.has(file) ? pack.lines(file) : Collections.emptyMap();
        });
    }

    /** The game reads its languages, as at its start. */
    void read() {
        run("LanguageManager.ONLY.onResourceManagerReload(Packs.ONLY); return null;");
    }

    /** What stands there for a key, whichever way the game asks for it. */
    String says(String key) {
        String text = run("return Language.getInstance().getOrDefault(\"" + key + "\");");
        String other = run("return I18n.get(\"" + key + "\");");
        return text.equals(other) ? text : text + " and " + other;
    }

    /** Somebody writes this for it. */
    void put(String key, String source, String before, String text) {
        translations.getTranslator().getEdits().put(Collections.singletonList(new Edit(key, "create", source, before, text, System.currentTimeMillis())));
    }

    /** Goes on until something is so that happens beside the game. */
    void until(BooleanSupplier isSo) throws InterruptedException {
        long end = System.nanoTime() + 10_000_000_000L;
        while (!isSo.getAsBoolean()) {
            if (System.nanoTime() > end) {
                throw new AssertionError("nothing happens");
            }
            Thread.sleep(2);
            run("Minecraft.only.frame(); return null;");
        }
    }

    /** All work until the game ends, and write into the folder that goes away now. */
    void close() throws InterruptedException {
        for (Thread thread : Thread.getAllStackTraces().keySet()) {
            if (thread.getName().equals(About.ID)) {
                thread.interrupt();
                thread.join(10_000);
            } else if (thread.getName().equals(About.ID + " edits")) {
                // It may be writing yet, and the folder goes with the test.
                thread.join(10_000);
            }
        }
    }
}
