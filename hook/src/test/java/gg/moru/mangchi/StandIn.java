package gg.moru.mangchi;

import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.core.Pack;
import gg.moru.mangchi.core.SourceHash;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Rewriting;
import gg.moru.mangchi.text.GameLanguage;
import gg.moru.mangchi.text.Marks;
import gg.moru.mangchi.text.Sources;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Classes with the names and shapes of a mod's own and nothing more, loaded as in a game with us in it. */
public final class StandIn extends ClassLoader {
    private static final List<String> WARNINGS = new CopyOnWriteArrayList<>();
    public static final Log LOG = new Log() {
        @Override
        public void info(String message) {}

        @Override
        public void warn(String message, Throwable cause) {
            WARNINGS.add(message + " (" + cause + ")");
        }
    };

    static {
        likeMojang("1.20.1");
    }

    /** Classes by Mojang's names with members by Forge's, as in the game until 1.20.4. */
    public static void likeForge() {
        likeForge("1.20.1");
    }

    public static void likeForge(String version) {
        Names.of(version, Names.FORGE);
    }

    /** The classes the tests make are called as Mojang calls them in {@code version}; without a word from them, 1.20.1. */
    public static void likeMojang(String version) {
        Names.of(version, Names.MOJANG);
    }

    private final Rewriting rewriting;
    private final String imports;
    private final Map<String, String> sources = new HashMap<>();
    private final Map<String, byte[]> classes = new HashMap<>();
    private int runs;

    /** What was logged since this was last asked. */
    public static List<String> warnings() {
        List<String> warnings = new ArrayList<>(WARNINGS);
        WARNINGS.clear();
        return warnings;
    }

    /** @param packages those whose classes know each other by their names */
    public StandIn(ClassRewriter rewriter, String... packages) {
        this(Collections.singletonList(rewriter), packages);
    }

    public StandIn(List<ClassRewriter> rewriters, String... packages) {
        super(StandIn.class.getClassLoader());
        rewriting = new Rewriting(rewriters, type -> "mod", LOG);
        StringBuilder all = new StringBuilder();
        for (String known : packages) {
            all.append("import ").append(known).append(".*; ");
        }
        imports = all.toString();
    }

    /** @param type its name, and behind that what it extends */
    public void add(String type, String body) {
        add("class", type, body);
    }

    public void addInterface(String type, String body) {
        add("interface", type, body);
    }

    private void add(String kind, String type, String body) {
        String name = type.split(" ")[0];
        int dot = name.lastIndexOf('.');
        sources.put(name, "package " + name.substring(0, dot) + "; " + imports
                + "public " + kind + " " + type.substring(dot + 1) + " { " + body + " }");
    }

    @SuppressWarnings("unchecked")
    public String run(String code) {
        String name = "run.Code" + runs++;
        add(name + " implements java.util.function.Supplier<Object>", "public Object get() { " + code + " }");
        Sources.compile(17, sources).forEach(classes::putIfAbsent);
        try {
            return String.valueOf(((Supplier<Object>) loadClass(name).getDeclaredConstructor().newInstance()).get());
        } catch (ReflectiveOperationException wrong) {
            throw new AssertionError(wrong);
        }
    }

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
        byte[] type = classes.get(name);
        if (type == null) {
            throw new ClassNotFoundException(name);
        }
        byte[] changed = rewriting.rewrite(name.replace('.', '/'), type);
        return defineClass(name, changed, 0, changed.length);
    }

    /** The name of a file as a class's source has it, where one stroke of Windows' is two. */
    public static String quoted(Path file) {
        return '"' + file.toString().replace("\\", "\\\\") + '"';
    }

    /** Our pack with one file in it. */
    public static Pack pack(String path, String text) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry(path));
            zip.write(text.getBytes(StandardCharsets.UTF_8));
        }
        return new Pack(bytes.toByteArray());
    }

    /** The game goes on in a language that has these for what modpacks have written. */
    public static void speak(String... englishAndKorean) {
        speakAs("shown", englishAndKorean);
        Marks.know(Collections.emptyMap());
    }

    /** The same for the texts in the code of {@code mod}, which somebody has looked for. */
    public static void speakAs(String mod, String... englishAndKorean) {
        Map<String, String> rows = new HashMap<>();
        Map<String, String> english = new HashMap<>();
        for (int i = 0; i < englishAndKorean.length; i += 2) {
            String key = "moru." + mod + "." + SourceHash.hex(englishAndKorean[i]);
            rows.put(key, englishAndKorean[i + 1]);
            english.put(key, englishAndKorean[i]);
        }
        Marks.know(Collections.singletonMap(mod, english));
        GameLanguage.running((Executor) Runnable::run);
        GameLanguage.read(rows);
        GameLanguage.use((Function<String, String>) rows::get);
    }
}
