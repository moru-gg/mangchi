package gg.moru.mangchi.text;

import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.core.NameStyle;
import gg.moru.mangchi.core.TwoNames;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.screen.Entrance;
import java.lang.invoke.CallSite;
import java.lang.invoke.ConstantCallSite;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The English names of things beside the others, or that of an item below it, for who looks things up in a wiki. Only
 * what is drawn has both: what a mod sorts, searches or saves by says what it did.
 */
public final class EnglishNames {
    /** What is added to the number of a language where there is no room for two names, and what for a line that is kept. */
    private static final int NARROW = 1;
    private static final int KEPT = 2;

    private static volatile NameStyle style = NameStyle.ALONE;
    private static volatile Log log;
    private static volatile Components components;
    private static volatile boolean isBroken;

    /** The rows that are names, each as a string of its own, by their keys. */
    private static final Map<String, String> ROWS = new ConcurrentHashMap<>();

    /** Who draws or lays out a screen at the moment; null between two. */
    private static volatile Thread screen;
    /** How many tooltips that one is in, and whether it only makes the lines for one. */
    private static int tips;
    /** In how many screens that are being laid out we are, one inside of the other, while none is drawn. */
    private static int layouts;
    private static boolean isKeeping;

    private EnglishNames() {}

    /** Seen as soon as {@link English} is here. */
    public static void show(NameStyle style, Log log) {
        EnglishNames.log = log;
        components = null;
        isBroken = false;
        if (style == EnglishNames.style) {
            return;
        }
        EnglishNames.style = style;
        ROWS.clear();
        screen = null;
        if (style == NameStyle.BESIDE) {
            // Whatever has taken its row already has to take it again.
            GameLanguage.readAgain();
        }
    }

    /** English, for who has a line of its own for it; null while nobody wants that. */
    public static Function<String, ?> english() {
        return style == NameStyle.BELOW && !isBroken ? English.rows() : null;
    }

    /** What the name with this key says with the English one beside it; null where that is nothing else. */
    static String beside(String key, String name) {
        String english = style == NameStyle.BESIDE ? English.text(key) : null;
        if (english == null || english.equals(key) || spot() == NARROW) {
            return null;
        }
        return Original.isShown() ? english : TwoNames.of(english, name);
    }

    /** 0 where there is room for two names, as on all that is no screen. */
    static int spot() {
        return screen != null && screen == Thread.currentThread() && tips == 0 ? NARROW : 0;
    }

    // Called by the game's classes.

    /**
     * Somebody takes a row.
     *
     * @return the same words. Those of a name are a string of their own, by which {@link Drawn} knows it.
     */
    public static String row(String row, String key) {
        if (style != NameStyle.BESIDE || row == null || key == null) {
            return row;
        }
        String known = ROWS.get(key);
        if (known != null && known.equals(row)) {
            return known;
        }
        if (!TwoNames.isName(key)) {
            return row;
        }
        String name = new String(row);
        new Origin.Name(name, key, row);
        ROWS.put(key, name);
        return name;
    }

    /** Links the call by which Forge puts values into a row that has them as {@code {0}}; {@code loader} is what it called. */
    public static CallSite fill(MethodHandles.Lookup caller, String name, MethodType type, MethodHandle loader)
            throws ReflectiveOperationException {
        MethodType plain = MethodType.methodType(int.class, Object.class, Object.class, Object[].class, String.class);
        MethodHandle fill = MethodHandles.lookup().findStatic(EnglishNames.class, "fill", plain.insertParameterTypes(0, MethodHandle.class));
        return new ConstantCallSite(fill.bindTo(loader.asType(plain)).asType(type));
    }

    /** @return how much of the row it has dealt with. A name without values has to stay the string that it is. */
    static int fill(MethodHandle loader, Object component, Object parts, Object[] values, String row) throws Throwable {
        return Origin.of(row) instanceof Origin.Name && row.indexOf('{') < 0 ? 0 : (int) loader.invokeExact(component, parts, values, row);
    }

    /** A screen is about to be drawn. */
    public static void drawing() {
        Asked.drawing();
        Entrance.drawing();
        if (style == NameStyle.BESIDE) {
            tips = 0;
            layouts = 0;
            screen = Thread.currentThread();
        }
    }

    /** A screen is about to be laid out, and measures what it has to say for that. */
    public static void laying() {
        if (style == NameStyle.BESIDE && Drawn.isHere() && (screen == null || layouts > 0)) {
            tips = 0;
            layouts++;
            screen = Thread.currentThread();
        }
    }

    public static void laid() {
        if (layouts > 0 && Drawn.isHere() && --layouts == 0) {
            screen = null;
        }
    }

    /** All of a frame is drawn. */
    public static void drawn() {
        if (screen != null) {
            screen = null;
            layouts = 0;
        }
    }

    public static void tipBegins() {
        Entrance.tip(true);
        if (screen == Thread.currentThread()) {
            tips++;
        }
    }

    public static void tipEnds() {
        Entrance.tip(false);
        if (screen == Thread.currentThread() && tips > 0) {
            tips--;
        }
    }

    /**
     * A component keeps the line that it is drawn as until the game has another language. It has to make a new one too
     * where there is more room or less, and when something else is to be shown.
     *
     * @param room what {@link #room} said when that was made
     * @return the language it was made in, or null to have it made again
     */
    public static Object kept(Object language, int room) {
        return room == room(room) ? language : null;
    }

    /** @param before what this said the last time */
    public static int room(int before) {
        int now = Drawn.language().number;
        if (before == now + KEPT) {
            return before;
        }
        return now + (isKeeping && screen == Thread.currentThread() ? KEPT : spot());
    }

