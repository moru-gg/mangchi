package gg.moru.mangchi.typing;

import gg.moru.mangchi.core.Loader;
import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.screen.Entrance;
import java.lang.ref.WeakReference;
import java.util.function.BooleanSupplier;

/**
 * Korean in the game's text fields. The computer's input method has no part in it: every key comes as the Latin letter on
 * it, and here it becomes a part of a syllable. A field that we know has that syllable in it from its first key on. Any
 * other field gets it when it is done, as from an input method, and until then it stands beside it.
 *
 * <p>Everything here runs on the game's own thread, where it hears of keys.
 */
public final class Typing {
    private static final int RELEASED = 0;
    private static final int PRESSED = 1;
    private static final int BACKSPACE = 259;
    /** Goes on its way in the place of a character that is not to arrive. */
    public static final int NOTHING = -1;

    /** Where the syllable is that somebody is in the middle of. */
    private enum Place {
        NOWHERE,
        /** In a field that we know. */
        FIELD,
        /** At the end of a page, which is no field but lets us read what is on it. */
        PAGE,
        /** With us, until it is done. */
        BESIDE
    }

    private static BooleanSupplier isWanted = () -> false;
    private static Log log;
    /** What loads the game's classes; null before its first screen. */
    private static ClassLoader game;
    /** Something went wrong, or another mod does this. */
    private static boolean isBroken;
    private static final InputMethod inputMethod = new InputMethod();
    private static final SwitchKey switchKey = new SwitchKey();
    private static boolean isKorean;

    static final Syllable syllable = new Syllable();
    private static Place place = Place.NOWHERE;
    /** What the last letter was typed on, and what was there when its key went down. */
    private static WeakReference<Object> screen = new WeakReference<>(null);
    private static WeakReference<Object> pressed = new WeakReference<>(null);
    /** What the last key came by. */
    private static Hands hands;
    /** Whether we type ourselves. */
    private static boolean isOurs;
    /** Who seems to be waiting for the syllable beside him. Null when a key was for something else, and nothing shows. */
    private static Object waiting;
    /** Whether he is one of our own screens, which show it themselves. */
    private static boolean isOwn;
    /** Whether he has had a syllable already, since there was one beside him. */
    private static boolean hasOne;

    private Typing() {}

    /** @param isWanted whether the player wants it, asked with every key */
    public static void open(Log log, BooleanSupplier isWanted) {
        Typing.log = log;
        Typing.isWanted = isWanted;
        isBroken = false;
        isKorean = false;
        leave();
    }

    /** The first screen is there, and so is every mod. */
    static void begin(Loader loader, ClassLoader game) {
        try {
            Typing.game = game;
            String other = OtherMods.find(loader, game);
            if (other != null) {
                isBroken = true;
                log.info("leaves typing to " + other);
            }
            turned();
        } catch (Throwable problem) {
            stop(problem);
        }
    }

    /** Somebody has turned it on or off, or it has begun. */
    static void turned() {
        try {
            if (game != null && isOn()) {
                inputMethod.keepOff(game);
            } else if (game != null) {
                inputMethod.giveBack(game);
            }
        } catch (Throwable problem) {
            stop(problem);
        }
    }

    /** The game has asked the system to let somebody write. SDL gives the window its input method back for that. */
    public static void started() {
        inputMethod.isBack();
        turned();
    }

    /** @param key 0 for no other than the usual ones */
    static void choose(int key) {
        switchKey.choose(key);
    }

    private static boolean isOn() {
        return !isBroken && isWanted.getAsBoolean();
    }

    /** From now on it is as without us, for as long as the game runs. */
    static void stop(Throwable problem) {
        if (isBroken) {
            return;
        }
        isBroken = true;
        Known.lost();
        leave();
        log.warn("Korean is typed as the game does it by itself", problem);
        turned();
    }

    /** The syllable is done, or there is none any more. */
    private static void leave() {
        syllable.begin();
        Known.leave();
        if (place == Place.BESIDE) {
            show();
        }
        place = Place.NOWHERE;
        waiting = null;
    }

    /** The syllable is done, whatever it is. Where it stood beside a field, that gets it now. */
    private static void finish() {
        char done = place == Place.BESIDE ? syllable.now() : 0;
        leave();
        if (done == 0) {
            return;
        }
        try {
            // It is not for whatever has come up in the meantime.
            if (hands.screen() == screen.get()) {
                isOurs = true;
                hands.type(done);
            }
        } catch (Throwable problem) {
            stop(problem);
        } finally {
            isOurs = false;
        }
    }

    /** The mouse goes down somewhere, which may move the cursor. */
    public static void clicked() {
        finish();
    }

    /**
     * A key goes down or up, or stays down.
     *
     * @param key by the number of GLFW, or one of {@link SwitchKey}
     * @param isCommand whether Ctrl, Alt or the like is down with it
     * @return whether the game is not to hear of it
     */
    public static boolean key(Hands hands, int key, int action, boolean isShifted, boolean isCommand) {
        if (isOurs || action == RELEASED) {
            return false;
        }
        if (action == PRESSED) {
            Known.ready(null);
        }
        if (!isOn()) {
            return false;
        }
        Typing.hands = hands;
        turned();
        if (switchKey.is(key, isShifted)) {
            finish();
            if (action == PRESSED) {
                isKorean = !isKorean;
            }
            return switchKey.isSpace();
        }
        if (key == BACKSPACE && !isCommand && syllable.now() != 0 && (place != Place.BESIDE || waiting != null || isOwn)) {
            return back();
        }
        if (isCommand || !isForLetters(key)) {
            finish();
        }
        if (isKorean) {
            press();
        }
        return false;
    }

