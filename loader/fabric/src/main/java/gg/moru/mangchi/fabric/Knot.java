package gg.moru.mangchi.fabric;

import gg.moru.mangchi.hook.Rewriting;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;

/**
 * The class loader of Fabric and Quilt. It hands every class to one Mixin transformer and defines what comes
 * back; there is no place in it for anyone else. So we stand in front of that transformer.
 */
final class Knot {
    private Knot() {}

    static void show(Rewriting rewriting) throws ReflectiveOperationException {
        Object delegate = field(Knot.class.getClassLoader(), "delegate");
        Field place = delegate.getClass().getDeclaredField("mixinTransformer");
        place.setAccessible(true);
        Object mixin = place.get(delegate);
        Class<?> transformer = place.getType();
        place.set(delegate, Proxy.newProxyInstance(
                transformer.getClassLoader(), new Class<?>[] {transformer}, (proxy, method, args) -> {
                    Object result;
                    try {
                        result = method.invoke(mixin, args);
                    } catch (InvocationTargetException thrown) {
                        throw thrown.getCause();
                    }
                    if (!method.getName().equals("transformClassBytes")) {
                        return result;
                    }
                    String name = ((String) args[0]).replace('.', '/');
                    return Rewriting.isOwn(name) ? result : rewriting.rewrite(name, (byte[]) result);
                }));
    }

    private static Object field(Object of, String name) throws ReflectiveOperationException {
        Field field = of.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(of);
    }
}
