package gg.moru.mangchi.text;

import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.hook.Names;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Everything in English, for as long as somebody wants to know what a text says there. The game gets another
 * language as it does when one is chosen, only that nothing is read again for it when the old one comes back.
 */
public final class Original {
    /** In milliseconds. */
    private static final long LATER = 5_000;

    /** What was on before; null when nothing has to come back. Changed only on the game's thread. */
    private static volatile Object before;
    private static volatile int times;

    private Original() {}

    static boolean isShown() {
        return before != null;
    }

    /** The game reads its language: the right one comes on by itself. */
    static void forget() {
        before = null;
    }

    /**
     * Has the game read its language again, and nothing else, after which a mod would put its own around it as
     * Universal Enchants does, for higher levels of enchantments. So that is done here.
     */
    static void replace(Runnable reading, Log log) {
        Object last = before == null ? GameLanguage.on() : before;
        reading.run();
        times++;
        Object now = GameLanguage.on();
        if (!(now instanceof Rows)) {
            forgetNames(now, log);
        }
        if (last == null || last.getClass() == now.getClass()) {
            return;
        }
        for (Constructor<?> constructor : last.getClass().getDeclaredConstructors()) {
            Class<?>[] parameters = constructor.getParameterTypes();
            // One that is made on the spot, with a method of its own that needs the language too, gets it twice.
            if (parameters.length > 0 && Arrays.stream(parameters).allMatch(type -> type != Object.class && type.isInstance(now))) {
                try {
                    constructor.setAccessible(true);
                    use(constructor.newInstance(Collections.nCopies(parameters.length, now).toArray()), log);
                } catch (ReflectiveOperationException | RuntimeException problem) {
                    log.warn("a mod's own language is gone", problem);
                }
                return;
            }
        }
    }

    /**
     * From now on the original is there before anybody asks for it: the first press of a key would take a second
     * otherwise. A little later than now, since the game is busy when it has just started or read all its packs again.
     */
    public static void stayReady(Log log) {
        Thread thread = new Thread(() -> {
            try {
                while (true) {
                    Thread.sleep(LATER);
                    LanguageFiles.ready();
                }
            } catch (InterruptedException ended) {
                Thread.currentThread().interrupt();
            } catch (RuntimeException | Error problem) {
                log.warn("the original is only read when somebody wants to see it", problem);
            }
        }, "mangchi original");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        thread.start();
    }

    /**
     * How often the player's language has become another one while the game went on, for who has made something of what the
     * texts said.
     */
    public static int times() {
        return times;
    }

    /** The language the player has, whether he looks at the original now or not. */
    public static Object usual() {
        Object last = before;
        return last == null ? GameLanguage.on() : last;
    }

    /** Reads what will be shown, which takes longer than a frame. Not on the game's thread. */
    public static Object prepare() {
        LanguageFiles files = LanguageFiles.last();
        return files == null ? null : files.english();
    }

    /** @param language from {@link #prepare} */
    public static void show(Object language, Log log) {
        if (before == null && language != null) {
            before = GameLanguage.on();
            use(language, log);
        }
    }

    /** The player's language is like the one he has, but for some rows. While he looks at the original, it comes after that. */
    static void change(Object language, Log log) {
        times++;
        if (before == null) {
            use(language, log);
        } else {
            before = language;
        }
    }

    public static void hide(Log log) {
        // What is on now need not be what we have put there: some mods put their own around each language.
        if (before != null) {
            use(before, log);
            before = null;
        }
    }

    /** As the game does it itself after reading one. */
    private static void use(Object language, Log log) {
        try {
            if (language instanceof Rows) {
                ((Rows) language).use();
                return;
            }
            Class<?> type = Names.type("client-language", language).getSuperclass();
            for (Class<?> holder : holders(language)) {
                taking(type, holder).invoke(null, language);
            }
        } catch (ReflectiveOperationException | RuntimeException problem) {
            log.warn("the texts stay in the language they are in", problem);
        }
        forgetNames(language, log);
    }

    /** Jade writes down what each mod is called, and looks again only when the game has read all its packs again. */
    private static void forgetNames(Object language, Log log) {
        try {
            Names.type("jade-names", language).getMethod(Names.get("jade-names.forget")).invoke(null);
        } catch (ClassNotFoundException | NoSuchMethodException notHere) {
            // Nothing to forget: no Jade, or an old one.
        } catch (ReflectiveOperationException | RuntimeException problem) {
            log.warn("the names of mods stay in the language they are in", problem);
        }
    }

    /** Those that have the language that is on: until 26.1 one has a copy of its own. */
    private static List<Class<?>> holders(Object language) throws ClassNotFoundException {
        Class<?> type = Names.type("client-language", language).getSuperclass();
        return Names.get("i18n") == null ? Collections.singletonList(type) : Arrays.asList(Names.type("i18n", language), type);
    }

    /** Where they have it. */
    static List<Field> places(Object language) throws ClassNotFoundException {
        Class<?> type = Names.type("client-language", language).getSuperclass();
        List<Field> places = new ArrayList<>();
        for (Class<?> holder : holders(language)) {
            for (Field field : holder.getDeclaredFields()) {
                // From 26.2 on there is also a constant one, for before a game has any other.
                if (Modifier.isStatic(field.getModifiers()) && !Modifier.isFinal(field.getModifiers()) && field.getType() == type) {
                    field.setAccessible(true);
                    places.add(field);
                }
            }
        }
        return places;
    }

    /** The static method of {@code of} that takes nothing but a language. */
    private static Method taking(Class<?> language, Class<?> of) throws NoSuchMethodException {
        for (Method method : of.getDeclaredMethods()) {
            if (Modifier.isStatic(method.getModifiers()) && method.getReturnType() == void.class
                    && method.getParameterCount() == 1 && method.getParameterTypes()[0] == language) {
                method.setAccessible(true);
                return method;
            }
        }
        throw new NoSuchMethodException(of + " takes no language");
    }
}
