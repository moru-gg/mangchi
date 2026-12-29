package gg.moru.mangchi.ui;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

/**
 * Our classes that are made of the game's own, for the way this game draws: a package of them for each version, with
 * Mojang's names in them. Nothing can load them as they are: on ModLauncher ours lie below the game's and cannot name
 * its classes, and every loader runs the game under other names. They get those of this game, and are then defined
 * among its classes.
 */
final class GameSide {
    private static final String OURS = "gg/moru/mangchi/ui/game/";

    /** Those that are among the game's classes already. */
    private static final Map<String, Class<?>> DEFINED = new HashMap<>();

    private GameSide() {}

    /**
     * One class, and before it those of ours that it names: the game would not find them. One that is there already stays.
     *
     * @param type which of ours
     * @param version which of {@link #versions}
     * @param names which names this game runs under: 0 for Mojang's own, 1 for Forge's, 2 for Fabric's
     */
    static Class<?> define(String type, String version, int names, ClassLoader game)
            throws ReflectiveOperationException, IOException {
        Class<?> known = DEFINED.get(type);
        if (known != null) {
            return known;
        }
        Set<String> others = new HashSet<>();
        byte[] named = named(type, version, names, others);
        for (String other : others) {
            define(other, version, names, game);
        }
        String screen = screen(version);
        Class<?> defined = define(named, Class.forName(table(version, names).getOrDefault(screen, screen).replace('/', '.'), false, game));
        DEFINED.put(type, defined);
        return defined;
    }

    /** @param others gets those of ours that it names */
    static byte[] named(String type, String version, int names, Set<String> others) throws IOException {
        Map<String, String> table = table(version, names);
        String screen = screen(version);
        screen = table.getOrDefault(screen, screen);
        ClassWriter writer = new ClassWriter(0);
        try (InputStream file = open(version, type)) {
            Names renamed = new Names(table, folder(version), screen.substring(0, screen.lastIndexOf('/') + 1) + "Mangchi", others);
            new ClassReader(file).accept(new ClassRemapper(writer, renamed), 0);
        }
        others.remove(type);
        return writer.toByteArray();
    }

    /** What every screen of the game is, in its own words. */
    private static String screen(String version) throws IOException {
        try (InputStream file = open(version, "GameScreen")) {
            return new ClassReader(file).getSuperName();
        }
    }

    /** Those there is a folder for. */
    static List<String> versions() throws IOException {
        try (BufferedReader lines = new BufferedReader(new InputStreamReader(open("versions"), StandardCharsets.UTF_8))) {
            return lines.lines().collect(Collectors.toList());
        }
    }

    private static InputStream open(String version, String type) throws IOException {
        return open(folder(version) + type + ".class");
    }

    private static String folder(String version) {
        return "v" + version.replace('.', '_') + "/";
    }

    private static InputStream open(String file) throws IOException {
        InputStream stream = GameSide.class.getResourceAsStream("game/" + file);
        if (stream == null) {
            throw new IOException("the jar has no " + file);
        }
        return stream;
    }

    /** What the game's classes and their members are called, and our own methods that stand for one of theirs. */
    static Map<String, String> table(String version, int names) throws IOException {
        Map<String, String> table = new HashMap<>();
        if (names == 0) {
            return table;
        }
        try (BufferedReader lines = new BufferedReader(
                new InputStreamReader(open(version + "/names"), StandardCharsets.UTF_8))) {
            for (String line; (line = lines.readLine()) != null; ) {
                String[] words = line.split(" ");
                table.put(words[0], words[names]);
            }
        }
        return table;
    }

    /** In the same package as {@code beside}, by its class loader. */
    private static Class<?> define(byte[] type, Class<?> beside) throws ReflectiveOperationException {
        Method lookup;
        try {
            lookup = MethodHandles.class.getMethod("privateLookupIn", Class.class, MethodHandles.Lookup.class);
        } catch (NoSuchMethodException java8) {
            Method define = ClassLoader.class.getDeclaredMethod("defineClass", String.class, byte[].class, int.class, int.class);
            define.setAccessible(true);
            return (Class<?>) define.invoke(beside.getClassLoader(), null, type, 0, type.length);
        }
        Method module = Class.class.getMethod("getModule");
        Object ours = module.invoke(GameSide.class);
        ours.getClass().getMethod("addReads", ours.getClass()).invoke(ours, module.invoke(beside));
        Object there = lookup.invoke(null, beside, MethodHandles.lookup());
        return (Class<?>) MethodHandles.Lookup.class.getMethod("defineClass", byte[].class).invoke(there, (Object) type);
    }

    private static final class Names extends Remapper {
        private final Map<String, String> table;
        private final String version;
        private final String folder;
        /** Gets those of ours that came by. */
        private final Set<String> ours;

        @SuppressWarnings("deprecation")
        Names(Map<String, String> table, String version, String folder, Set<String> ours) {
            this.table = table;
            this.version = OURS + version;
            this.folder = folder;
            this.ours = ours;
        }

        @Override
        public String map(String type) {
            if (!type.startsWith(OURS)) {
                return table.getOrDefault(type, type);
            }
            String name = type.substring(type.lastIndexOf('/') + 1);
            ours.add(name);
            return folder + name;
        }

        @Override
        public String mapMethodName(String owner, String name, String desc) {
            return member(owner + "." + name + desc, name);
        }

        @Override
        public String mapFieldName(String owner, String name, String desc) {
            return member(owner + "." + name + ":" + desc, name);
        }

        /** The table is made before each version gets a package of its own, and has ours without it. */
        private String member(String listed, String name) {
            return table.getOrDefault(listed.replace(version, OURS), name);
        }
    }
}
