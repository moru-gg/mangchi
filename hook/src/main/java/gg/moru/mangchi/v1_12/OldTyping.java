package gg.moru.mangchi.v1_12;

import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.screen.Entrance;
import gg.moru.mangchi.text.GameLanguage;
import gg.moru.mangchi.typing.Hands;
import gg.moru.mangchi.typing.Known;
import gg.moru.mangchi.typing.SwitchKey;
import gg.moru.mangchi.typing.Typing;
import gg.moru.mangchi.typing.Unknown;
import gg.moru.mangchi.ui.OldKeys;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Letters until 1.12. The game takes its keys one after the other, each with the letter on it, and this stands where it
 * asks LWJGL for the next one. What it did with the one before shows only then.
 */
public final class OldTyping implements Hands {
    private static final int PRESSED = 1;
    private static final int REPEATED = 2;
    private static final int BACKSPACE = 14;
    private static final int NO_KEY = 0;
    /** No screen has more fields than this. */
    private static final int FIELDS = 64;
    private static final int[] SHIFT = {42, 54};
    /** Ctrl, and the one with a window on it. */
    private static final int[] CONTROL = {29, 157, 219, 220};
    private static final int[] ALT = {56, 184};
    /** What Windows' key between Korean and English is for LWJGL, where it is a key of its own. */
    private static final int KANA = 112;

    private static OldTyping hands;
    private final Log log;

    private Class<?> keyboard;
    private Method next;
    private Method mouse;
    /** Null where LWJGL is another one than the game's own. Nothing can be changed there. */
    private Object event;
    /** As of the last key. The game comes only twenty times a second, and by then somebody has let go of it. */
    private boolean isShifted;
    /** Whether the game has a letter that nobody has asked about yet. */
    private boolean isOut;
    /** Of our own, for the screen that is just being asked to take it. */
    private boolean isAsking;
    private boolean isThere;

    /** The fields that are drawn in this frame, and those of the one before, which showed this screen. */
    private List<Object> drawn = new ArrayList<>();
    private List<Object> shown = new ArrayList<>();
    private WeakReference<Object> on = new WeakReference<>(null);

    private OldTyping(Log log) {
        this.log = log;
    }

    static void start(Log log) {
        hands = new OldTyping(log);
    }

    /** In the place of LWJGL's own. @return whether there is one more key */
    public static boolean next() throws ReflectiveOperationException {
        if (hands.isAsking) {
            boolean isThere = hands.isThere;
            hands.isThere = false;
            return isThere;
        }
        if (hands.next == null) {
            hands.open();
        }
        return hands.take();
    }

    /** The same for the mouse. While a screen takes a key of ours, what the mouse has done has to wait. */
    public static boolean nextOfMouse() throws ReflectiveOperationException {
        if (hands.isAsking) {
            return false;
        }
        if (hands.mouse == null) {
            hands.mouse = ofGame("org.lwjgl.input.Mouse").getMethod("next");
        }
        return (boolean) hands.mouse.invoke(null);
    }

    /** A field is drawn. Fields here take their keys and their letters at once, and can't say before that they will. */
    public static void drawn(Object box) {
        // Nobody says when a frame without a screen is over.
        if (hands.drawn.size() < FIELDS) {
            hands.drawn.add(box);
        }
    }

    /** A screen is drawn, with everything on it. */
    static void drawnAll(Object screen) {
        List<Object> oldest = hands.shown;
        hands.shown = hands.drawn;
        oldest.clear();
        hands.drawn = oldest;
        if (hands.on.get() != screen) {
            hands.on = new WeakReference<>(screen);
        }
    }

    /** The field that the next letter is for. An invisible one is drawn too, so it is here as soon as a key has led to it. */
    private Object field() throws ReflectiveOperationException {
        if (on.get() != screen()) {
            return null;
        }
        for (Object box : shown) {
            if (Members.field(Names.type("edit-box", box), "edit-box.is-focused").getBoolean(box)) {
                return box;
            }
        }
        return null;
    }

    private static Class<?> ofGame(String type) throws ClassNotFoundException {
        return Class.forName(type, true, GameLanguage.game().getClass().getClassLoader());
    }

    private void open() throws ReflectiveOperationException {
        keyboard = ofGame("org.lwjgl.input.Keyboard");
        next = keyboard.getMethod("next");
        try {
            Field current = keyboard.getDeclaredField("current_event");
            current.setAccessible(true);
            Object event = current.get(null);
            of(event, "character");
            of(event, "key");
            of(event, "state");
            this.event = event;
        } catch (ReflectiveOperationException another) {
            giveUp(another);
        }
    }

    private boolean take() throws ReflectiveOperationException {
        boolean isThere;
        do {
            if (isOut) {
                // The one before has been everywhere.
                isOut = false;
                Typing.passed();
            }
            isThere = (boolean) next.invoke(null);
        } while (isThere && !isForGame());
        if (!isThere) {
            isShifted = isDown(SHIFT);
        }
        return isThere;
    }

