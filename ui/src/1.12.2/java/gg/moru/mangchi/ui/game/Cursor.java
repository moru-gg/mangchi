package gg.moru.mangchi.ui.game;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.function.DoubleConsumer;
import org.lwjgl.input.Mouse;

/**
 * The mouse while ours lies over a screen of the game. The game and its mods ask LWJGL 2 at any time where it is and how far
 * its wheel was turned, and LWJGL asks the system. This stands between those two. Places are counted from below.
 */
final class Cursor implements InvocationHandler {
    /** How much LWJGL keeps of everything that the mouse does, and where in it is how far the wheel was turned. */
    private static final int EVENT = 22;
    private static final int WHEEL = 10;
    private static final double LINE = 120;

    private final DoubleConsumer wheel;
    private final Field asked;
    private final Object system;
    private int x = Mouse.getX();
    private int y = Mouse.getY();
    /** Where the game had it as it drew its screen last. */
    private int drawnX = x;
    private int drawnY = y;
    private boolean isHeld;

    /** @param wheel gets how far that is turned; up is more than 0 */
    Cursor(DoubleConsumer wheel) {
        this.wheel = wheel;
        try {
            asked = Mouse.class.getDeclaredField("implementation");
            asked.setAccessible(true);
            system = asked.get(null);
            asked.set(null, Proxy.newProxyInstance(asked.getType().getClassLoader(), new Class<?>[] {asked.getType()}, this));
        } catch (ReflectiveOperationException another) {
            throw new IllegalStateException(another);
        }
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] arguments) throws Throwable {
        boolean isReading = method.getName().equals("readMouse");
        int from = isReading ? ((ByteBuffer) arguments[0]).position() : 0;
        Object answer;
        try {
            answer = method.invoke(system, arguments);
        } catch (InvocationTargetException problem) {
            throw problem.getCause();
        }
        if (isReading) {
            read((ByteBuffer) arguments[0], from);
        } else if (method.getName().equals("pollMouse")) {
            poll((IntBuffer) arguments[0]);
        }
        return answer;
    }

    private void read(ByteBuffer events, int from) {
        for (int at = from; at + EVENT <= events.position(); at += EVENT) {
            int turned = events.getInt(at + WHEEL);
            if (turned != 0) {
                wheel.accept(turned / LINE);
                events.putInt(at + WHEEL, 0);
            }
        }
    }

    /** @param now where it is, and how far the wheel was turned */
    private void poll(IntBuffer now) {
        x = now.get(0);
        y = now.get(1);
        if (isHeld) {
            now.put(0, drawnX).put(1, drawnY);
        }
        now.put(2, 0);
    }

    int x() {
        return x;
    }

    int y() {
        return y;
    }

    /** The game draws its screen, with the mouse where that has it. */
    void drawn() {
        if (!isHeld) {
            drawnX = Mouse.getX();
            drawnY = Mouse.getY();
        }
    }

    void hold(boolean isHeld) {
        this.isHeld = isHeld;
    }

    void giveBack() {
        try {
            asked.set(null, system);
        } catch (IllegalAccessException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