    /**
     * What an item says about itself.
     *
     * @param lines the name first
     */
    public static List<?> lines(List<?> lines) {
        if (style == NameStyle.ALONE || isBroken || lines.isEmpty()) {
            return lines;
        }
        try {
            Components components = EnglishNames.components;
            if (components == null) {
                components = new Components(lines.get(0).getClass().getClassLoader());
                EnglishNames.components = components;
            }
            if (style == NameStyle.BELOW) {
                return below(lines, components);
            }
            if (screen == Thread.currentThread()) {
                keep(lines, components);
            }
        } catch (ReflectiveOperationException | RuntimeException problem) {
            isBroken = true;
            log.warn("items have no English names", problem);
        }
        return lines;
    }

    private static List<?> below(List<?> lines, Components components) throws ReflectiveOperationException {
        Function<String, ?> english = English.rows();
        if (english == null) {
            return lines;
        }
        Object name = lines.get(0);
        String text = components.in(english, name);
        if (text.equals(Drawn.text(components.text(name)))) {
            return lines;
        }
        List<Object> more = new ArrayList<>(lines);
        more.add(1, components.line(text));
        return more;
    }

    /** Mods draw these in ways of their own, and make them into that before anybody could know that it is a tooltip. */
    private static void keep(List<?> lines, Components components) throws ReflectiveOperationException {
        tips++;
        isKeeping = true;
        try {
            for (Object line : lines) {
                components.make(line);
            }
        } finally {
            isKeeping = false;
            tips--;
        }
    }

    /** What a text of the game's is made of. */
    private static final class Components {
        private static final Pattern VALUE = Pattern.compile("%(?:(\\d+)\\$)?([A-Za-z%])");

        private final Class<?> component;
        private final Class<?> translatable;
        /** Named by a library of Mojang's, and so the same everywhere. */
        private final Method string;
        /** Until 1.19 a component is its own contents, and null is what tells them apart. */
        private final Method contents;
        private final Method siblings;
        private final Method ordered;
        private final Method key;
        private final Method values;
        /** Until 1.19 a line is made with a constructor instead, and this one is null then. */
        private final Method literal;
        private final Constructor<?> newText;
        private final Method style;
        private final Object gray;

        Components(ClassLoader game) throws ReflectiveOperationException {
            component = type(game, "component");
            translatable = type(game, "translatable");
            string = component.getMethod("getString");
            contents = Names.get("component.contents") == null ? null : method(component, "component.contents");
            siblings = method(component, "component.siblings");
            ordered = method(component, "component.ordered");
            key = method(translatable, "translatable.key");
            values = method(translatable, "translatable.values");
            Class<?> format = type(game, "format");
            gray = method(format, "format.of", char.class).invoke(null, '7');
            if (Names.get("component.literal") == null) {
                Class<?> text = type(game, "text-component");
                literal = null;
                newText = text.getConstructor(String.class);
                style = method(text, "mutable.style", format);
            } else {
                literal = method(component, "component.literal");
                newText = null;
                style = method(literal.getReturnType(), "mutable.style", format);
            }
        }

        private static Class<?> type(ClassLoader game, String place) throws ClassNotFoundException {
            return Class.forName(Names.get(place).replace('/', '.'), false, game);
        }

        /** @param parameters none for the only one of its name */
        private static Method method(Class<?> of, String place, Class<?>... parameters) throws NoSuchMethodException {
            for (Method method : of.getMethods()) {
                if (Names.is(place, method.getName())
                        && (parameters.length == 0 || Arrays.equals(method.getParameterTypes(), parameters))) {
                    return method;
                }
            }
            throw new NoSuchMethodException(of + " has no " + place);
        }

        /** Has it make the line that it is drawn as. */
        void make(Object component) throws ReflectiveOperationException {
            ordered.invoke(component);
        }

        /** As it is. */
        String text(Object component) throws ReflectiveOperationException {
            return (String) string.invoke(component);
        }

        /** As it would be in another language. */
        String in(Function<String, ?> language, Object component) throws ReflectiveOperationException {
            List<?> parts = (List<?>) siblings.invoke(component);
            StringBuilder all = new StringBuilder();
            Object own = contents == null ? component : contents.invoke(component);
            Object row = translatable.isInstance(own) ? language.apply((String) key.invoke(own)) : null;
            if (row != null) {
                fill(all, (String) row, (Object[]) values.invoke(own), language);
            } else {
                String whole = text(component);
                int end = whole.length();
                for (Object part : parts) {
                    end -= text(part).length();
                }
                all.append(whole, 0, Math.max(0, end));
            }
            for (Object part : parts) {
                all.append(in(language, part));
            }
            return all.toString();
        }

        private void fill(StringBuilder all, String row, Object[] values, Function<String, ?> language)
                throws ReflectiveOperationException {
            Matcher place = VALUE.matcher(row);
            int from = 0;
            int next = 0;
            while (place.find()) {
                all.append(row, from, place.start());
                from = place.end();
                if (place.group(2).equals("%")) {
                    all.append('%');
                    continue;
                }
                int at = place.group(1) == null ? next++ : Integer.parseInt(place.group(1)) - 1;
                if (at >= 0 && at < values.length) {
                    all.append(component.isInstance(values[at]) ? in(language, values[at]) : values[at]);
                }
            }
            all.append(row, from, row.length());
        }

        /** Another string than any that a mod has, which could be shown as something else. */
        Object line(String text) throws ReflectiveOperationException {
            Object made = literal == null ? newText.newInstance(new String(text)) : literal.invoke(null, new String(text));
            return style.invoke(made, gray);
        }
    }
}
