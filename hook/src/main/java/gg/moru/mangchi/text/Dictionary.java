package gg.moru.mangchi.text;

import gg.moru.mangchi.core.Phrase;
import gg.moru.mangchi.core.SourceHash;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What the files of the modpack say, for a text that a mod has read out of one in its own way: nothing is left of it but
 * what it says. So it is known by that, wherever it is drawn. One word alone means many things and may be somebody's name,
 * so this is for a few words and for sentences only.
 *
 * <p>The game asks for each text it draws, and most are nothing of ours. Those are remembered by what they say.
 */
final class Dictionary {
    private static final int SHORTEST = 5;
    private static final int KEPT = 8192;
    /** Between them stands the letter of a colour. */
    static final char COLOR = '\u00a7';
    private static final char COLOR_IN_FILES = '&';
    private static final String COLORS = "0123456789abcdefklmnorABCDEFKLMNOR";
    /**
     * With a space beside it, one of these stands between two things that a mod has put into one line. A colon does so too,
     * but as often between somebody and what he says.
     */
    private static final String BETWEEN = "-|/()[]\u2013\u2014\u2022\u00b7";
    /** In how many places a line is taken apart, for nobody writes more of them than that. */
    private static final int PARTED = 6;

    /** The hashes of the English, each at the place it gives itself or behind that, and the translations at the same. */
    private final long[] hashes;
    private final String[] translations;
    /** Whether anybody wants to see those. Which texts are ours it knows in any case. */
    private final boolean isShown;
    /** Whether they are in Korean, or have kana in them: a text with such a letter is in that language already. */
    private final boolean isKorean;
    private final boolean isJapanese;

    /** Each has two places, so that two texts of the same frame do not drive each other out. */
    private final String[] others = new String[KEPT];
    private final Map<String, String> known = new ConcurrentHashMap<>();
    /** What is looked for goes in here as the bytes that are hashed, on the thread that draws. */
    private final ByteBuffer bytes = room(Origin.LONGEST);

    /** @param rows all of a language that are ours, by their keys */
    Dictionary(Map<String, String> rows, boolean isShown) {
        this.isShown = isShown;
        int count = 0;
        for (String key : rows.keySet()) {
            count += key.startsWith(Source.OF_MODPACK) ? 1 : 0;
        }
        int size = count == 0 ? 0 : Integer.highestOneBit(count) * 4;
        hashes = new long[size];
        translations = new String[size];
        boolean isKorean = false;
        boolean isJapanese = false;
        for (Map.Entry<String, String> row : rows.entrySet()) {
            if (!row.getKey().startsWith(Source.OF_MODPACK)) {
                continue;
            }
            String name = row.getKey().substring(Source.OF_MODPACK.length());
            long hash;
            try {
                hash = Long.parseUnsignedLong(name, 16);
            } catch (NumberFormatException noHash) {
                continue;
            }
            if (Named.has(name)) {
                continue;
            }
            int place = (int) hash & size - 1;
            while (translations[place] != null) {
                place = place + 1 & size - 1;
            }
            hashes[place] = hash;
            translations[place] = row.getValue();
            isKorean |= has(row.getValue(), '\uac00', '\ud7a3');
            isJapanese |= has(row.getValue(), '\u3041', '\u30ff');
        }
        this.isKorean = isKorean;
        this.isJapanese = isJapanese && !isKorean;
    }

    private static ByteBuffer room(int length) {
        return ByteBuffer.allocate(3 * length).order(ByteOrder.LITTLE_ENDIAN);
    }

