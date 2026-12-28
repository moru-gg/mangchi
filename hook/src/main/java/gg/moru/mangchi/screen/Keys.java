package gg.moru.mangchi.screen;

import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.text.GameLanguage;
import gg.moru.mangchi.ui.Hotkey;
import gg.moru.mangchi.ui.OldKeys;
import gg.moru.mangchi.ui.SdlKeys;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Our keys, among the game's own: they are in its controls, and it remembers what somebody makes of them. They
 * have to be there before the game reads its options, when none of its classes is ours to build on yet, so
 * they are made by name.
 */
final class Keys {
    /** The numbers GLFW has for them, which here go for every game. */
    private static final int FIRST_LETTER = 32;
    private static final int LAST_LETTER = 162;
    private static final int FIRST_OF_PAD = 320;
    private static final int LAST_OF_PAD = 336;
    private static final int F1 = 290;
    private static final int F6 = 295;
    private static final int F8 = 297;
    private static final int F10 = 299;
    private static final int NONE = -1;
    private static final String OPEN = "key.mangchi.open";
    private static final String ORIGINAL = "key.mangchi.original";
    private static final String EDIT = "key.mangchi.edit";

    private final Object options;
    private final Class<?> type;
    final Choice open;
    private final Object original;
    /** For changing texts. It is among the game's only while somebody wants to do that. */
    final Choice edit;
    /** What it was when that was turned off. */
    private Object last;
    /** Asked for every key that goes down or up. */
    private final Method matches;

    /**
     * @param options the game's, which it is about to read from their file
     * @param first the key by its name; null for the usual one
     * @param firstEdit the same for changing texts
     * @param isEditing whether somebody wants to do that
     */
    Keys(Object options, String first, String firstEdit, boolean isEditing) throws ReflectiveOperationException {
        this.options = options;
        type = Names.type("key", options);
        open = new Choice(F6, first);
        open.mapping = make(OPEN, open.first);
        open.isThere = true;
        original = make(ORIGINAL, NONE);
        edit = new Choice(F8, firstEdit);
        // Since 26.2 there is another with this name, for what a key is and not for one that is pressed.
        matches = Names.get("key-event") == null ? method(type, "key.matches")
                : method(type, "key.matches", Names.type("key-event", options));
        List<Object> all = all();
        all.add(open.mapping);
        all.add(original);
        all(all);
        turn(isEditing);
    }

    /** All keys of the game and of its mods. */
    private List<Object> all() throws ReflectiveOperationException {
        return new ArrayList<>(Arrays.asList((Object[]) field(options.getClass(), "options.keys").get(options)));
    }

    private void all(List<Object> keys) throws ReflectiveOperationException {
        field(options.getClass(), "options.keys").set(options, keys.toArray((Object[]) Array.newInstance(type, 0)));
    }

    private Object make(String name, int key) throws ReflectiveOperationException {
        for (Constructor<?> constructor : type.getConstructors()) {
            Class<?>[] takes = constructor.getParameterTypes();
            if (takes.length == 3 && takes[0] == String.class && takes[1] == int.class) {
                // The name of a group in the controls, and since 1.21.9 the group itself.
                Object group = takes[2] == String.class ? "key.categories.misc" : field(takes[2], "key-group.misc").get(null);
                return constructor.newInstance(name, ofGame(key), group);
            }
        }
        throw new NoSuchMethodException(type + " is made in another way");
    }

    /** Until 1.12 there is nothing more to a key than its number, and that one is of LWJGL 2. */
    private static boolean areNumbers() {
        return Names.get("key-code") == null;
    }

    /** Since 26.3. */
    static boolean areSdl() {
        return Names.get("sdl-keys") != null;
    }

    /** The game's own number of a key. */
    private static int ofGame(int key) {
        return areNumbers() ? OldKeys.toOld(key) : areSdl() ? SdlKeys.ofGlfw(key) : key;
    }

    /** @param event what the game asks its own with */
    boolean isOpen(Object... event) throws ReflectiveOperationException {
        return (boolean) matches.invoke(open.mapping, event);
    }

