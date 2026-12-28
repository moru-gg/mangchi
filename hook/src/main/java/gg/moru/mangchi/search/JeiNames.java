package gg.moru.mangchi.search;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;

/**
 * What JEI keeps the names of all things in, from 1.13 on, with ours beside it. That is a tree in some versions and Lucene
 * in others, and other mods put something else there, but all of them are asked in the same way.
 */
public final class JeiNames implements InvocationHandler {
    private final Object own;
    private final Index names;

    private JeiNames(Object own, Index names) {
        this.own = own;
        this.names = names;
    }

    /**
     * Called by JEI for each kind of text that it can look for.
     *
     * @param own what it will keep them in, or what makes that
     * @param type how JEI knows that
     * @param prefix what one has to type before them, which is nothing for names
     */
    public static Object beside(Object own, Class<?> type, char prefix) {
        return own == null || prefix != 0 ? own : around(own, type, new Index());
    }

    private static Object around(Object own, Class<?> type, Index names) {
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, new JeiNames(own, names));
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] arguments) throws Throwable {
        boolean isSearch = method.getName().equals("getSearchResults");
        Found found = isSearch ? new Found(arguments[1]) : null;
        Object result;
        try {
            result = method.invoke(own, isSearch && found.isConsumer() ? new Object[] {arguments[0], found} : arguments);
        } catch (InvocationTargetException itsOwn) {
            throw itsOwn.getCause();
        }
        switch (method.getName()) {
            case "put":
                names.add(arguments[1], (String) arguments[0]);
                return result;
            case "removeAll":
                names.removeAll((Collection<?>) arguments[0]);
                return result;
            case "build":
                return around(result, method.getReturnType(), names);
            case "getSearchResults":
                List<Object> more = new ArrayList<>();
                if (Search.find(names, (String) arguments[0], found.isNothing(), more::add)) {
                    found.accept(more);
                }
                return result;
            default:
                return result;
        }
    }

    /** Where JEI wants what is found: a set, or since 1.19 something that takes whole collections. */
    @SuppressWarnings("unchecked")
    private static final class Found implements Consumer<Collection<Object>> {
        private final Object to;
        private boolean isNothing = true;

        Found(Object to) {
            this.to = to;
        }

        boolean isConsumer() {
            return to instanceof Consumer;
        }

        boolean isNothing() {
            return isConsumer() ? isNothing : ((Collection<Object>) to).isEmpty();
        }

        @Override
        public void accept(Collection<Object> things) {
            isNothing &= things.isEmpty();
            if (isConsumer()) {
                ((Consumer<Collection<Object>>) to).accept(things);
            } else {
                ((Collection<Object>) to).addAll(things);
            }
        }
    }
}
