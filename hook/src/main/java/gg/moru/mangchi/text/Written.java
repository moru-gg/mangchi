package gg.moru.mangchi.text;

import gg.moru.mangchi.core.Phrase;
import java.lang.invoke.CallSite;
import java.lang.invoke.ConstantCallSite;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Called by mods' classes where they have a text written, and where they make another one out of it. Each does
 * what Java does there and remembers where the string comes from. A mod gets strings that say what they always
 * said.
 */
public final class Written {
    /** By mod and text: a mod that compares two of its constants with {@code ==} still finds them the same. */
    private static final Map<String, Map<String, String>> TEXTS = new ConcurrentHashMap<>();

    private Written() {}

    /** Links a constant, once for each place in a class. */
    public static CallSite text(MethodHandles.Lookup caller, String name, MethodType type, String text, String mod) {
        return new ConstantCallSite(MethodHandles.constant(String.class, of(mod, text)));
    }

    /** A text a mod has written in its code, or in a file that only its code reads. */
    public static String of(String mod, String text) {
        if (text.isEmpty()) {
            return text;
        }
        Map<String, String> ofMod = TEXTS.computeIfAbsent(mod, unknown -> new ConcurrentHashMap<>());
        return ofMod.computeIfAbsent(text, unknown -> {
            String own = new String(text);
            new Origin.Text(own, new Source(mod, text));
            return own;
        });
    }

    /** A text a file of the modpack has, such as a script. Scripts make new ones all the time, so none is kept. */
    public static String shown(String text) {
        if (text == null || text.isEmpty() || isKnown(text)) {
            return text;
        }
        String own = new String(text);
        new Origin.Text(own, Source.ofModpack(text));
        return own;
    }

    /**
     * What the game has for the title of an advancement, and what it says of it. Whichever mod has read that, nobody has
     * typed it, so one word is enough to know it by.
     */
    public static void title(Object component) {
        String text = Literals.in(component);
        if (text == null || text.isEmpty() || isKnown(text)) {
            return;
        }
        Source source = Source.ofModpack(text);
        if (Drawn.language() == Language.NONE || source.in(Drawn.language()) != null) {
            new Origin.Text(text, source);
        }
    }

    /** Whether more is known of it than that somebody may have called something so. */
    private static boolean isKnown(String text) {
        Origin origin = Origin.of(text);
        return origin != null && !(origin instanceof Origin.Own);
    }

    /** A text the game has read, out of a data pack, out of the world or from a server. */
    public static String read(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        // What the server reads itself is in a file, or somebody commands it.
        String sent = Thread.currentThread().getName().equals("Server thread") ? null : Sent.last(text, System.nanoTime());
        if (sent == null) {
            return Heard.in(Drawn.language()).read(text);
        }
        Origin origin = Origin.of(sent);
        if (!(origin instanceof Origin.Read || origin instanceof Origin.Own)) {
            return sent;
        }
        // The server goes on with that one, and what is told of this need not be right for it.
        String own = new String(text);
        if (origin instanceof Origin.Own) {
            new Origin.Own(own);
        } else {
            new Origin.Read(own, ((Origin.Read) origin).isWhole).isSent = true;
        }
        return own;
    }

    /** A text the game is about to write out, for the world or for a player. @return the same */
    public static String sent(String text) {
        Origin origin = text == null ? null : Origin.of(text);
        Language language = Drawn.language();
        if (origin == null && text != null && isServer() && language.dictionary.knows(text)) {
            // A mod has read it out of a file, or it would have a mark.
            origin = new Origin.Read(text, Heard.in(language).knows(text));
        }
        boolean isName = origin instanceof Origin.Own;
        // A line of a sign is what it is only together with the others, and one word is nobody's text.
        if (origin != null && origin.isRow() && !(origin instanceof Origin.OnSign) && !(isName && !Phrase.isOne(text))) {
            Sent.add(text, isName, System.nanoTime());
        }
        return text;
    }

    /** Whether this thread belongs to the server of a world of one's own: the one that runs it, or one that sends for it. */
    private static boolean isServer() {
        String name = Thread.currentThread().getName();
        // Later versions have the same threads send for both sides.
        return name.contains("Server") || name.startsWith("Netty Local IO");
    }

    /** A value of a text with a key. The game looks at each when it writes it out, and when it has read it. */
    public static Object value(Object value) {
        return value instanceof String ? read(sent((String) value)) : value;
    }

