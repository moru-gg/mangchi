package gg.moru.mangchi.font;

import gg.moru.mangchi.hook.Names;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.function.Predicate;

/** What the game keeps to itself. */
final class Members {
    private Members() {}

    /** The one thing of a kind that {@code owner} has. */
    static Object ofType(Object owner, String place) throws ReflectiveOperationException {
        return find(owner, place, field -> Names.is(place, field.getType().getName())).get(owner);
    }

    static Object get(Object owner, String place) throws ReflectiveOperationException {
        return field(owner, place).get(owner);
    }

    static Field field(Object owner, String place) throws NoSuchFieldException {
        return find(owner, place, field -> Names.is(place, field.getName()));
    }

    /** Calls what everybody can call. @param owner a class for what belongs to no object */
    static Object call(Object owner, String place, Object... values) throws ReflectiveOperationException {
        Class<?> type = owner instanceof Class ? (Class<?>) owner : owner.getClass();
        for (Method method : type.getMethods()) {
            if (Names.is(place, method.getName()) && method.getParameterCount() == values.length) {
                return method.invoke(owner, values);
            }
        }
        throw new NoSuchMethodException("the game has no " + place);
    }

    private static Field find(Object owner, String place, Predicate<Field> isIt) throws NoSuchFieldException {
        for (Class<?> type = owner.getClass(); type != null; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (isIt.test(field)) {
                    field.setAccessible(true);
                    return field;
                }
            }
        }
        throw new NoSuchFieldException("the game has no " + place);
    }
}