    /** Whether the last key that went down has come to a field, or may have. */
    public static boolean isInField(Object screen) throws ReflectiveOperationException {
        return screen != null && (Known.isReady(screen) || (Names.get("holder") == null ? Unknown.is(screen) : Unknown.on(screen) != null));
    }

    private static boolean isForLetters(int key) {
        return key >= 'A' && key <= 'Z' || key == 280 || key == 340 || key == 344;
    }

    private static void press() {
        try {
            Object open = hands.screen();
            if (open != pressed.get()) {
                pressed = new WeakReference<>(open);
            }
        } catch (Throwable problem) {
            stop(problem);
        }
    }

    /**
     * A character is on its way to the screen.
     *
     * @return the one that goes on
     */
    public static int typed(Hands hands, int character, boolean isShifted) {
        if (isOurs) {
            return character;
        }
        if (switchKey.isEaten(character)) {
            return NOTHING;
        }
        char letter = isKorean && isOn() ? Syllable.letter(character, isShifted) : 0;
        if (letter == 0) {
            finish();
            return character;
        }
        try {
            Typing.hands = hands;
            Object open = hands.screen();
            if (open != screen.get()) {
                screen = new WeakReference<>(open);
                leave();
            }
            // Nobody writes in the world, or with a key that has just opened something.
            return open == null || open != pressed.get() ? character : write(open, letter);
        } catch (Throwable problem) {
            stop(problem);
            return character;
        } finally {
            isOurs = false;
        }
    }

    private static int write(Object open, char letter) throws ReflectiveOperationException {
        String page = hands.page();
        if (page != null) {
            onPage(page, letter);
            return NOTHING;
        }
        if (!Known.isReady(open)) {
            if (place != Place.BESIDE) {
                leave();
                place = Place.BESIDE;
                waiting = hands.waiting();
                hasOne = false;
            }
            return beside(letter);
        }
        if (place == Place.BESIDE) {
            handOver();
        }
        place = Place.FIELD;
        return Known.send(letter);
    }

    /**
     * A field that we know has come up in the meantime. Where a whole syllable has done that, the field gets what was typed
     * behind it, key by key. Otherwise there was no field to write in, and the key until now was for something else: T, which
     * leads to a search.
     */
    private static void handOver() throws ReflectiveOperationException {
        String keys = hasOne ? syllable.keys() : "";
        leave();
        isOurs = true;
        for (int i = 0; i < keys.length(); i++) {
            hands.type(Known.send(keys.charAt(i)));
            Known.lost();
        }
        isOurs = false;
    }

    /** @return what of it is done */
    private static int beside(char letter) {
        char before = syllable.now();
        String all = syllable.type(letter);
        show();
        char done = !syllable.isInPlace() ? before : all.length() > 1 ? all.charAt(0) : 0;
        hasOne |= done != 0;
        return done == 0 ? NOTHING : done;
    }

    private static void show() {
        char now = syllable.now();
        isOwn = Entrance.composing(now == 0 ? "" : String.valueOf(now));
    }

    /** What is to be seen beside a field; nothing nearly always. Asked with every frame. */
    public static String held() {
        if (place != Place.BESIDE || waiting == null || isOwn) {
            return "";
        }
        try {
            if (hands.screen() != screen.get()) {
                leave();
                return "";
            }
        } catch (Throwable problem) {
            stop(problem);
            return "";
        }
        return String.valueOf(syllable.now());
    }

    /** Where the field is that this is beside, as {@link Unknown#place} says it. Null where nobody knows. */
    public static int[] place() {
        try {
            return waiting == null ? null : Unknown.place(waiting);
        } catch (Throwable problem) {
            stop(problem);
            return null;
        }
    }

    /** All of what a page does with a letter can be seen at once, and so can that it had no room for it. */
    private static void onPage(String page, char letter) throws ReflectiveOperationException {
        char before = syllable.now();
        if (before != 0 && !page.endsWith(String.valueOf(before))) {
            leave();
        }
        String all = syllable.type(letter);
        boolean isOver = syllable.isInPlace();
        String rest = isOver ? page.substring(0, page.length() - 1) : page;
        place = Place.PAGE;
        isOurs = true;
        if (isOver) {
            hands.back();
        }
        for (int i = 0; i < all.length(); i++) {
            hands.type(all.charAt(i));
        }
        String now = hands.page();
        if ((rest + all).equals(now)) {
            return;
        }
        leave();
        for (int i = 0; now != null && now.length() > rest.length() && i < all.length(); i++) {
            hands.back();
            now = hands.page();
        }
        if (now != null && isOver) {
            hands.type(before);
        }
    }

    /** The character has been everywhere. */
    public static void passed() {
        char lost = isOurs ? 0 : Known.lost();
        if (lost == 0) {
            return;
        }
        leave();
        try {
            if (Known.isOdd(screen.get())) {
                // It is in there all the same, as a letter that will not change.
                isOurs = true;
                hands.back();
                place = Place.BESIDE;
                waiting = screen.get();
                beside(lost);
            }
        } catch (Throwable problem) {
            stop(problem);
        } finally {
            isOurs = false;
        }
    }

    /** @return false when the whole letter goes, which the game does itself */
    private static boolean back() {
        try {
            if (hands.screen() != screen.get()) {
                leave();
                return false;
            }
            boolean isLeft = syllable.back();
            if (place == Place.BESIDE) {
                // The field has nothing of it yet.
                show();
                if (!isLeft) {
                    leave();
                }
                return true;
            }
            if (!isLeft) {
                leave();
                return false;
            }
            isOurs = true;
            if (place == Place.PAGE) {
                hands.back();
                hands.type(syllable.now());
            } else if (!Known.back(hands)) {
                leave();
                return false;
            }
            return true;
        } catch (Throwable problem) {
            stop(problem);
            return true;
        } finally {
            isOurs = false;
        }
    }
}
