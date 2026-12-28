package gg.moru.mangchi.places;

import gg.moru.mangchi.Start;
import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Loader;
import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.core.Supply;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Rewriting;
import gg.moru.mangchi.text.TextInCode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Runs everything that changes the game's classes over the real ones, under the names a loader runs them by, and has
 * Java verify what comes out. That is what a start of the game would tell, in a second and without a screen.
 *
 * <pre>Places &lt;version&gt; &lt;loader&gt; &lt;table of places&gt; &lt;names&gt; &lt;the game&gt; [loaders=&lt;folder&gt;] [mods=&lt;folder&gt;] [texts=yes]</pre>
 *
 * {@code names} is what {@code places.py} writes for the loader, and the game is its jar, or a folder with classes that
 * have their names already. {@code loaders} is the folder a launcher keeps libraries in: where Forge and NeoForge have
 * put classes of the game that they have changed, those are taken, and their own. {@code mods} are jars to look for our places in mods
 * in, and with {@code texts} all of their classes are changed that have a text in them.
 */
public final class Places {
    /** What a problem is about: in our own words, or in Java's. */
    private static final Pattern ABOUT = Pattern.compile("could not change ([^:\\s]+):|Location:\\s+([^.\\s]+)\\.|in class file ([^\\s]+)");

    private Places() {}

    public static void main(String[] words) throws IOException, ReflectiveOperationException {
        String version = words[0];
        Loader loader = Loader.valueOf(words[1]);
        Map<String, String> more = Arrays.stream(words).skip(5)
                .collect(Collectors.toMap(word -> word.substring(0, word.indexOf('=')), word -> word.substring(word.indexOf('=') + 1)));
        String which = version + " " + loader.name().toLowerCase();
        Map<String, List<Path>> all = new TreeMap<>();
        if (more.containsKey("kept")) {
            all.put(which + ", its own classes", Collections.singletonList(Paths.get(more.get("kept"))));
        } else if (more.containsKey("loaders")) {
            changedBy(loader, version, Paths.get(more.get("loaders"))).forEach((its, jars) -> all.put(which + " " + its, jars));
        }
        if (all.isEmpty()) {
            all.put(which, Collections.emptyList());
        }
        boolean isRight = true;
        for (Map.Entry<String, List<Path>> one : all.entrySet()) {
            isRight &= isRight(one.getKey(), one.getValue(), version, loader, words, more);
        }
        System.exit(isRight ? 0 : 1);
    }

    /** @param over the game's classes as this version of the loader has them */
    private static boolean isRight(String which, List<Path> over, String version, Loader loader, String[] words, Map<String, String> more)
            throws IOException, ReflectiveOperationException {
        List<String> problems = new ArrayList<>();
        Path nowhere = Files.createTempDirectory("mangchi-places");
        Game game = new Game(loader, version, nowhere, log(problems));
        Names.of(game);
        List<ClassRewriter> rewriters = Start.all(game, new Supply(game));
        boolean hasTexts = more.containsKey("texts");
        Rewriting rewriting = new Rewriting(rewriters, type -> hasTexts && !isGame(type) ? "mod" : null, log(problems));

        Predicate<String> isOfMod = type -> rewriters.stream().anyMatch(one -> !(one instanceof TextInCode) && one.wants(type, null));
        Map<String, String> places = classes(Paths.get(words[2]));
        Map<String, Set<String>> wrong = new TreeMap<>();
        Set<String> missing = new TreeSet<>();
        int changed = 0;
        List<String> unknown = new ArrayList<>();
        try (GameClasses all = new GameClasses(Paths.get(words[4]), Paths.get(words[3]), over, rewriting)) {
            Collection<String> types = new TreeSet<>(places.keySet());
            types.removeIf(type -> !all.has(type));
            if (more.containsKey("mods")) {
                types.addAll(all.addMods(Paths.get(more.get("mods")), hasTexts ? type -> !isGame(type) : isOfMod));
            }
            if (more.containsKey("loaders")) {
                all.add(libraries(Paths.get(words[4]).resolveSibling(version + ".json"), Paths.get(more.get("loaders"))), type -> false);
            }
            places.forEach((type, place) -> {
                if (!isGame(type) && !all.has(type)) {
                    missing.add(place);
                }
            });
            if (hasTexts) {
                all.lookAbove(types);
            }
            GameClasses unchanged = all.unchanged();
            for (String type : types) {
                problems.clear();
                String refused = refused(type, all);
                if (refused != null && refused(type, unchanged) != null) {
                    // Without the game's libraries Java can't tell, whether we are in it or not.
                    unknown.add(places.getOrDefault(type, type) + " (" + shown(refused) + ")");
                } else if (refused != null) {
                    problems.add(refused);
                }
                problems.addAll(all.wrongCalls(type));
                changed += all.isChanged(type) ? 1 : 0;
                for (String problem : problems) {
                    String about = about(problem, type);
                    wrong.computeIfAbsent(places.getOrDefault(about, about), place -> new TreeSet<>()).add(shown(problem));
                }
            }
            for (String problem : OurScreens.wrong(game, all)) {
                wrong.computeIfAbsent("our screens", place -> new TreeSet<>()).add(shown(problem));
            }
        } finally {
            Files.deleteIfExists(nowhere);
        }
        System.out.println(which + ": " + changed + " classes changed, " + (wrong.isEmpty() ? "all of them right" : wrong.size() + " places wrong"));
        wrong.forEach((place, all) -> all.forEach(one -> System.out.println("    " + place + ": " + one)));
        if (!unknown.isEmpty()) {
            System.out.println("    " + unknown.size() + " can't be told without libraries of the game, like " + unknown.get(0));
        }
        if (more.containsKey("mods") && !missing.isEmpty()) {
            // Right for a mod that isn't among them, and wrong for one that has this class somewhere else.
            System.out.println("    not in these mods: " + String.join(", ", missing));
        }
        return wrong.isEmpty() && changed > 0;
    }

