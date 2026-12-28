package gg.moru.mangchi.typing;

import gg.moru.mangchi.hook.Names;
import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.Set;

/**
 * The text fields that we know. Each of them says when a key has come to it, and asks here what to write and over which
 * letter. So the syllable stands in it from its first key on, as ordinary letters, and every key is one change: whatever
 * ends the text, Enter, a click or the screen being closed, finds all of it.
 */
public final class Known {
    /** In the place of a letter that is on its way: not a new one, but the last taken back. */
    private static final char BACK = 1;
    private static final Syllable syllable = Typing.syllable;

    /** The one that the last key has come to, and what was in it before the letter on that key. */
    private static Object ready;
    private static String before;
    /** Screens on which something is written into them by another way. */
    private static final Set<Class<?>> odd = new HashSet<>();

    /** Where the syllable is, or null: before {@code end}, as {@code shown}. */
    private static Object field;
    private static int end;
    private static char shown;
    /** All there is in the field with it. */
    private static String whole;

    /** The Korean letter that is on its way to a field; 0 for none. */
    private static char coming;
    /** What goes into the field in its place, and whether over the letter that is there. Null when there is nothing. */
    private static String text;
    private static boolean isOver;
    /** What the field is writing right now. Whoever hears of that may write elsewhere before it is done. */
    private static String writing;
    private static String contentBefore;
    private static int cursorBefore;
    private static int markBefore;
    private static boolean isWritten;

    private Known() {}

    /** @param isWaiting whether the field takes letters, now that a key has come to it */
    public static void here(Object box, boolean isWaiting) {
        if (isWaiting) {
            ready = box;
        }
    }

    /** @param box the one that takes the next letter; null for none until one says so */
    public static void ready(Object box) {
        ready = box;
    }

    static boolean isReady(Object screen) {
        return ready != null && !odd.contains(screen.getClass());
    }

    /** @return what goes on its way. Where it belongs the field says itself, in {@link #from}. */
    static char send(char letter) throws ReflectiveOperationException {
        before = content(ready);
        text = syllable.type(letter);
        isOver = syllable.isInPlace();
        coming = letter;
        return syllable.now();
    }

    /** @return the letter that no field has asked about; 0 when it is where it belongs */
    static char lost() {
        char letter = coming;
        coming = 0;
        text = null;
        writing = null;
        return letter;
    }

    /** Whether the letter has got into the field even so. That is how it goes on such a screen, from now on. */
    static boolean isOdd(Object screen) throws ReflectiveOperationException {
        return screen != null && before != null && !before.equals(content(ready)) && odd.add(screen.getClass());
    }

    /** Null for a field that is told what is in it, and doesn't know itself. */
    private static String content(Object box) throws ReflectiveOperationException {
        for (Class<?> type = box.getClass(); type != null; type = type.getSuperclass()) {
            for (String place : FieldRewriter.FIELDS) {
                String text = Names.get(place + ".text");
                if (text != null && Names.is(place, type.getName())) {
                    Field content = type.getDeclaredField(text);
                    content.setAccessible(true);
                    return (String) content.get(box);
                }
            }
        }
        return null;
    }

    static void leave() {
        field = null;
    }

    /**
     * A field is about to write something in the place of what is between its cursor and its mark.
     *
     * @param content what is in it
     * @return the mark to do it with
     */
    public static int from(Object box, String content, int cursor, int mark) {
        char letter = coming;
        if (letter == 0) {
            return mark;
        }
        coming = 0;
        contentBefore = content;
        cursorBefore = cursor;
        markBefore = mark;
        boolean isHere = box == field && cursor == end && mark == end
                && end > 0 && end <= content.length() && content.charAt(end - 1) == shown;
        if (letter == BACK && !isHere) {
            // Whatever is there now is for the game's own Backspace.
            text = "";
            return cursor;
        }
        if (!isHere) {
            syllable.begin();
            text = syllable.type(letter);
            isOver = false;
        }
        field = box;
        int from = isOver ? cursor - 1 : mark;
        int start = Math.min(cursor, from);
        end = start + text.length();
        whole = content.substring(0, start) + text + content.substring(Math.max(cursor, from));
        return from;
    }

    /** @return what the field writes */
    public static String text(String given) {
        if (text == null) {
            return given;
        }
        writing = text;
        text = null;
        return writing;
    }

    /**
     * The field has written, or not: it may be full, or take no such letters. Some have moved their cursor and their mark
     * all the same.
     *
     * @param content what is in it now; null where nobody can tell
     * @return where its cursor belongs
     */
    public static int cursor(Object box, String content, int cursor) {
        if (writing == null || box != field) {
            return cursor;
        }
        isWritten = cursor == end && (content == null || content.equals(whole));
        if (isWritten) {
            shown = syllable.now();
            return cursor;
        }
        syllable.begin();
        return isRefused(content) ? cursorBefore : cursor;
    }

    /** The same for its mark, asked after the cursor. */
    public static int mark(Object box, String content, int mark) {
        if (writing == null || box != field) {
            return mark;
        }
        writing = null;
        return !isWritten && isRefused(content) ? markBefore : mark;
    }

    private static boolean isRefused(String content) {
        return content == null || content.equals(contentBefore);
    }

    /** Has the field write the syllable once more, which is one key shorter now. @return whether it has */
    static boolean back(Hands hands) throws ReflectiveOperationException {
        coming = BACK;
        text = String.valueOf(syllable.now());
        isOver = true;
        isWritten = false;
        try {
            hands.type(syllable.now());
            return isWritten;
        } finally {
            lost();
        }
    }

    /** Whether a part of what is in a field ends with the syllable that is being written. */
    static boolean isLast(Object box, String part, int from) {
        return box == field && syllable.now() != 0 && from + part.length() == end && !part.isEmpty() && part.charAt(part.length() - 1) == shown;
    }

    /**
     * Where that syllable is in a text that is about to be drawn; -1 when it is not in it.
     *
     * @param isPart whether that may be a part of all there is in the field
     */
    static int at(String text, boolean isPart) {
        if (field == null || syllable.now() == 0 || text == null || text.isEmpty()) {
            return -1;
        }
        return text.equals(whole) ? end - 1 : isPart && whole.startsWith(text, end - text.length()) ? text.length() - 1 : -1;
    }
}
