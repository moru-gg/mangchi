package gg.moru.mangchi.text;

import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.core.Phrase;
import gg.moru.mangchi.core.SourceHash;
import gg.moru.mangchi.hook.Names;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Knows what somebody may have called something: a waystone, his train, his team, his dog. That stays as it is, though it
 * says the same as a text of the modpack, and only where a string comes from tells which of the two it is. What is typed,
 * what another computer sends and what the world has as a name is somebody's. What this game has read out of a file is the
 * modpack's: in a world of one's own the server is this game too, and {@link Sent} knows what it has sent.
 *
 * <p>The name of an item or of a monster, and what stands on a sign, may be either. That is the modpack's when all of it is.
 */
public final class Kept {
    /** So many words are no name any more. */
    private static final int MANY = 8;

    /** Set on a thread that reads something nobody but the modpack has written. */
    private static final ThreadLocal<Boolean> IS_THE_MODPACKS = new ThreadLocal<>();

    private static volatile Log log;
    /** Not while texts are only translated where somebody knows the mod, and not once something went wrong. */
    private static volatile boolean isOn;

    // What the game calls these, once somebody has looked for it.
    private static volatile Method siblings;
    private static volatile Field string;
    private static volatile Method mapped;
    private static volatile List<Method> owners;

    private Kept() {}

    static void start(Log log) {
        Kept.log = log;
        isOn = true;
        siblings = null;
        string = null;
        mapped = null;
        owners = null;
    }

    // Called by the game.

    /** What is in a box to write in, or is a name for sure. @return the same */
    public static String typed(String text) {
        if (mayBeText(text) && Origin.of(text) == null && isOurs(text)) {
            new Origin.Own(text);
        }
        return text;
    }

    /** What somebody has put into a packet, of the game or of a mod. */
    public static String received(String text) {
        if (!mayBeText(text) || IS_THE_MODPACKS.get() != null) {
            return text;
        }
        long now = System.nanoTime();
        if (Sent.isName(text, now)) {
            return typed(text);
        }
        if (Sent.find(text, now) != null) {
            return Written.read(text);
        }
        return isStory(text) ? text : typed(text);
    }

    /** In a packet with advancements nobody has called anything, from here on to {@link #advancementsEnd}. */
    public static void advancements() {
        IS_THE_MODPACKS.set(true);
    }

    public static void advancementsEnd() {
        IS_THE_MODPACKS.remove();
    }

    /** What is put into a packet here. */
    public static void sent(CharSequence text) {
        if (text instanceof String && mayBeText((String) text)) {
            Written.sent((String) text);
        }
    }

    /** What the world, or a mod that keeps its own files like that, has under {@code key}. */
    public static void read(String key, Object value) {
        int name = key.indexOf("ame");
        // A monster and a chest have theirs there, which may be the modpack's.
        if (!isOn || name < 1 || (key.charAt(name - 1) | 0x20) != 'n' || key.equals("CustomName")) {
            return;
        }
        try {
            if (string == null && Names.is("nbt-string", value.getClass().getName())) {
                string = field(value.getClass(), "nbt-string.text");
            }
            if (string != null && string.getDeclaringClass() == value.getClass()) {
                typed((String) string.get(value));
            }
        } catch (ReflectiveOperationException | RuntimeException problem) {
            stop(problem);
        }
    }

    /** What a mod has read as a component by itself: it is in a packet of its own, or it keeps it in the world. */
    public static void named(Object component) {
        if (component != null && isOn) {
            attempt(() -> each(component instanceof Optional ? ((Optional<?>) component).orElse(null) : component, text -> {
                Origin.Read read = Origin.of(text) instanceof Origin.Read ? (Origin.Read) Origin.of(text) : null;
                if (read != null && (read.isSent ? Sent.isName(text, System.nanoTime()) : !(read.isWhole && hasManyWords(text)))) {
                    new Origin.Own(text);
                }
            }));
        }
    }

    /** The same for what reads components out of a mod's packets, since 1.20.5. */
    public static Object naming(Object codec) {
        if (!isOn) {
            return codec;
        }
        Object[] naming = {codec};
        attempt(() -> {
            if (mapped == null) {
                mapped = method(Names.type("stream-codec", codec), "stream-codec.map", 2);
            }
            Function<Object, Object> named = read -> {
                named(read);
                return read;
            };
            naming[0] = mapped.invoke(codec, named, Function.identity());
        });
        return naming[0];
    }

    /** What an entity is called. An animal has that from who it belongs to. Asked for in every frame. */
    public static void entity(Object name, Object entity) {
        if (name != null && isOn) {
            called(name, entity);
        }
    }

    /** What an item is called. */
    public static void item(Object name) {
        if (name != null && isOn) {
            called(name, null);
        }
    }

    /** All the lines of a sign, whenever there is another one. */
    public static void sign(Object[] lines) {
        sign(Arrays.asList(lines));
    }

