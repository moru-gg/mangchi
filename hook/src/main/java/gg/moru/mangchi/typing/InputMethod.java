package gg.moru.mangchi.typing;

import java.lang.reflect.Method;

/**
 * Windows' input method on the game's window. While it is there it keeps the keys to itself until a syllable is done, and
 * in the world too. Without it each key comes as it is, the one between Korean and English among them. Other systems are
 * left alone: what theirs has put together comes as a finished letter, and stays one.
 */
final class InputMethod {
    /** What GLFW, SDL and LWJGL 2 call the kind of window they open. */
    private static final String[] WINDOWS = {"GLFW30", "SDL_app", "LWJGL"};
    /** Gives the window back the one it had. */
    private static final int DEFAULT = 0x10;
    /** Now and then a window gets its input method back, as when it is made anew for the whole screen. */
    private static final long LOOK_AGAIN = 2_000_000_000L;

    private final boolean isWindows = System.getProperty("os.name").startsWith("Windows");
    private Method find;
    private int convention;
    private boolean isOff;
    private long looked;

    /** Called with keys, which come where the window was made. Windows lets nobody else change it. */
    void keepOff(ClassLoader game) throws ReflectiveOperationException {
        if (isWindows && (!isOff || System.nanoTime() - looked > LOOK_AGAIN)) {
            isOff = true;
            looked = System.nanoTime();
            associate(game, 0);
        }
    }

    /** Somebody else has given the window one. */
    void isBack() {
        isOff = false;
    }

    void giveBack(ClassLoader game) throws ReflectiveOperationException {
        if (isOff) {
            isOff = false;
            associate(game, DEFAULT);
        }
    }

    /** Every window of the game's kind that this thread has. By JNA, which the game itself brings. */
    private void associate(ClassLoader game, int how) throws ReflectiveOperationException {
        int here = number(function(game, "kernel32", "GetCurrentThreadId"));
        Object next = function(game, "user32", "FindWindowExA");
        Object thread = function(game, "user32", "GetWindowThreadProcessId");
        Object associate = function(game, "imm32", "ImmAssociateContextEx");
        for (String kind : WINDOWS) {
            Object window = null;
            while ((window = pointer(next, null, window, kind, null)) != null) {
                if (number(thread, window, null) == here) {
                    number(associate, window, null, how);
                }
            }
        }
    }

    private Object function(ClassLoader game, String library, String name) throws ReflectiveOperationException {
        if (find == null) {
            Class<?> functions = Class.forName("com.sun.jna.Function", true, game);
            find = functions.getMethod("getFunction", String.class, String.class, int.class);
            // As Windows itself is called, which makes a difference with 32 bits.
            convention = functions.getField("ALT_CONVENTION").getInt(null);
        }
        return find.invoke(null, library, name, convention);
    }

    private static int number(Object function, Object... values) throws ReflectiveOperationException {
        return (int) function.getClass().getMethod("invokeInt", Object[].class).invoke(function, (Object) values);
    }

    private static Object pointer(Object function, Object... values) throws ReflectiveOperationException {
        return function.getClass().getMethod("invokePointer", Object[].class).invoke(function, (Object) values);
    }
}