    /** The lines of a file of which the game shows one by chance. */
    public static Stream<String> lines(Stream<String> file) {
        return file.map(line -> shown(line.trim()));
    }

    /** Has what makes something of a text that was read know it as such. */
    public static Function<String, ?> reading(Function<String, ?> made) {
        return made.compose(Written::read);
    }

    /** The same for what gives a text to be written out. */
    public static Function<?, String> sending(Function<?, String> text) {
        return text.andThen(Written::sent);
    }

    /** Links {@code "Speed: " + speed} as {@code StringConcatFactory} does, which mods for Java 9 and newer call. */
    public static CallSite join(
            MethodHandles.Lookup caller, String name, MethodType type, String mod, String recipe, Object... constants)
            throws Throwable {
        // A mod's object is asked what it says once, here, and Java joins what it said.
        MethodType strings = type;
        MethodHandle[] ask = new MethodHandle[type.parameterCount()];
        for (int i = 0; i < ask.length; i++) {
            Class<?> value = type.parameterType(i);
            if (!value.isPrimitive() && value != String.class) {
                strings = strings.changeParameterType(i, String.class);
                ask[i] = Joining.ASK.asType(MethodType.methodType(String.class, value));
            }
        }
        MethodHandle java = ((CallSite) Joining.JAVA.invoke(caller, name, strings, recipe, constants)).getTarget();
        boolean reads = Source.reads(recipe);
        if (!reads && !strings.parameterList().contains(String.class)) {
            return new ConstantCallSite(MethodHandles.filterArguments(java, 0, ask));
        }
        String frame = frame(recipe, constants);
        Source source = reads ? new Source(mod, frame) : null;
        MethodHandle keep = MethodHandles.insertArguments(
                        reads ? Joining.KEEP : Joining.KEEP_VALUES, 0, reads ? source : new Choice(mod, frame))
                .asCollector(Object[].class, type.parameterCount())
                .asType(strings.insertParameterTypes(0, String.class));
        MethodHandle join = MethodHandles.foldArguments(keep, java);
        if (reads) {
            // Most of what mods join is for the log or a file; that has no row and costs nothing here.
            join = MethodHandles.guardWithTest(Joining.IS_ROW.bindTo(source), join, java);
        }
        return new ConstantCallSite(MethodHandles.filterArguments(join, 0, ask));
    }

    /** {@code Speed: \1} as a row has it: {@code Speed: %s}. */
    private static String frame(String recipe, Object[] constants) {
        StringBuilder frame = new StringBuilder(recipe.length() + 8);
        int constant = 0;
        for (int i = 0; i < recipe.length(); i++) {
            char c = recipe.charAt(i);
            if (c == '\1') {
                frame.append("%s");
            } else if (c == '\2') {
                frame.append(String.valueOf(constants[constant++]).replace("%", "%%"));
            } else {
                frame.append(c == '%' ? "%%" : c);
            }
        }
        return frame.toString();
    }

    static String keep(Source frame, String string, Object[] values) {
        Joined.join(string, frame, values);
        return string;
    }

    /** For a frame without a word of its own, as in {@code "[" + mode + "]"}. */
    static String keepValues(Choice choice, String string, Object[] values) {
        if (!choice.join(string, values) && Origin.depthAbove(values) > 0) {
            List<String> texts = new ArrayList<>(values.length);
            for (Object value : values) {
                add(texts, value);
            }
            Built.of(string, texts, null);
        }
        return string;
    }

    private static void add(List<String> texts, Object value) {
        if (value instanceof String && !((String) value).isEmpty()) {
            texts.add((String) value);
        }
    }

    // The methods of String and StringBuilder that mods make a text out of another with.

    public static String format(String format, Object[] values) {
        return Joined.format(Locale.getDefault(Locale.Category.FORMAT), format, values);
    }

    public static String format(Locale locale, String format, Object[] values) {
        return Joined.format(locale, format, values);
    }

    /** {@code format.formatted(values)} */
    public static String formatted(String format, Object[] values) {
        return format(format, values);
    }

    /** {@code new StringBuilder(text)} was called. */
    public static void begin(StringBuilder builder, String text) {
        Building.add(builder, text);
    }

    public static StringBuilder append(StringBuilder builder, String text) {
        builder.append(text);
        Building.add(builder, text);
        return builder;
    }

    public static String toString(StringBuilder builder) {
        return Building.finish(builder);
    }

    public static String join(CharSequence between, CharSequence... texts) {
        return joined(String.join(between, texts), Arrays.asList(texts));
    }

