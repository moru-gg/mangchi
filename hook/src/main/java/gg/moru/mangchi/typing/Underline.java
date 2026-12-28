package gg.moru.mangchi.typing;

import gg.moru.mangchi.hook.Names;
import java.lang.reflect.Method;
import java.util.function.BiFunction;

/** The line under the syllable that is being written, where a field draws its text. */
public final class Underline {
    private static final String LINED = "\u00A7n";
    private static final String PLAIN = "\u00A7r";

    /** The game's own way to have two texts be one, and to have one with a style. Null until they are needed. */
    private static Method join;
    private static Method make;
    private static Object lined;

    private Underline() {}

    /**
     * Until 1.21 a field has its text drawn as {@code format} says.
     *
     * @param text a part of what is in the field
     * @param from where in it that part begins
     */
    public static Object formatted(BiFunction<Object, Object, Object> format, Object text, Object from, Object field) {
        String before = before(field, (String) text, (int) from);
        return with(format.apply(before, from), (String) text, before);
    }

    /** @return {@code text}, without its last letter if that is the one with the line */
    public static String before(Object field, String text, int from) {
        return Known.isLast(field, text, from) ? text.substring(0, text.length() - 1) : text;
    }

    /** @return {@code drawn}, which was made of {@code before}, and the letter that {@code text} has more */
    public static Object with(Object drawn, String text, String before) {
        // The very same: nobody is writing, as nearly always.
        if (before == text) {
            return drawn;
        }
        try {
            if (join == null) {
                Class<?> texts = Names.type("char-sequence", drawn);
                Class<?> style = Names.type("style", drawn);
                make = texts.getMethod(Names.get("char-sequence.of"), String.class, style);
                lined = style.getMethod(Names.get("style.underlined"), Boolean.class).invoke(style.getField(Names.get("style.empty")).get(null), true);
                join = texts.getMethod(Names.get("char-sequence.joined"), texts, texts);
            }
            return join.invoke(null, drawn, make.invoke(null, text.substring(before.length()), lined));
        } catch (ReflectiveOperationException changed) {
            Typing.stop(changed);
            return drawn;
        }
    }

    /** For all of a field, which is drawn as it is, with the game's own signs for how. */
    public static String all(String text) {
        return at(text, Known.at(text, false));
    }

    /** For a part of it, such as one of its lines. */
    public static String part(String text) {
        return at(text, Known.at(text, true));
    }

    private static String at(String text, int at) {
        return at < 0 ? text : text.substring(0, at) + LINED + text.charAt(at) + PLAIN + text.substring(at + 1);
    }
}
