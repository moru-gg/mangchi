package gg.moru.mangchi.hook;

import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Loader;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * What the game's classes and their members are called where it runs. That is another name in most versions, and under
 * each loader. We have a name of our own for each place we get in at, {@code screen.draw}, and a table for each version
 * of the game: {@code hook/places.py} writes it out of {@code hook/places}.
 */
public final class Names {
    /** Which names a game runs under: those of its maker, as only tests do before 1.20.5. */
    public static final int MOJANG = 0;
    /** Forge's own until 1.20.4, and Mojang's since. */
    public static final int FORGE = 1;
    public static final int FABRIC = 2;

    private static volatile Map<String, String> names = Collections.emptyMap();
    private static volatile int kind;

    private Names() {}

    /** From now on all names are those of {@code game}. */
    public static void of(Game game) {
        boolean isFabric = game.getLoader() == Loader.FABRIC || game.getLoader() == Loader.QUILT;
        of(game.like(lines("versions")), isFabric ? FABRIC : FORGE);
    }

    /** @param version one there is a table for */
    public static void of(String version, int kind) {
        Map<String, String> table = new HashMap<>();
        for (String line : lines(version)) {
            String[] words = line.split(" ");
            if (!words[kind + 1].equals("-")) {
                table.put(words[0], words[kind + 1]);
            }
        }
        names = table;
        Names.kind = kind;
    }

    private static List<String> lines(String table) {
        InputStream file = Names.class.getResourceAsStream("/gg/moru/mangchi/names/" + table);
        if (file == null) {
            throw new IllegalStateException("the jar has no names of " + table);
        }
        try (BufferedReader lines = new BufferedReader(new InputStreamReader(file, StandardCharsets.UTF_8))) {
            return lines.lines().collect(Collectors.toList());
        } catch (IOException damaged) {
            throw new IllegalStateException(damaged);
        }
    }

    public static int kind() {
        return kind;
    }

    /** Null where this game has no such place. A class is written with slashes. */
    public static String get(String place) {
        return names.get(place);
    }

    /** Those of these places that this game has. */
    public static List<String> all(String... places) {
        return Arrays.stream(places).map(Names::get).filter(Objects::nonNull).collect(Collectors.toList());
    }

    /** Whether something found by reflection is this place: a member by its name, a class by its own. */
    public static boolean is(String place, String name) {
        String known = names.get(place);
        return known != null && (place.indexOf('.') < 0 ? known.replace('/', '.') : known).equals(name);
    }

    /** @param game any object of the game's */
    public static Class<?> type(String place, Object game) throws ClassNotFoundException {
        return type(place, game.getClass());
    }

    /** @param game any class of the game's */
    public static Class<?> type(String place, Class<?> game) throws ClassNotFoundException {
        String known = names.get(place);
        if (known == null) {
            throw new ClassNotFoundException("this game has no " + place);
        }
        return Class.forName(known.replace('/', '.'), false, game.getClassLoader());
    }
}
