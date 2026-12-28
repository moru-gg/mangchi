package gg.moru.mangchi.font;

import gg.moru.mangchi.core.FontReader;
import gg.moru.mangchi.core.GameFont;
import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.hook.Locations;
import gg.moru.mangchi.hook.Names;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Since 1.13: each of the game's fonts has a list of things to ask for a letter. What the game itself would do for another font is to
 * read all of them again, and to ask each for every letter there is; nothing moves for a quarter of a second then. So only the one
 * font is read, and put in front of what is there.
 */
final class Providers implements Way {
    /** The usual one, and the one for who wants all of the game's letters in the same style. Others are pictures, or a mod's own. */
    private static final Set<String> CHANGED = new HashSet<>(Arrays.asList("minecraft:default", "minecraft:uniform"));

    private final Log log;

    Providers(Log log) {
        this.log = log;
    }

    @Override
    public int scale(Object game) throws ReflectiveOperationException {
        Object window = Members.ofType(game, "window");
        return ((Number) Members.call(window, "window.scale")).intValue();
    }

    @Override
    public FontReader reader(Object game) throws ReflectiveOperationException {
        for (Constructor<?> constructor : Names.type("font-letters", game).getDeclaredConstructors()) {
            for (Class<?> parameter : constructor.getParameterTypes()) {
                if (parameter.getSimpleName().startsWith("STB")) {
                    return FontReader.STB;
                }
            }
        }
        return FontReader.FREETYPE;
    }

    @Override
    public Letters read(GameFont font, Object game) throws ReflectiveOperationException, Refused {
        Constructor<?> constructor = Names.type("font-file", game).getDeclaredConstructors()[0];
        constructor.setAccessible(true);
        // Its name, size, pixels for one of the game's, how far it goes to the right and down, and letters it should not have.
        float[] numbers = {font.getSize(), font.getOversample(), 0, font.getShift()};
        int number = 0;
        List<Object> values = new ArrayList<>();
        for (Class<?> type : constructor.getParameterTypes()) {
            if (type == float.class) {
                values.add(numbers[number++]);
            } else if (type == String.class) {
                values.add("");
            } else if (Names.is("font-file-shift", type.getName())) {
                values.add(type.getConstructor(float.class, float.class).newInstance(numbers[2], numbers[3]));
            } else {
                values.add(new Locations(type).of("mangchi", "own.ttf"));
            }
        }
        Object file = constructor.newInstance(values.toArray());
        for (Method method : file.getClass().getDeclaredMethods()) {
            if (Names.is("font-file.read", method.getName()) && method.getParameterCount() == 1 && !method.isBridge()) {
                method.setAccessible(true);
                try {
                    Object letters = method.invoke(file, files(method.getParameterTypes()[0], font.getFile()));
                    if (letters == null) {
                        // Until 1.19.2 it only says so in the log.
                        throw new Refused(null);
                    }
                    return new OwnLetters(letters, log);
                } catch (InvocationTargetException problem) {
                    throw new Refused(problem.getCause());
                }
            }
        }
        throw new NoSuchMethodException("the game has no font-file.read");
    }

    /** The game's files, or one of them, where every file is this one. */
    private static Object files(Class<?> type, byte[] file) {
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
            Class<?> result = method.getReturnType();
            return result == InputStream.class ? new ByteArrayInputStream(file) : result.isInterface() ? files(result, file) : null;
        });
    }

    @Override
    public void show(Letters before, Letters letters, Object game) throws ReflectiveOperationException {
        Object ours = letters == null ? null : ((OwnLetters) letters).forGame;
        Object fonts = Members.ofType(game, "fonts");
        for (Map.Entry<?, ?> font : ((Map<?, ?>) Members.get(fonts, "fonts.all")).entrySet()) {
            if (CHANGED.contains(font.getKey().toString())) {
                putFirst(ours, font.getValue());
            }
        }
        if (Names.get("fonts.to-close") != null) {
            closeWithOthers(ours, fonts);
        }
    }

    /** @param ours null for none */
    private static void putFirst(Object ours, Object font) throws ReflectiveOperationException {
        if (Names.get("font-set.all-letters") != null) {
            // From 1.20.5 on it chooses among them again when somebody turns something on in the settings.
            putFirst(ours, font, "font-set.all-letters");
        }
        putFirst(ours, font, "font-set.letters");
        forget(Members.get(font, "font-set.drawn"));
        if (Names.get("font-set.widths") != null) {
            forget(Members.get(font, "font-set.widths"));
        }
        // ImmediatelyFast has the most common ones in lists of its own too.
        for (Field field : font.getClass().getDeclaredFields()) {
            field.setAccessible(true);
            Object known = field.get(font);
            if (known instanceof Object[]) {
                Arrays.fill((Object[]) known, null);
            }
        }
        Object drawer = Names.get("font-set.drawer") == null ? font : Members.get(font, "font-set.drawer");
        List<?> pictures = (List<?>) Members.get(drawer, drawer == font ? "font-set.pictures" : "font-drawer.pictures");
        // In the first one is what the game draws where a letter is missing, and that stays.
        for (int i = 1; i < pictures.size(); i++) {
            empty(Members.get(pictures.get(i), "font-picture.room"));
        }
    }

    /**
     * Has the next letters lie where those are that nobody needs any more. Without this there would be more and more pictures
     * for somebody who moves the size of the font about.
     *
     * @param room where in a picture is something already
     */
    private static void empty(Object room) throws ReflectiveOperationException {
        for (Field field : room.getClass().getDeclaredFields()) {
            // How large it is stays. What it is divided into goes.
            if (!Modifier.isFinal(field.getModifiers())) {
                field.setAccessible(true);
                field.set(room, field.getType() == boolean.class ? false : null);
            }
        }
    }

    private static void putFirst(Object ours, Object font, String place) throws ReflectiveOperationException {
        Field field = Members.field(font, place);
        List<Object> all = withoutOurs((List<?>) field.get(font));
        if (ours != null) {
            Object last = all.get(all.size() - 1);
            all.add(0, isWithCondition(last) ? always(ours, last) : ours);
        }
        field.set(font, all);
    }

    /** Has the game close them when it lets go of its fonts. */
    @SuppressWarnings("unchecked")
    private static void closeWithOthers(Object ours, Object fonts) throws ReflectiveOperationException {
        List<Object> all = (List<Object>) Members.get(fonts, "fonts.to-close");
        List<Object> others = withoutOurs(all);
        all.clear();
        all.addAll(others);
        if (ours != null) {
            all.add(ours);
        }
    }

    private static List<Object> withoutOurs(List<?> letters) throws ReflectiveOperationException {
        List<Object> all = new ArrayList<>(letters.size() + 1);
        for (Object one : letters) {
            Object its = isWithCondition(one) ? Members.get(one, "letters-if.letters") : one;
            if (!Proxy.isProxyClass(its.getClass()) || !(Proxy.getInvocationHandler(its) instanceof OwnLetters)) {
                all.add(one);
            }
        }
        return all;
    }

    private static boolean isWithCondition(Object letters) {
        return Names.is("letters-if", letters.getClass().getName());
    }

    /** @param last what the game asks when nothing else has a letter, which it does whatever the settings are */
    private static Object always(Object ours, Object last) throws ReflectiveOperationException {
        return last.getClass().getConstructors()[0].newInstance(ours, Members.get(last, "letters-if.when"));
    }

    /** What the game has looked up of letters, it looks up again. */
    private static void forget(Object known) throws ReflectiveOperationException {
        if (known instanceof Map) {
            ((Map<?, ?>) known).clear();
        } else {
            Members.call(known, "letter-map.clear");
        }
    }
}
