package gg.moru.mangchi.typing;

import gg.moru.mangchi.hook.Names;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

/**
 * The text fields that we don't know. There is nothing to ask them, but the classes on a screen tell whether there may be
 * one: something there takes letters by itself, and not only to give them to a field of the game's.
 */
public final class Unknown {
    /** We know all the fields of these. */
    private static final String[] MAKERS = {"net.minecraft.", "dev.ftb.mods.ftblibrary.", "dev.emi.emi.", "me.shedaniel.rei."};
    /** What is in what else, at most. */
    private static final int DEPTH = 8;
    private static final Map<Class<?>, Boolean> types = new HashMap<>();

    private Unknown() {}

    /** The screen itself or what on it has the keyboard, whichever takes letters. Null for none. */
    static Object on(Object screen) throws ReflectiveOperationException {
        Class<?> holder = Names.type("holder", screen);
        // Where things are in slots, letters are for those, unless something else has the keyboard.
        Object one = Names.type("box", screen).isInstance(screen) ? focused(holder, screen) : screen;
        for (int i = 0; one != null && i < DEPTH; i++) {
            if (types.computeIfAbsent(one.getClass(), Unknown::takesLetters)) {
                return one;
            }
            one = focused(holder, one);
        }
        return null;
    }

    /** Where it is, as the game counts: its left edge, its upper and its lower one. Null where it doesn't say. */
    static int[] place(Object one) throws ReflectiveOperationException {
        if (Names.get("widget") == null || !Names.type("widget", one).isInstance(one)) {
            return null;
        }
        int top = number(one, "widget.top");
        return new int[] {number(one, "widget.left"), top, top + number(one, "widget.height")};
    }

    private static int number(Object widget, String place) throws ReflectiveOperationException {
        Field field = Names.type("widget", widget).getDeclaredField(Names.get(place));
        field.setAccessible(true);
        return field.getInt(widget);
    }

    /** The same for a screen until 1.12, which gets every letter itself. */
    public static boolean is(Object screen) {
        return types.computeIfAbsent(screen.getClass(), Unknown::takesLetters);
    }

    private static Object focused(Class<?> holder, Object one) throws ReflectiveOperationException {
        return holder.isInstance(one) ? holder.getMethod(Names.get("holder.focused")).invoke(one) : null;
    }

    private static boolean takesLetters(Class<?> type) {
        String typed = Names.get("listener.typed");
        boolean isTaking = typed == null && !isKnown(type.getName());
        try {
            for (Class<?> one = type; one != null && !isKnown(one.getName()); one = one.getSuperclass()) {
                for (Field field : one.getDeclaredFields()) {
                    if (isField(field.getType())) {
                        return false;
                    }
                }
                for (Method method : one.getDeclaredMethods()) {
                    isTaking |= method.getName().equals(typed) && method.getReturnType() == boolean.class;
                }
            }
            return isTaking;
        } catch (LinkageError missing) {
            // It is made for a mod that is not there.
            return false;
        }
    }

    private static boolean isField(Class<?> type) {
        for (Class<?> one = type; one != null; one = one.getSuperclass()) {
            if (Names.is("edit-box", one.getName()) || Names.is("edit-lines", one.getName())) {
                return true;
            }
        }
        return false;
    }

    private static boolean isKnown(String type) {
        for (String maker : MAKERS) {
            if (type.startsWith(maker)) {
                return true;
            }
        }
        return false;
    }
}
