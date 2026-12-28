package gg.moru.mangchi.text;

/**
 * Cut out of a text: a line of it, a word, what fits into a box. It says what stands at the same place in the
 * translation. All parts of a text put behind each other say the whole translation, however they were cut.
 */
final class Part extends Origin {
    private final String whole;
    private final int from;
    private final int to;

    private Part(String string, int depth, String whole, int from, int to) {
        super(string, depth);
        this.whole = whole;
        this.from = from;
        this.to = to;
    }

    /** @param string what stands from {@code from} to {@code to} in {@code whole} */
    static String of(String string, String whole, int from, int to) {
        if (string.isEmpty() || string == whole) {
            return string;
        }
        Origin origin = known(whole);
        if (origin != null && origin.isRow() && origin.depth < DEEPEST) {
            if (origin instanceof Part) {
                Part outer = (Part) origin;
                new Part(string, outer.depth, outer.whole, outer.from + from, outer.from + to);
            } else {
                new Part(string, origin.depth + 1, whole, from, to);
            }
        }
        return string;
    }

    /**
     * What a mod gets when it asks for as much of {@code text} as fits.
     *
     * @param shown what {@code text} says in the language that is on
     * @param fits as much of that as fits, from its beginning or up to its end
     */
    static String fitting(String text, String shown, String fits) {
        if (fits.length() == shown.length()) {
            return text;
        }
        if (fits.isEmpty() || text.isEmpty()) {
            return "";
        }
        // The mod may go on behind what it got, so that has to be as long as the English for it.
        boolean isBeginning = shown.startsWith(fits);
        int length = text.length();
        int cut = 1;
        int tooMuch = length;
        while (tooMuch - cut > 1) {
            int middle = (cut + tooMuch) >>> 1;
            int takes = isBeginning
                    ? place(text, shown, middle)
                    : shown.length() - place(text, shown, length - middle);
            if (takes <= fits.length()) {
                cut = middle;
            } else {
                tooMuch = middle;
            }
        }
        return isBeginning
                ? of(new String(text.substring(0, cut)), text, 0, cut)
                : of(new String(text.substring(length - cut)), text, length - cut, length);
    }

    @Override
    int proof() {
        return proof(whole);
    }

    @Override
    boolean hasOwn(String translated) {
        return hasOwn((Object) whole);
    }

    @Override
    String translated(Language language, String string) {
        String shown = shown(language, whole);
        return shown == whole ? null : shown.substring(place(whole, shown, from), place(whole, shown, to));
    }

    /**
     * The place in {@code shown} for one in {@code text}. A later one never gets an earlier place, so nothing of
     * the translation is lost or said twice.
     */
    static int place(String text, String shown, int at) {
        if (at == text.length()) {
            return shown.length();
        }
        // What both begin or end with is what a mod cuts off: a colour, a sign in front.
        int least = Math.min(text.length(), shown.length());
        int from = 0;
        while (from < least && text.charAt(from) == shown.charAt(from)) {
            from++;
        }
        if (from > 0 && Character.isHighSurrogate(text.charAt(from - 1))) {
            from--;
        }
        int end = 0;
        while (end < least - from
                && text.charAt(text.length() - 1 - end) == shown.charAt(shown.length() - 1 - end)) {
            end++;
        }
        if (end > 0 && Character.isLowSurrogate(text.charAt(text.length() - end))) {
            end--;
        }
        if (at <= from) {
            return at;
        }
        if (at >= text.length() - end) {
            return shown.length() - (text.length() - at);
        }
        int to = text.length() - end;
        int shownFrom = from;
        int shownTo = shown.length() - end;
        // The same line, and there between the same signs.
        boolean hasSameLines = count(text, '\n', from, to) == count(shown, '\n', shownFrom, shownTo);
        for (boolean isLine = hasSameLines; ; isLine = false) {
            while (true) {
                int next = sign(text, from, to, isLine);
                int shownNext = sign(shown, shownFrom, shownTo, isLine);
                if (next == to || shownNext == shownTo || text.charAt(next) != shown.charAt(shownNext)) {
                    break;
                }
                if (at <= next) {
                    to = next;
                    shownTo = shownNext;
                    break;
                }
                from = next + 1;
                shownFrom = shownNext + 1;
            }
            if (!isLine) {
                break;
            }
        }
        if (at == from) {
            return shownFrom;
        }
        return at == to ? shownTo : amongWords(text, from, to, at, shown, shownFrom, shownTo);
    }

