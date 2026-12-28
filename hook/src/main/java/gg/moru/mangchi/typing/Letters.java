package gg.moru.mangchi.typing;

import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.screen.Entrance;
import java.lang.reflect.Method;

/** Letters and keys as GLFW gives them to the game from 1.13 on, until 26.1 made objects of them. */
public final class Letters {
    private static final int RELEASED = 0;
    private static final int PRESSED = 1;
    private static final int BACKSPACE = 259;
    /** Of the keys that are held down with another one: Shift, Ctrl or Super, and Alt. */
    private static final int SHIFT = 1;
    private static final int CONTROL = 2 | 8;
    private static final int ALT = 4;
    /** No window has this one, so nothing comes of what happens in it. */
    private static final long ELSEWHERE = -1;

    private static final OfHandler HANDS = new OfHandler();

    private Letters() {}

    /** @return the character that goes on its way to the screen */
    public static int typed(Object handler, long window, int character, int modifiers) {
        int typed = Typing.typed(HANDS.of(handler, window), character, (modifiers & SHIFT) != 0);
        return typed == Typing.NOTHING || Entrance.typed(typed) ? Typing.NOTHING : typed;
    }

    /** @return the window the character is for */
    public static long window(long window, int character) {
        return character == Typing.NOTHING ? ELSEWHERE : window;
    }

    /** @return the window the key was pressed in, as far as the game knows */
    public static long key(Object handler, long window, int key, int scan, int action, int modifiers) {
        boolean isShifted = (modifiers & SHIFT) != 0;
        boolean isOurs = Typing.key(HANDS.of(handler, window), SwitchKey.named(key, scan), action, isShifted, (modifiers & (CONTROL | ALT)) != 0)
                || Entrance.pressed(key, action != RELEASED, (modifiers & CONTROL) != 0, isShifted, (modifiers & ALT) != 0);
        return isOurs ? ELSEWHERE : window;
    }

    /** By what hears of the real keys. */
    private static final class OfHandler implements Hands {
        private Object handler;
        private long window;
        private Method typed;
        private Method press;

        Hands of(Object handler, long window) {
            if (this.handler != handler) {
                this.handler = handler;
                typed = null;
                press = null;
            }
            this.window = window;
            return this;
        }

        private Method method(String place, Class<?>... takes) throws ReflectiveOperationException {
            Method method = Names.type("keyboard", handler).getDeclaredMethod(Names.get(place), takes);
            method.setAccessible(true);
            return method;
        }

        @Override
        public void type(char letter) throws ReflectiveOperationException {
            if (typed == null) {
                typed = method("keyboard.typed", long.class, int.class, int.class);
            }
            typed.invoke(handler, window, (int) letter, 0);
        }

        @Override
        public void back() throws ReflectiveOperationException {
            if (press == null) {
                press = method("keyboard.press", long.class, int.class, int.class, int.class, int.class);
            }
            press.invoke(handler, window, BACKSPACE, 0, PRESSED, 0);
            press.invoke(handler, window, BACKSPACE, 0, RELEASED, 0);
        }

        @Override
        public Object screen() throws ReflectiveOperationException {
            return Entrance.screen(handler);
        }
    }
}