    public static String join(CharSequence between, Iterable<? extends CharSequence> texts) {
        // It may give them only once.
        List<CharSequence> all = new ArrayList<>();
        for (CharSequence text : texts) {
            all.add(text);
        }
        return joined(String.join(between, all), all);
    }

    private static String joined(String string, List<? extends CharSequence> texts) {
        List<String> found = new ArrayList<>();
        for (CharSequence text : texts) {
            if (text != null && Origin.depthAbove(text) > 0) {
                add(found, text);
            }
        }
        if (!found.isEmpty()) {
            Built.of(string, found, null);
        }
        return string;
    }

    public static String concat(String text, String other) {
        return Changed.by(texts -> texts[0].concat(texts[1]), text, other);
    }

    public static String trim(String text) {
        return Changed.by(texts -> texts[0].trim(), text);
    }

    public static String toUpperCase(String text) {
        return Changed.by(texts -> texts[0].toUpperCase(), text);
    }

    public static String toUpperCase(String text, Locale locale) {
        return Changed.by(texts -> texts[0].toUpperCase(locale), text);
    }

    public static String toLowerCase(String text) {
        return Changed.by(texts -> texts[0].toLowerCase(), text);
    }

    public static String toLowerCase(String text, Locale locale) {
        return Changed.by(texts -> texts[0].toLowerCase(locale), text);
    }

    public static String replace(String text, char sought, char by) {
        return Changed.by(texts -> texts[0].replace(sought, by), text);
    }

    public static String replace(String text, CharSequence sought, CharSequence by) {
        String find = sought.toString();
        return Changed.by(texts -> texts[0].replace(find, texts[1]), text, by.toString());
    }

    /** The one of Apache's {@code StringUtils}, which gives a text back when anything is missing. */
    public static String replace(String text, String sought, String by) {
        return text == null || sought == null || sought.isEmpty() || by == null ? text : replace(text, (CharSequence) sought, by);
    }

    public static String replaceAll(String text, String pattern, String by) {
        return Changed.by(texts -> texts[0].replaceAll(pattern, texts[1]), text, by);
    }

    public static String replaceFirst(String text, String pattern, String by) {
        return Changed.by(texts -> texts[0].replaceFirst(pattern, texts[1]), text, by);
    }

    public static String substring(String text, int from) {
        return Part.of(text.substring(from), text, from, text.length());
    }

    public static String substring(String text, int from, int to) {
        return Part.of(text.substring(from, to), text, from, to);
    }

    public static String[] split(String text, String pattern) {
        return split(text, pattern, 0);
    }

    public static String[] split(String text, String pattern, int limit) {
        String[] parts = text.split(pattern, limit);
        if (parts.length > 1 && Origin.depthAbove(text) > 0) {
            int next = 0;
            for (int i = 0; i < parts.length; i++) {
                int from = text.indexOf(parts[i], next);
                next = from + parts[i].length();
                parts[i] = Part.of(new String(parts[i]), text, from, next);
            }
        }
        return parts;
    }

    /** Asked for by classes for Java 9 and newer, so on Java 8 it is never there. */
    private static final class Joining {
        static final MethodHandle JAVA;
        static final MethodHandle ASK;
        static final MethodHandle IS_ROW;
        static final MethodHandle KEEP;
        static final MethodHandle KEEP_VALUES;

        static {
            MethodHandles.Lookup lookup = MethodHandles.lookup();
            try {
                JAVA = lookup.findStatic(
                        Class.forName("java.lang.invoke.StringConcatFactory"),
                        "makeConcatWithConstants",
                        MethodType.methodType(
                                CallSite.class, MethodHandles.Lookup.class, String.class, MethodType.class,
                                String.class, Object[].class));
                ASK = lookup.findStatic(
                        String.class, "valueOf", MethodType.methodType(String.class, Object.class));
                IS_ROW = lookup.findVirtual(Source.class, "isRow", MethodType.methodType(boolean.class));
                MethodType keep = MethodType.methodType(String.class, String.class, Object[].class);
                KEEP = lookup.findStatic(Written.class, "keep", keep.insertParameterTypes(0, Source.class));
                KEEP_VALUES = lookup.findStatic(
                        Written.class, "keepValues", keep.insertParameterTypes(0, Choice.class));
            } catch (ReflectiveOperationException java8) {
                throw new ExceptionInInitializerError(java8);
            }
        }
    }
}
