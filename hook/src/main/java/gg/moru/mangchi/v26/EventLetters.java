package gg.moru.mangchi.v26;

import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.screen.Entrance;
import gg.moru.mangchi.typing.Hands;
import gg.moru.mangchi.typing.SwitchKey;
import gg.moru.mangchi.typing.Typing;
import gg.moru.mangchi.ui.SdlKeys;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

/** Letters and keys as the game has them from 26.1 on: each is an object, and since 26.3 its numbers are SDL's. */
public final class EventLetters {
    private static final int RELEASED = 0;
    private static final int PRESSED = 1;
    private static final int BACKSPACE = 259;
    /** Between Korean and English, by SDL. */
    private static final int LANG1 = 144;
    /** No window has this one, so nothing comes of what happens in it. */
    private static final long ELSEWHERE = -1;

    private static final OfHandler HANDS = new OfHandler();
    /** Whether the last key had Shift with it: a letter doesn't say. */
    private static boolean isShifted;
    /** Whether the last letter is not to arrive. */
    private static boolean isNothing;

    private EventLetters() {}

    /** @return the letter that goes on its way to the screen */
    public static Object typed(Object handler, long window, Object event, int character) {
        int typed = Typing.typed(HANDS.of(handler, window), character, isShifted);
        isNothing = typed == Typing.NOTHING || Entrance.typed(typed);
        try {
            return typed == character || isNothing ? event : HANDS.letter(typed);
        } catch (ReflectiveOperationException changed) {
            return event;
        }
    }

    /** @return the window that letter is for */
    public static long window(long window) {
        return isNothing ? ELSEWHERE : window;
    }

    /** @return the window the key was pressed in, as far as the game knows */
    public static long key(Object handler, long window, int key, int scan, int action, int modifiers) {
        OfHandler hands = HANDS.of(handler, window);
        // What is held down with it: with SDL either Shift has a number, and either Ctrl, Alt and Super.
        isShifted = (modifiers & (hands.isSdl ? 0x3 : 1)) != 0;
        boolean isControl = (modifiers & (hands.isSdl ? 0xCC0 : 2 | 8)) != 0;
        boolean isAlt = (modifiers & (hands.isSdl ? 0x300 : 4)) != 0;
        int usual = hands.isSdl ? SdlKeys.toGlfw(key) : key;
        int known = !hands.isSdl ? SwitchKey.named(key, scan) : key == LANG1 ? SwitchKey.HANGUL : usual;
        boolean isOurs = Typing.key(hands, known, action, isShifted, isControl || isAlt)
                || Entrance.pressed(usual, action != RELEASED, isControl, isShifted, isAlt);
        return isOurs ? ELSEWHERE : window;
    }

    /** By what hears of the real keys. */
    private static final class OfHandler implements Hands {
        private boolean isSdl;
        private Object handler;
        private long window;
        private Method typed;
        private Method press;
        private Constructor<?> letter;
        private Object back;

        OfHandler of(Object handler, long window) {
            if (this.handler != handler) {
                this.handler = handler;
                isSdl = Names.get("sdl-keys") != null;
                typed = null;
                press = null;
                letter = null;
            }
            this.window = window;
            return this;
        }

        private Method method(String place, Class<?>... takes) throws ReflectiveOperationException {
            Method method = Names.type("key-events", handler).getDeclaredMethod(Names.get(place), takes);
            method.setAccessible(true);
            return method;
        }

        Object letter(int character) throws ReflectiveOperationException {
            if (letter == null) {
                letter = Names.type("letter-event", handler).getConstructor(int.class);
            }
            return letter.newInstance(character);
        }

        @Override
        public void type(char character) throws ReflectiveOperationException {
            if (typed == null) {
                typed = method("key-events.typed", long.class, Names.type("letter-event", handler));
            }
            typed.invoke(handler, window, letter(character));
        }

        @Override
        public void back() throws ReflectiveOperationException {
            if (press == null) {
                Class<?> event = Names.type("key-event", handler);
                back = event.getConstructor(int.class, int.class, int.class).newInstance(isSdl ? SdlKeys.ofGlfw(BACKSPACE) : BACKSPACE, 0, 0);
                press = method("key-events.press", long.class, int.class, event);
            }
            press.invoke(handler, window, PRESSED, back);
            press.invoke(handler, window, RELEASED, back);
        }

        @Override
        public Object screen() throws ReflectiveOperationException {
            return Entrance.screen(handler);
        }
    }
}
