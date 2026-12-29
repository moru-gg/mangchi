package gg.moru.mangchi.v1_12;

import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.text.GameLanguage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.regex.Pattern;

/**
 * An open book of Better Questing. Its boxes and buttons keep the string they were given, so each of them has to be given
 * its line once more when another language comes on. To lay the whole screen out anew would close what somebody has
 * opened in it. Called by its classes.
 */
public final class OldBook {
    static final String TRANSLATE = "translate";
    static final String SET = "setText";
    /** BQ Tweaker cuts a line here and has a picture between two pieces of it. */
    private static final Pattern PICTURE = Pattern.compile("\\{Embed\\}");

    private static final class Line {
        /** Null when it was put together out of several. */
        final String text;
        final Object[] values;
        final String shown;
        /** Which piece of the line it is; -1 for all of it. */
        final int piece;
        /** What it was put together out of, as far as the book has asked for that. */
        final List<Line> parts;
        /** When whoever has it has got it. */
        int since = time;

        Line(String text, Object[] values, String shown, int piece, List<Line> parts) {
            this.text = text;
            this.values = values;
            this.shown = shown;
            this.piece = piece;
            this.parts = parts;
        }
    }

    /** What was asked for last. Who is given a line gets it at once, or after a few others. */
    private static final Line[] LAST = new Line[64];
    /** By who has it. */
    private static final Map<Object, Line> LINES = new WeakHashMap<>();
    private static int next;
    /** How often another language has come on. */
    private static int time;
    private static Log log;

    private OldBook() {}

    static void start(Log log) {
        OldBook.log = log;
        GameLanguage.whenUsed(OldBook::turned);
    }

    private static synchronized void turned() {
        time++;
    }

    /** @return {@code shown}, which is what {@code text} is now */
    public static synchronized String said(String shown, String text, Object[] values) {
        LAST[next] = new Line(text, values, shown, -1, Collections.emptyList());
        next = (next + 1) % LAST.length;
        return shown;
    }

    /** A box or a button has got a text, perhaps one of those. */
    public static synchronized void given(Object keeper, String shown) {
        for (Line line : LAST) {
            // The same string, and not only one that says the same.
            if (line != null && line.shown == shown) {
                LINES.put(keeper, new Line(line.text, line.values, shown, -1, line.parts));
                return;
            }
        }
        List<Line> parts = new ArrayList<>();
        for (Line line : LAST) {
            if (line == null || line.shown == null || shown == null) {
                continue;
            }
            int piece = line.shown.length() > shown.length() ? Arrays.asList(PICTURE.split(line.shown)).indexOf(shown) : -1;
            if (piece >= 0) {
                LINES.put(keeper, new Line(line.text, line.values, shown, piece, line.parts));
                return;
            }
            if (find(shown, line.shown) >= 0) {
                parts.add(line);
            }
        }
        // The longest first: another one may be a word of it.
        parts.sort(Comparator.comparingInt((Line line) -> line.shown.length()).reversed());
        LINES.put(keeper, new Line(null, null, shown, -1, parts));
    }

    /** Where {@code part} stands in {@code text} as words of its own; -1 when it does not. */
    private static int find(String text, String part) {
        for (int at = part.isEmpty() ? -1 : text.indexOf(part); at >= 0; at = text.indexOf(part, at + 1)) {
            int end = at + part.length();
            // Behind that sign stands the letter of a colour.
            boolean isFirst = at == 0 || !Character.isLetterOrDigit(text.charAt(at - 1)) || at > 1 && text.charAt(at - 2) == '\u00a7';
            if (isFirst && (end == text.length() || !Character.isLetterOrDigit(text.charAt(end)))) {
                return at;
            }
        }
        return -1;
    }

    /** It is about to be drawn. */
    public static void drawn(Object keeper) {
        Line line;
        synchronized (OldBook.class) {
            line = LINES.get(keeper);
            if (line == null || line.since == time) {
                return;
            }
            line.since = time;
        }
        try {
            String now = line.shown;
            if (line.text != null) {
                now = now(keeper, line);
            } else {
                for (Line part : line.parts) {
                    int at = find(now, part.shown);
                    now = at < 0 ? now : now.substring(0, at) + now(keeper, part) + now.substring(at + part.shown.length());
                }
                now = OldRows.isOriginal() ? OldRows.parts(now) : now;
            }
            keeper.getClass().getMethod(SET, String.class).invoke(keeper, now);
            synchronized (OldBook.class) {
                // It has just been given that one, and this is what it says when the key is let go.
                LINES.put(keeper, line);
            }
        } catch (ReflectiveOperationException | RuntimeException problem) {
            log.warn("the quest book says what it said before", problem);
        }
    }

    /** What a line says in the language that is shown now. */
    private static String now(Object keeper, Line line) throws ReflectiveOperationException {
        Object[] values = line.values.clone();
        for (int i = 0; OldRows.isOriginal() && i < values.length; i++) {
            values[i] = values[i] instanceof String ? OldRows.parts((String) values[i]) : values[i];
        }
        String all = (String) Names.type("betterquesting-texts", keeper).getMethod(TRANSLATE, String.class, Object[].class).invoke(null, line.text, values);
        if (line.piece < 0) {
            return all;
        }
        String[] pieces = PICTURE.split(all);
        return line.piece < pieces.length ? pieces[line.piece] : line.shown;
    }
}
