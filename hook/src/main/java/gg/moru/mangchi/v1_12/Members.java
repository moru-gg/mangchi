package gg.moru.mangchi.v1_12;

import gg.moru.mangchi.hook.Names;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** The members of the game's classes, by our names for them. No two of a class share one of its own. */
final class Members {
    private Members() {}

    static Field field(Class<?> of, String place) throws NoSuchFieldException {
        for (Field field : of.getDeclaredFields()) {
            if (Names.is(place, field.getName())) {
                field.setAccessible(true);
                return field;
            }
        }
        throw new NoSuchFieldException(of + " has no " + place);
    }

    static Method method(Class<?> of, String place) throws NoSuchMethodException {
        for (Method method : of.getDeclaredMethods()) {
            if (Names.is(place, method.getName())) {
                method.setAccessible(true);
                return method;
            }
        }
        throw new NoSuchMethodException(of + " has no " + place);
    }
}