    /** Why Java doesn't take a class; null when it does. */
    private static String refused(String type, ClassLoader from) {
        try {
            // Asking for its methods has Java link a class, which is when it is verified.
            Class.forName(type.replace('/', '.'), false, from).getDeclaredMethods();
            return null;
        } catch (ClassNotFoundException | LinkageError problem) {
            return String.valueOf(problem);
        }
    }

    private static Log log(List<String> problems) {
        return new Log() {
            @Override
            public void info(String message) {
                if (message.contains(" is not as it was")) {
                    problems.add(message);
                }
            }

            @Override
            public void warn(String message, Throwable cause) {
                problems.add(message + ": " + cause);
            }
        };
    }

    private static boolean isGame(String type) {
        return type.startsWith("net/minecraft/") || type.startsWith("com/mojang/");
    }

    /** Java links the classes above one with it, so a problem need not be that of the class that was asked for. */
    private static String about(String problem, String otherwise) {
        Matcher about = ABOUT.matcher(problem);
        while (about.find()) {
            for (int i = 1; i <= about.groupCount(); i++) {
                if (about.group(i) != null) {
                    return about.group(i);
                }
            }
        }
        return otherwise;
    }

    /** On one line, and without the bytecode. */
    private static String shown(String problem) {
        int code = problem.indexOf("Bytecode:");
        return problem.substring(0, code < 0 ? problem.length() : code).trim().replaceAll("\\s*\n\\s*", " | ");
    }

    /** The places that are classes, by what they are called here. */
    private static Map<String, String> classes(Path table) throws IOException {
        Map<String, String> classes = new TreeMap<>();
        for (String line : Files.readAllLines(table)) {
            String place = line.substring(0, line.indexOf(' '));
            String name = place.contains(".") ? null : Names.get(place);
            if (name != null) {
                classes.put(name, place);
            }
        }
        return classes;
    }

    /** Those the game comes with, as far as the launcher has them. Without them Java can't tell of every class if it is right. */
    private static List<Path> libraries(Path about, Path folder) throws IOException {
        List<Path> found = new ArrayList<>();
        Matcher path = Pattern.compile("\"path\": *\"([^\"]+\\.jar)\"").matcher(new String(Files.readAllBytes(about), StandardCharsets.UTF_8));
        while (path.find()) {
            Path jar = folder.resolve(path.group(1));
            if (Files.exists(jar) && !found.contains(jar)) {
                found.add(jar);
            }
        }
        return found;
    }

    /** For every version of the loader that is there, by its number. */
    private static Map<String, List<Path>> changedBy(Loader loader, String version, Path libraries) throws IOException {
        Map<String, List<Path>> found = new TreeMap<>();
        // NeoForge counts 21.1.268 for 1.21.1, and 26.1.2.130 for 26.1.2.
        String number = version.startsWith("1.") ? version.substring(2) : version;
        String[] folders = loader == Loader.FORGE ? new String[] {"net/minecraftforge/forge/" + version + "-"}
                : loader == Loader.NEOFORGE ? new String[] {"net/neoforged/neoforge/" + number + ".", "net/neoforged/minecraft-client-patched/" + number + "."}
                : new String[0];
        for (String folder : folders) {
            Path place = libraries.resolve(folder);
            String start = place.getFileName().toString();
            if (!Files.isDirectory(place.getParent())) {
                continue;
            }
            try (Stream<Path> versions = Files.walk(place.getParent(), 2)) {
                versions.filter(file -> file.getParent().getFileName().toString().startsWith(start)
                        && file.getFileName().toString().matches(".*-(client|universal)(-patched-.*)?\\.jar")).sorted().forEach(file -> {
                    String its = file.getParent().getFileName().toString();
                    found.computeIfAbsent(loader == Loader.FORGE ? its.substring(start.length()) : its, unknown -> new ArrayList<>()).add(file);
                });
            }
        }
        return found;
    }
}