    private boolean isForGame() {
        try {
            return event == null || goesOn();
        } catch (ReflectiveOperationException changed) {
            giveUp(changed);
            return true;
        }
    }

    private void giveUp(ReflectiveOperationException changed) {
        event = null;
        log.warn("Korean is typed as the game does it by itself", changed);
    }

    /** @return whether the game is to have the key that has just come */
    private boolean goesOn() throws ReflectiveOperationException {
        int key = (int) ask("getEventKey");
        boolean isDown = (boolean) ask("getEventKeyState");
        char letter = (char) ask("getEventCharacter");
        if (key == SHIFT[0] || key == SHIFT[1]) {
            isShifted = isDown;
        }
        if (key != NO_KEY && isDown) {
            int action = (boolean) ask("isRepeatEvent") ? REPEATED : PRESSED;
            if (Typing.key(this, key == KANA ? SwitchKey.HANGUL : OldKeys.toNew(key), action, isShifted, isDown(CONTROL) || isDown(ALT))) {
                return false;
            }
        }
        boolean isOurs = key != NO_KEY && Entrance.pressed(OldKeys.toNew(key), isDown, isDown(CONTROL), isShifted, isDown(ALT));
        // As the game sees it: without a key it is a letter that somebody has put together out of several.
        if (letter < ' ' || key != NO_KEY && !isDown) {
            return !isOurs;
        }
        boolean isOver = Entrance.isOver();
        Known.ready(isOver ? null : field());
        int typed = Typing.typed(this, letter, isShifted);
        if (isOver) {
            if (typed != Typing.NOTHING) {
                Entrance.typed(typed);
            }
            return false;
        }
        if (typed != letter) {
            // The key may be for something, whatever becomes of its letter.
            set(key, typed == Typing.NOTHING ? 0 : (char) typed, isDown);
        }
        isOut = true;
        return true;
    }

    private Object ask(String what) throws ReflectiveOperationException {
        return keyboard.getMethod(what).invoke(null);
    }

    private boolean isDown(int... keys) throws ReflectiveOperationException {
        Method isDown = keyboard.getMethod("isKeyDown", int.class);
        for (int key : keys) {
            if ((boolean) isDown.invoke(null, key)) {
                return true;
            }
        }
        return false;
    }

    private void set(int key, char letter, boolean isDown) throws ReflectiveOperationException {
        of(event, "key").setInt(event, key);
        of(event, "character").setInt(event, letter);
        of(event, "state").setBoolean(event, isDown);
    }

    private static Field of(Object event, String name) throws NoSuchFieldException {
        Field field = event.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    /** Signs and books, which write at the end of a line, of a page or of a title. */
    @Override
    public String page() throws ReflectiveOperationException {
        Object screen = Entrance.isOver() ? null : screen();
        for (Class<?> type = screen == null ? null : screen.getClass(); type != null; type = type.getSuperclass()) {
            if (Names.is("old-sign", type.getName())) {
                Object block = Members.field(type, "old-sign.block").get(screen);
                Object[] lines = (Object[]) Members.field(Names.type("old-sign-block", screen), "old-sign-block.lines").get(block);
                Object line = lines[Members.field(type, "old-sign.line").getInt(screen)];
                return (String) Names.type("old-text", screen).getMethod(Names.get("old-text.all")).invoke(line);
            }
            if (Names.is("old-book", type.getName())) {
                boolean isTitle = Members.field(type, "old-book.is-signing").getBoolean(screen);
                return (String) (isTitle ? Members.field(type, "old-book.title").get(screen) : Members.method(type, "old-book.page").invoke(screen));
            }
        }
        return null;
    }

    /** Where somebody writes, a key that is held down goes on writing. In all other places it is one key. */
    @Override
    public Object waiting() throws ReflectiveOperationException {
        return (boolean) ask("areRepeatEventsEnabled") && Unknown.is(screen()) ? screen() : null;
    }

    @Override
    public Object screen() throws ReflectiveOperationException {
        return Entrance.screen(GameLanguage.game());
    }

    @Override
    public void type(char letter) throws ReflectiveOperationException {
        if (!Entrance.typed(letter)) {
            press(NO_KEY, letter);
        }
    }

    @Override
    public void back() throws ReflectiveOperationException {
        press(BACKSPACE, '\b');
    }

    /** Has the screen take one key of ours, and after that the one it has come for is there again. */
    private void press(int key, char letter) throws ReflectiveOperationException {
        Object screen = screen();
        int lastKey = (int) ask("getEventKey");
        char lastLetter = (char) ask("getEventCharacter");
        boolean wasDown = (boolean) ask("getEventKeyState");
        set(key, letter, true);
        isAsking = true;
        isThere = true;
        try {
            Members.method(Names.type("old-screen", screen), "old-screen.input").invoke(screen);
        } finally {
            isAsking = false;
            set(lastKey, lastLetter, wasDown);
        }
    }
}
