package gg.moru.mangchi.text;

import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.hook.Names;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/** Finds the very string that a component of the game's has. What it says when it is asked is often a new one. */
final class Literals {
    private static volatile Log log;
    private static volatile boolean isOff;
    private static volatile Method contents;
    private static volatile Field text;
    /** The last one that was something else, for most components have a key. */
    private static volatile Class<?> other;

    private Literals() {}

    static void start(Log log) {
        Literals.log = log;
    }

    /** Null for one that has a key instead, or is made in another way. */
    static String in(Object component) {
        if (isOff || component == null) {
            return null;
        }
        try {
            Object own = component;
            if (Names.get("component.contents") != null) {
                if (contents == null || !contents.getDeclaringClass().isInstance(component)) {
                    contents = contents(component);
                }
                own = contents.invoke(component);
            }
            Class<?> type = own.getClass();
            if (type == other) {
                return null;
            }
            if (text == null || text.getDeclaringClass() != type) {
                String name = type.getName();
                if (!Names.is("literal", name) && !Names.is("text-component", name) && !Names.is("old-literal", name)) {
                    other = type;
                    return null;
                }
                text = text(type);
            }
            return (String) text.get(own);
        } catch (ReflectiveOperationException | RuntimeException problem) {
            isOff = true;
            log.warn("nobody can tell what a component says", problem);
            return null;
        }
    }

    private static Method contents(Object component) throws ReflectiveOperationException {
        for (Method method : Names.type("component", component).getMethods()) {
            if (Names.is("component.contents", method.getName()) && method.getParameterCount() == 0) {
                return method;
            }
        }
        throw new NoSuchMethodException("component.contents");
    }

    private static Field text(Class<?> type) throws NoSuchFieldException {
        for (Field field : type.getDeclaredFields()) {
            if (field.getType() == String.class && !Modifier.isStatic(field.getModifiers())) {
                field.setAccessible(true);
                return field;
            }
        }
        throw new NoSuchFieldException(type + " has no text");
    }
}