    public static void sign(List<?> lines) {
        if (!isOn) {
            return;
        }
        attempt(() -> {
            List<String> texts = new ArrayList<>(lines.size());
            for (Object line : lines) {
                each(line, text -> {
                    if (text.chars().anyMatch(Character::isLetter)) {
                        texts.add(text);
                    }
                });
            }
            String[] all = texts.toArray(new String[0]);
            for (String text : all) {
                Origin origin = Origin.of(text);
                // What a mod has written in its code is there for others too.
                if (origin == null || origin instanceof Origin.Read || origin instanceof Origin.Own) {
                    new Origin.OnSign(text, all);
                }
            }
        });
    }

    /** Puts all the texts of one of the game's own lists into {@code texts}. */
    static void addAll(List<Object> texts, Object list) {
        attempt(() -> {
            Method size = method(list.getClass(), "old-list.size", 0);
            Method text = method(list.getClass(), "old-list.text", 1);
            for (int i = 0; i < (Integer) size.invoke(list); i++) {
                texts.add(text.invoke(list, i));
            }
        });
    }

    private static void called(Object name, Object entity) {
        String text = name instanceof String ? (String) name : Literals.in(name);
        Origin origin = text == null || text.isEmpty() ? null : Origin.of(text);
        if (origin instanceof Origin.Read) {
            if (!(((Origin.Read) origin).isWhole && Phrase.isOne(text)) || isSomebodys(entity)) {
                new Origin.Own(text);
            }
        } else if (name instanceof String && !name.equals("")) {
            // Until 1.12 it is a string like any other that the world has.
            boolean isSomebodys = isSomebodys(entity);
            if (isSomebodys && origin == null) {
                typed(text);
            } else if (!isSomebodys && origin instanceof Origin.Own && Phrase.isOne(text) && Heard.in(Drawn.language()).knows(text)) {
                new Origin.Read(text, true);
            }
        }
    }

    /** While there is no language, or everything is shown in English, any may be. */
    private static boolean isOurs(String text) {
        Dictionary dictionary = Drawn.language().dictionary;
        return dictionary.isEmpty() || dictionary.knows(text);
    }

    /** Most of what is in packets is for the program: small words with no space between them. */
    private static boolean mayBeText(String text) {
        for (int i = 0; text != null && i < text.length(); i++) {
            if (text.charAt(i) == ' ' || text.charAt(i) > '~') {
                return Phrase.isOne(text);
            }
        }
        return false;
    }

    /** Whether all of it is the modpack's, and too long for a name. */
    static boolean isStory(String text) {
        return hasManyWords(text) && Drawn.language().get(Source.OF_MODPACK + SourceHash.hex(text)) != null;
    }

    /** Two signs of a language without spaces are about one word of others. */
    private static boolean hasManyWords(String text) {
        int halves = 0;
        boolean isInside = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            boolean isSign = Character.isIdeographic(c) || c >= '\u3041' && c <= '\u30ff';
            boolean isWord = !isSign && !Character.isWhitespace(c);
            halves += isSign ? 1 : isWord && !isInside ? 2 : 0;
            isInside = isWord;
        }
        return halves >= 2 * MANY;
    }

    /** Whether it is an animal that belongs to somebody. */
    private static boolean isSomebodys(Object entity) {
        if (entity == null) {
            return false;
        }
        try {
            if (owners == null) {
                List<Method> found = new ArrayList<>();
                for (String animal : new String[] {"pet", "horse"}) {
                    if (Names.get(animal) != null) {
                        found.add(method(Names.type(animal, entity), animal + ".owner", 0));
                    }
                }
                owners = found;
            }
            for (Method owner : owners) {
                if (owner.getDeclaringClass().isInstance(entity) && owner.invoke(entity) != null) {
                    return true;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException problem) {
            stop(problem);
        }
        return false;
    }

    /** The texts that a component says by itself, and those that are put behind it. */
    private static void each(Object component, Consumer<String> to) throws ReflectiveOperationException {
        if (component == null) {
            return;
        }
        String text = Literals.in(component);
        if (text != null && !text.isEmpty()) {
            to.accept(text);
        }
        if (siblings == null) {
            String type = Names.get("component") == null ? "old-component" : "component";
            siblings = method(Names.type(type, component), type + ".siblings", 0);
        }
        for (Object sibling : (List<?>) siblings.invoke(component)) {
            each(sibling, to);
        }
    }

    private static Method method(Class<?> of, String place, int parameters) throws NoSuchMethodException {
        for (Method method : of.getMethods()) {
            if (Names.is(place, method.getName()) && method.getParameterCount() == parameters && !Modifier.isStatic(method.getModifiers())) {
                method.setAccessible(true);
                return method;
            }
        }
        throw new NoSuchMethodException(of + " has no " + place);
    }

    private static Field field(Class<?> of, String place) throws NoSuchFieldException {
        for (Field field : of.getDeclaredFields()) {
            if (Names.is(place, field.getName())) {
                field.setAccessible(true);
                return field;
            }
        }
        throw new NoSuchFieldException(of + " has no " + place);
    }

    private interface Attempt {
        void run() throws ReflectiveOperationException;
    }

    private static void attempt(Attempt attempt) {
        try {
            attempt.run();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError problem) {
            stop(problem);
        }
    }

    private static void stop(Throwable problem) {
        isOn = false;
        log.warn("a name that says the same as a text of the modpack may be translated", problem);
    }
}