    boolean isOriginal(Object... event) throws ReflectiveOperationException {
        return (boolean) matches.invoke(original, event);
    }

    boolean isEdit(Object... event) throws ReflectiveOperationException {
        return edit.isThere && (boolean) matches.invoke(edit.mapping, event);
    }

    /** The screen the game shows; null when that is none. @param handler what hears of the keys, or the game itself */
    static Object screen(Object handler) throws ReflectiveOperationException {
        if (Names.is("game", handler.getClass().getName())) {
            return shown(handler);
        }
        for (Field field : handler.getClass().getDeclaredFields()) {
            if (Names.is("game", field.getType().getName())) {
                field.setAccessible(true);
                return shown(field.get(handler));
            }
        }
        return null;
    }

    /** Since 26.2 the game has a part of its own for what is on the screen. */
    private static Object shown(Object game) throws ReflectiveOperationException {
        if (Names.get("game.screen") != null) {
            return field(game.getClass(), "game.screen").get(game);
        }
        Object gui = field(game.getClass(), "game.gui").get(game);
        return field(gui.getClass(), "gui.screen").get(gui);
    }

    /** Whether the next key that is pressed is one somebody chooses in the game's controls. */
    static boolean areWaiting(Object screen) throws ReflectiveOperationException {
        for (Class<?> type = screen == null ? null : screen.getClass(); type != null; type = type.getSuperclass()) {
            for (Field selected : type.getDeclaredFields()) {
                if (Names.is("keys-screen.waiting", selected.getName())) {
                    selected.setAccessible(true);
                    return selected.get(screen) != null;
                }
            }
        }
        return false;
    }

    /** Whether a key may be part of what somebody writes: a letter, on any screen that could have a place for it. */
    static boolean isWriting(Object screen, int key) {
        for (Class<?> type = screen == null ? null : screen.getClass(); type != null; type = type.getSuperclass()) {
            // On these there is nothing to write.
            if (Names.is("title", type.getName()) || Names.is("pause", type.getName())) {
                return false;
            }
        }
        return isLetter(key) && screen != null;
    }

    static boolean isLetter(int key) {
        return key >= FIRST_LETTER && key <= LAST_LETTER || key >= FIRST_OF_PAD && key <= LAST_OF_PAD;
    }

    /** The rows of a language, with what our keys are called in it. */
    static Map<?, ?> named(Map<?, ?> rows) {
        Map<Object, Object> more = new HashMap<>(rows);
        // The game itself calls it kor_KR.
        boolean isKorean = String.valueOf(rows.get("language.code")).startsWith("ko");
        more.put(OPEN, isKorean ? "번역 설정 (길게 누르면 원문)" : "Translations (hold for the original)");
        more.put(ORIGINAL, isKorean ? "원문 보기" : "Show the original");
        more.put(EDIT, isKorean ? "번역 고치기" : "Edit translations");
        return more;
    }

    private boolean isNone(Object mapping) throws ReflectiveOperationException {
        return areNumbers() ? now(mapping).equals(key(NONE)) : (boolean) method(type, "key.none").invoke(mapping);
    }

    /** Whether there is a key at all that shows the original. */
    boolean areSet() throws ReflectiveOperationException {
        return !isNone(open.mapping) || !isNone(original);
    }

    /**
     * Puts the key for changing texts among the game's, or takes it away from there.
     *
     * @return whether it has come
     */
    boolean turn(boolean isEditing) throws ReflectiveOperationException {
        if (isEditing == edit.isThere) {
            return false;
        }
        edit.isThere = isEditing;
        List<Object> all = all();
        if (isEditing) {
            if (edit.mapping == null) {
                edit.mapping = make(EDIT, edit.first);
            } else {
                edit.set(last);
            }
            all.add(edit.mapping);
        } else {
            // The game goes on knowing it, and could take the key for it from another one.
            last = now(edit.mapping);
            edit.set(key(NONE));
            all.remove(edit.mapping);
        }
        all(all);
        return isEditing;
    }

    /** What the game has for one of ours now. */
    private static Object now(Object mapping) throws ReflectiveOperationException {
        return field(mapping.getClass(), "key.now").get(mapping);
    }