    private static boolean has(String text, char first, char last) {
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) >= first && text.charAt(i) <= last) {
                return true;
            }
        }
        return false;
    }

    /** What {@code text} says in this language; the same string where nobody knows. */
    String shown(String text) {
        return isShown ? translated(text) : text;
    }

    private String translated(String text) {
        if (hashes.length == 0 || text.length() < SHORTEST) {
            return text;
        }
        int hash = text.hashCode();
        int place = (hash ^ hash >>> 13) & KEPT - 2;
        if (isOther(place, text, hash) || isOther(place + 1, text, hash)) {
            return text;
        }
        String shown = known.get(text);
        if (shown != null) {
            return shown;
        }
        shown = look(text);
        if (shown == null) {
            others[place + 1] = others[place];
            others[place] = text;
            return text;
        }
        if (known.size() >= KEPT) {
            known.clear();
        }
        known.put(text, shown);
        return shown;
    }

    boolean isEmpty() {
        return hashes.length == 0;
    }

    /** What was drawn of late and is ours, as its file has it but for what a mod has put around it. */
    Set<String> seen() {
        return known.keySet();
    }

    /** Whether it would say something else. Of what nobody draws at the moment, nothing is remembered. */
    boolean knows(String text) {
        return hashes.length > 0 && text.length() >= SHORTEST && (Drawn.isHere() ? translated(text) != text : look(text) != null);
    }

    /** Null for what is not ours. */
    private String look(String text) {
        String shown = null;
        if (Named.isOne(text)) {
            return null;
        } else if (text.length() > Origin.LONGEST) {
            // A whole story, of which a file has each line.
            shown = text.indexOf('\n') < 0 ? null : byLines(text);
        } else if (Phrase.isOne(text)) {
            shown = isTranslated(text) ? null : find(text);
            shown = shown == null ? byParts(text) : shown;
        }
        return text.equals(shown) ? null : shown;
    }

    private boolean isOther(int place, String text, int hash) {
        String other = others[place];
        return other == text || other != null && other.hashCode() == hash && other.equals(text);
    }

    /** Whether it is in this language already. */
    boolean isTranslated(String text) {
        return isKorean && has(text, '\uac00', '\ud7a3') || isJapanese && has(text, '\u3041', '\u30ff');
    }

    /** As it is, or with what a mod has put around it: colours, spaces, a dash in front. */
    private String find(String text) {
        int length = text.length();
        int from = 0;
        while (from < length && Character.isWhitespace(text.charAt(from))) {
            from++;
        }
        int to = length;
        while (to > from && Character.isWhitespace(text.charAt(to - 1))) {
            to--;
        }
        // The file may have a colour in front too, and the mod another before that.
        int end = withoutColors(text, from, to);
        for (int start = from; ; start = afterColor(text, start, to)) {
            String shown = around(text, start, to);
            if (shown == null && end < to) {
                shown = around(text, start, end);
            }
            if (shown != null) {
                return shown;
            }
            if (afterColor(text, start, to) == start) {
                from = start;
                to = end;
                break;
            }
        }
        if (text.indexOf('\n', from) >= 0 && text.indexOf('\n', from) < to) {
            String shown = unwrapped(text, from, to);
            shown = shown == null ? byLines(text) : shown;
            if (shown != null) {
                return shown;
            }
        }
        return hasColor(text, from, to) ? Runs.ofColors(text, from, to, this) : withoutSigns(text, from, to);
    }

    /** {@code - Kill a dragon}, {@code [Kill a dragon]} and {@code Kill a dragon:} are all the same text. */
    private String withoutSigns(String text, int from, int to) {
        int start = from;
        while (start < to && !Character.isLetterOrDigit(text.charAt(start))) {
            start++;
        }
        int end = to;
        while (end > start && !Character.isLetterOrDigit(text.charAt(end - 1))) {
            end--;
        }
        String shown = start > from ? around(text, start, to) : null;
        shown = shown == null && end < to ? around(text, start, end) : shown;
        return shown == null && start > from && end < to ? around(text, from, end) : shown;
    }

    /** A mod has put the breaks where the spaces were, for a line has so many letters. */
    private String unwrapped(String text, int from, int to) {
        String shown = of(hash(text, from, to, COLOR, ' '));
        return shown == null ? null : text.substring(0, from) + shown + text.substring(to);
    }

    /** Each line that is a text by itself. A mod has put them together. */
    private String byLines(String text) {
        StringBuilder all = new StringBuilder(text.length() + 16);
        boolean isKnown = false;
        for (int from = 0; from <= text.length(); ) {
            int end = text.indexOf('\n', from);
            end = end < 0 ? text.length() : end;
            String line = text.substring(from, end);
            String shown = translated(line);
            isKnown |= shown != line;
            all.append(shown);
            if (end < text.length()) {
                all.append('\n');
            }
            from = end + 1;
        }
        return isKnown ? all.toString() : null;
    }

    /** {@code Advancements - Age of Power}, {@code [2/5] Kill a dragon (daily)}: what of a line is ours, or null for nothing. */
    private String byParts(String text) {
        // Before each part, and behind the last one.
        int[] places = new int[PARTED + 2];
        int count = 1;
        places[0] = -1;
        for (int i = 1; i + 1 < text.length() && count <= PARTED; i++) {
            if (BETWEEN.indexOf(text.charAt(i)) >= 0 && (isBlank(text.charAt(i - 1)) || isBlank(text.charAt(i + 1)))) {
                places[count++] = i;
            }
        }
        if (count == 1) {
            return null;
        }
        places[count] = text.length();
        StringBuilder all = null;
        int done = 0;
        for (int first = 0; first < count; first++) {
            // What a file has as one may have such a sign in it as well.
            for (int behind = first == 0 ? count - 1 : count; behind > first; behind--) {
                String shown = part(text, places[first] + 1, places[behind]);
                if (shown != null) {
                    all = (all == null ? new StringBuilder(text.length() + 16) : all).append(text, done, places[first] + 1).append(shown);
                    done = places[behind];
                    first = behind - 1;
                    break;
                }
            }
        }
        return all == null ? null : all.append(text, done, text.length()).toString();
    }

    /** This part of {@code text} if it is one of ours, whatever colours and spaces are around it, or null. */
    private String part(String text, int from, int to) {
        int start = from;
        while (start < to && Character.isWhitespace(text.charAt(start))) {
            start++;
        }
        int end = withoutColors(text, start, to);
        while (true) {
            int space = text.indexOf(' ', start);
            if (space < 0 || space >= end) {
                return null;
            }
            String shown = between(text, start, end);
            if (shown != null && Phrase.isOne(text.substring(start, end))) {
                return text.substring(from, start) + shown + text.substring(end, to);
            }
            int next = afterColor(text, start, end);
            if (next == start) {
                return null;
            }
            start = next;
        }
    }

    private static boolean isBlank(char c) {
        return c == COLOR || Character.isWhitespace(c);
    }

    /** {@code text} with the translation of what is between these two places, or null. */
    private String around(String text, int from, int to) {
        String shown = between(text, from, to);
        return shown == null || from == 0 && to == text.length() ? shown : text.substring(0, from) + shown + text.substring(to);
    }

    /** The translation of a text in several pieces that are put together here, or null. */
    String whole(StringBuilder text) {
        int from = 0;
        while (from < text.length() && Character.isWhitespace(text.charAt(from))) {
            from++;
        }
        int to = text.length();
        while (to > from && Character.isWhitespace(text.charAt(to - 1))) {
            to--;
        }
        String shown = !isShown || hashes.length == 0 || to - from < SHORTEST ? null : between(text, from, to);
        String all = shown == null ? null : text.toString();
        return all == null || !Phrase.isOne(all) ? null : all.substring(0, from) + shown + all.substring(to);
    }

    /** The translation of a part of {@code text}, or null. */
    String between(CharSequence text, int from, int to) {
        String shown = of(hash(text, from, to, COLOR, '\n'));
        if (shown != null || !hasColor(text, from, to)) {
            return shown;
        }
        // Few files have the sign itself in them, and the mod puts it there.
        shown = of(hash(text, from, to, COLOR_IN_FILES, '\n'));
        if (shown == null) {
            return null;
        }
        StringBuilder all = new StringBuilder(shown);
        for (int i = 0; i + 1 < all.length(); i++) {
            if (all.charAt(i) == COLOR_IN_FILES && COLORS.indexOf(all.charAt(i + 1)) >= 0) {
                all.setCharAt(i, COLOR);
            }
        }
        return all.toString();
    }

    private String of(long hash) {
        int place = (int) hash & hashes.length - 1;
        while (translations[place] != null) {
            if (hashes[place] == hash) {
                return translations[place];
            }
            place = place + 1 & hashes.length - 1;
        }
        return null;
    }

    /**
     * The same as {@link SourceHash#of(String)} for a part of a text, without making anything.
     *
     * @param color what stands for the sign before a colour
     * @param newLine what stands for the end of a line
     */
    private long hash(CharSequence text, int from, int to, char color, char newLine) {
        ByteBuffer bytes = Drawn.isHere() ? this.bytes : room(to - from);
        bytes.clear();
        for (int i = from; i < to; i++) {
            char c = text.charAt(i);
            c = c == COLOR ? color : c == '\n' ? newLine : c;
            if (c < 0x80) {
                bytes.put((byte) c);
            } else if (c < 0x800) {
                bytes.put((byte) (0xc0 | c >> 6)).put((byte) (0x80 | c & 0x3f));
            } else if (!Character.isSurrogate(c)) {
                bytes.put((byte) (0xe0 | c >> 12)).put((byte) (0x80 | c >> 6 & 0x3f)).put((byte) (0x80 | c & 0x3f));
            } else if (Character.isHighSurrogate(c) && i + 1 < to && Character.isLowSurrogate(text.charAt(i + 1))) {
                int both = Character.toCodePoint(c, text.charAt(++i));
                bytes.put((byte) (0xf0 | both >> 18)).put((byte) (0x80 | both >> 12 & 0x3f))
                        .put((byte) (0x80 | both >> 6 & 0x3f)).put((byte) (0x80 | both & 0x3f));
            } else {
                bytes.put((byte) '?');
            }
        }
        return SourceHash.of(bytes, bytes.position());
    }

    static boolean hasColor(CharSequence text, int from, int to) {
        for (int i = from; i < to; i++) {
            if (text.charAt(i) == COLOR) {
                return true;
            }
        }
        return false;
    }

    /** Behind the colour that begins at {@code from} and the spaces after it, or there itself when there is none. */
    private static int afterColor(String text, int from, int to) {
        if (from + 1 >= to || text.charAt(from) != COLOR) {
            return from;
        }
        int at = from + 2;
        while (at < to && Character.isWhitespace(text.charAt(at))) {
            at++;
        }
        return at;
    }

    /** Where the text ends before the colours, and the spaces between them, that stand at its end. */
    private static int withoutColors(String text, int from, int to) {
        int end = to;
        while (true) {
            if (end - 2 >= from && text.charAt(end - 2) == COLOR) {
                end -= 2;
            } else if (end > from && Character.isWhitespace(text.charAt(end - 1))) {
                end--;
            } else {
                return end;
            }
        }
    }
}
