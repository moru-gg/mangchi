package gg.moru.mangchi.language;

import gg.moru.mangchi.core.Supply;
import gg.moru.mangchi.hook.Names;
import java.lang.reflect.Field;
import java.util.function.Consumer;

/** The language the game is in. Called by the game's own classes. */
public final class ChosenLanguage {
    private static volatile Supply supply;
    private static volatile Consumer<Object> beforeReading = options -> {};
    private static volatile Object options;

    private ChosenLanguage() {}

    /** For who has something to put among the options before the game looks for it in the file. */
    public static void beforeReading(Consumer<Object> options) {
        beforeReading = options;
    }

    public static void decide(Supply translations) {
        supply = translations;
    }

    /** The options are about to be read. */
    public static void reading(Object options) {
        beforeReading.accept(options);
        ChosenLanguage.options = options;
    }

    /** They are read, and nobody has asked for the language yet. */
    public static void read() {
        Object options = ChosenLanguage.options;
        ChosenLanguage.options = null;
        if (options == null) {
            // Forge reads them by a method in a method, and the inner one has told already.
            return;
        }
        try {
            for (Field field : options.getClass().getFields()) {
                if (Names.is("options.language", field.getName()) && field.getType() == String.class) {
                    field.set(options, supply.settle((String) field.get(options)));
                }
            }
        } catch (Throwable problem) {
            supply.getLog().warn("the game stays in its language", problem);
        }
    }

    public static void chosen(String language) {
        try {
            supply.remember(language);
        } catch (Throwable problem) {
            supply.getLog().warn("no translations into " + language, problem);
        }
    }
}