    /** What it has for another one. */
    private Object key(int code) throws ReflectiveOperationException {
        if (areNumbers()) {
            return ofGame(code);
        }
        // A key knows which kind of thing it is, and that kind makes the others.
        Object now = now(original);
        Object kind = method(now.getClass(), "key-code.kind").invoke(now);
        return method(kind.getClass(), "key-kind.of", int.class).invoke(kind, ofGame(code));
    }

    private static Class<?> kind(Object key) {
        return key instanceof Integer ? int.class : key.getClass();
    }

    /** "F7" is 296, and an empty name is no key. */
    private static int code(String name) {
        return name.matches("F([1-9]|1\\d|2[0-5])") ? F1 - 1 + Integer.parseInt(name.substring(1)) : NONE;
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

    /** @param parameters may be left out where no other method has the name */
    private static Method method(Class<?> of, String place, Class<?>... parameters) throws NoSuchMethodException {
        for (Method method : of.getMethods()) {
            if (Names.is(place, method.getName())
                    && (parameters.length == 0 || Arrays.equals(method.getParameterTypes(), parameters))) {
                method.setAccessible(true);
                return method;
            }
        }
        throw new NoSuchMethodException(of + " has no " + place);
    }

    /** One that is in our settings too. */
    final class Choice implements Hotkey {
        private final int usual;
        private final int first;
        /** The game's own; null as long as it has not been among them. */
        private Object mapping;
        private boolean isThere;

        /** @param first its name; null as long as it is the usual one */
        private Choice(int usual, String first) {
            this.usual = usual;
            this.first = first == null ? usual : code(first);
        }

        @Override
        public String name() {
            try {
                if (!isThere || isNone(mapping)) {
                    return null;
                }
                Object message = method(type, "key.says").invoke(mapping);
                // Named by a library of Mojang's, and so the same everywhere.
                return (String) (message instanceof String ? message : message.getClass().getMethod("getString").invoke(message));
            } catch (ReflectiveOperationException changed) {
                return null;
            }
        }

        /**
         * At the first start with a modpack its own keys go first: ours becomes the first up to F10 that nothing else is on,
         * or none. After that it is the player's.
         *
         * @return its name, which is empty for none
         */
        String settle() throws ReflectiveOperationException {
            int free = usual;
            while (free <= F10 && onSame() != null) {
                free++;
                set(key(free <= F10 ? free : NONE));
            }
            return free <= F10 ? "F" + (free - F1 + 1) : "";
        }

        @Override
        public String other() {
            try {
                Object other = name() == null ? null : onSame();
                return other == null ? null : GameLanguage.text((String) method(type, "key.name").invoke(other));
            } catch (ReflectiveOperationException changed) {
                return null;
            }
        }

        @Override
        public void change(int code) {
            try {
                Object key = key(code);
                if (Names.get("options.set-key") == null) {
                    set(key);
                    method(options.getClass(), "options.save").invoke(options);
                    return;
                }
                method(options.getClass(), "options.set-key", type, kind(key)).invoke(options, mapping, key);
                method(type, "key.reset").invoke(null);
            } catch (ReflectiveOperationException changed) {
                // It stays what it is, and the screen shows that.
            }
        }

        /** Another of the game's that the same key is for; null when there is none. */
        private Object onSame() throws ReflectiveOperationException {
            Method same = method(type, "key.same", type);
            // Since 1.21.9 these are among the others, though they count only together with F3.
            List<?> withF3 = Names.get("options.debug-keys") == null ? Collections.emptyList()
                    : Arrays.asList((Object[]) field(options.getClass(), "options.debug-keys").get(options));
            for (Object other : all()) {
                // The one for the screens shows the original as well.
                boolean isElse = other != mapping && !(this == open && other == original);
                if (isElse && (boolean) same.invoke(mapping, other) && !withF3.contains(other)) {
                    return other;
                }
            }
            return null;
        }

        private void set(Object key) throws ReflectiveOperationException {
            method(type, "key.set", kind(key)).invoke(mapping, key);
            method(type, "key.reset").invoke(null);
        }
    }
}
