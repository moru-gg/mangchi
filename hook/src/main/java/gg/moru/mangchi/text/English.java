package gg.moru.mangchi.text;

import gg.moru.mangchi.core.Log;
import java.util.function.Function;

/** English beside the language that is on, for whoever shows it too. It is read only while somebody wants it. */
public final class English {
    private static volatile Log log;
    private static volatile boolean isWanted;

    /** Null while nobody wants it, and until it is read. */
    private static volatile Function<String, ?> rows;

    private English() {}

    public static void want(boolean isWanted, Log log) {
        English.log = log;
        if (isWanted != English.isWanted) {
            English.isWanted = isWanted;
            readAgain();
        }
    }

    /** Somebody wants it now, or its files have changed. That takes longer than a frame. */
    @SuppressWarnings("unchecked")
    static void readAgain() {
        if (!isWanted) {
            rows = null;
            return;
        }
        GameLanguage.beside(() -> {
            try {
                Object language = Original.prepare();
                if (isWanted && language != null) {
                    rows = (Function<String, ?>) language;
                    GameLanguage.useAgain();
                }
            } catch (RuntimeException problem) {
                log.warn("there is no English to show", problem);
            }
        });
    }

    static Function<String, ?> rows() {
        return rows;
    }

    /** Null for a key it does not have, and while it is not here. */
    public static String text(String key) {
        Function<String, ?> english = rows;
        return english == null ? null : (String) english.apply(key);
    }
}
