package gg.moru.mangchi.text;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/** For the code in the tests, which is in no package of ours. */
public final class Marks {
    private Marks() {}

    public static boolean has(String string) {
        return Origin.of(string) != null;
    }

    /** @return a string that says {@code text}, which is what somebody has called something */
    public static String own(String text) {
        String own = new String(text);
        new Origin.Own(own);
        return own;
    }

    /** These are the texts in the mods' code, by mod and key. */
    public static void know(Map<String, Map<String, String>> english) {
        Heard.from(() -> english);
    }

    /** The game has a language, and would read these for English. */
    public static void read(Map<String, String> english, Map<String, String> shown) {
        try {
            MethodHandle reading = MethodHandles.lookup()
                    .findStatic(Marks.class, "read", MethodType.methodType(Object.class, Map.class, Object[].class)).bindTo(english);
            LanguageFiles.load(reading, new Object[] {null, Arrays.asList("en_us", "ko_kr"), false});
        } catch (ReflectiveOperationException wrong) {
            throw new AssertionError(wrong);
        }
        GameLanguage.use((Function<String, String>) shown::get);
    }

    private static Object read(Map<String, String> rows, Object[] files) {
        return GameLanguage.read(new HashMap<>(rows));
    }
}
