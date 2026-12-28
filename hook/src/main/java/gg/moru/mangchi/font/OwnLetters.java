package gg.moru.mangchi.font;

import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.hook.Names;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * The letters of the player's font, as one more of those things that the game asks for a letter one after the other. The game reads
 * the file itself, as it does for a resource pack that has a font. Around that is this one, so that a letter with something wrong is
 * only one that this font doesn't have, and the game asks the next.
 */
final class OwnLetters implements InvocationHandler, Way.Letters {
    /** The game's own TrueTypeGlyphProvider. */
    private final Object letters;
    private final Log log;
    /** What the game gets for one: a GlyphProvider. */
    final Object forGame;
    private boolean isClosed;
    private boolean isTold;

    OwnLetters(Object letters, Log log) throws ClassNotFoundException {
        this.letters = letters;
        this.log = log;
        Class<?> type = Names.type("letters", letters);
        forGame = Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, this);
    }

    @Override
    public synchronized Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        if (method.getDeclaringClass() == Object.class) {
            return method.getName().equals("equals") ? (Object) (proxy == args[0]) : method.invoke(this, args);
        }
        if (method.getReturnType() == void.class) {
            // More than one of the game's fonts has it, and each closes what it has.
            close();
            return null;
        }
        if (isClosed && args != null) {
            return null;
        }
        try {
            return method.invoke(letters, args);
        } catch (InvocationTargetException problem) {
            if (args == null) {
                throw problem.getCause();
            }
            if (!isTold) {
                isTold = true;
                log.warn("a letter stays as the game has it", problem.getCause());
            }
            return null;
        }
    }

    @Override
    public synchronized void close() {
        if (!isClosed) {
            isClosed = true;
            try {
                ((AutoCloseable) letters).close();
            } catch (Exception problem) {
                log.warn("a font stays in memory", problem);
            }
        }
    }
}
