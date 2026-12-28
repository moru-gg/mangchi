package gg.moru.mangchi.hook;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;

/** Makes the names the game has for files, as {@code create:lang/ko_kr.json}: with a constructor, or from 1.21 on by a method. */
public final class Locations {
    private static final Class<?>[] PARTS = {String.class, String.class};

    private final Class<?> type;
    /** Null when it is made in another way. */
    private final Executable make;

    /** @param type ResourceLocation, whatever it is called here */
    public Locations(Class<?> type) {
        this.type = type;
        make = find(type);
    }

    private static Executable find(Class<?> type) {
        for (Constructor<?> constructor : type.getConstructors()) {
            if (Arrays.equals(constructor.getParameterTypes(), PARTS)) {
                return constructor;
            }
        }
        for (Method method : type.getMethods()) {
            if (Modifier.isStatic(method.getModifiers()) && method.getReturnType() == type
                    && Arrays.equals(method.getParameterTypes(), PARTS)) {
                return method;
            }
        }
        return null;
    }

    public Object of(String namespace, String path) throws ReflectiveOperationException {
        if (make == null) {
            throw new NoSuchMethodException(type + " is made in another way");
        }
        return make instanceof Method
                ? ((Method) make).invoke(null, namespace, path)
                : ((Constructor<?>) make).newInstance(namespace, path);
    }
}