    /** As many of the words before it as before {@code at}, for the share they are of all. */
    private static int amongWords(String text, int from, int to, int at, String shown, int shownFrom, int shownTo) {
        int all = words(text, from, to);
        int shownAll = words(shown, shownFrom, shownTo);
        if (all == 0 || shownAll == 0) {
            return shownFrom + (at - from) * (shownTo - shownFrom) / (to - from);
        }
        int before = words(text, from, at);
        if (before == 0 && isSpace(text.charAt(at))) {
            return shownFrom;
        }
        int shownBefore = Math.round((float) before * shownAll / all);
        if (!isSpace(text.charAt(at)) && isSpace(text.charAt(at - 1))) {
            return wordStart(shown, shownFrom, shownTo, shownBefore);
        }
        // In a word, or at its end. It may have no word of its own there.
        int shownStart =
                wordStart(shown, shownFrom, shownTo, Math.round((float) (before - 1) * shownAll / all));
        int shownStop = Math.max(shownStart, wordEnd(shown, shownFrom, shownTo, shownBefore));
        if (isSpace(text.charAt(at))) {
            return shownStop;
        }
        int start = at;
        while (start > from && !isSpace(text.charAt(start - 1))) {
            start--;
        }
        int stop = at;
        while (stop < to && !isSpace(text.charAt(stop))) {
            stop++;
        }
        int place = shownStart + (at - start) * (shownStop - shownStart) / (stop - start);
        // Not between the halves of a letter or of a colour.
        boolean isBetween = place > shownStart && place < shownStop
                && (Character.isHighSurrogate(shown.charAt(place - 1)) || shown.charAt(place - 1) == '§');
        return isBetween ? place + 1 : place;
    }

    private static int count(String text, char sought, int from, int to) {
        int count = 0;
        for (int i = from; i < to; i++) {
            count += text.charAt(i) == sought ? 1 : 0;
        }
        return count;
    }

    /** Where the next sign is, or {@code to}: the end of a line, or anything else that is no letter, digit or space. */
    private static int sign(String text, int from, int to, boolean onlyLines) {
        for (int i = from; i < to; i++) {
            char c = text.charAt(i);
            if (onlyLines ? c == '\n' : !isSpace(c) && c != '\'' && !Character.isLetterOrDigit(c) && !Character.isSurrogate(c)) {
                return i;
            }
        }
        return to;
    }

    /** The end of a line is one as well where the other text has none for it. */
    private static boolean isSpace(char c) {
        return c == ' ' || c == '\n';
    }

    private static boolean isStart(String text, int from, int at) {
        return !isSpace(text.charAt(at)) && (at == from || isSpace(text.charAt(at - 1)));
    }

    /** How many words begin there. */
    private static int words(String text, int from, int to) {
        int count = 0;
        for (int i = from; i < to; i++) {
            count += isStart(text, from, i) ? 1 : 0;
        }
        return count;
    }

    /** Where the word after {@code count} others begins, or {@code to}. */
    private static int wordStart(String text, int from, int to, int count) {
        int left = count;
        for (int i = from; i < to; i++) {
            if (isStart(text, from, i) && left-- == 0) {
                return i;
            }
        }
        return to;
    }

    /** Where {@code count} words end, or {@code from} for none. */
    private static int wordEnd(String text, int from, int to, int count) {
        if (count == 0) {
            return from;
        }
        int end = wordStart(text, from, to, count - 1);
        while (end < to && !isSpace(text.charAt(end))) {
            end++;
        }
        return end;
    }
}
