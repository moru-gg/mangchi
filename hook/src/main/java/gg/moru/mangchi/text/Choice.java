package gg.moru.mangchi.text;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A joined text without a word of its own, in which the code chooses one:
 * {@code (isOpen ? "Greater than " : "From ") + least}. Where the value goes in another language only a whole
 * sentence can say, so the finder has a row for each of them, {@code Greater than %s}.
 */
final class Choice {
    private final String mod;
    /** {@code %s%s} */
    private final String frame;
    private final Map<String, Source> sentences = new ConcurrentHashMap<>();

    Choice(String mod, String frame) {
        this.mod = mod;
        this.frame = frame;
    }

    /** @return whether there is such a row; if not, each value is still a text by itself */
    boolean join(String string, Object[] values) {
        // Most have nothing to do with a text of ours.
        if (Arrays.stream(values).noneMatch(this::isOurs)) {
            return false;
        }
        StringBuilder sentence = new StringBuilder(frame.length() + 32);
        List<Object> others = new ArrayList<>(values.length);
        int next = 0;
        for (int i = 0; i < frame.length(); i++) {
            char c = frame.charAt(i);
            if (c != '%') {
                sentence.append(c);
            } else if (frame.charAt(++i) == '%') {
                sentence.append("%%");
            } else if (isOurs(values[next])) {
                sentence.append(((String) values[next++]).replace("%", "%%"));
            } else {
                sentence.append("%s");
                others.add(values[next++]);
            }
        }
        Source source = sentences.computeIfAbsent(sentence.toString(), text -> new Source(mod, text));
        // Before there is a language nobody knows whether it has one, but the values may be texts by themselves.
        if (Drawn.language() == Language.NONE || !source.isRow()) {
            return false;
        }
        Joined.join(string, source, others.toArray());
        return true;
    }

    /** Written by this mod, and not only the same words as something it has written. */
    private boolean isOurs(Object value) {
        Origin origin = value instanceof String ? Origin.of(value) : null;
        return origin instanceof Origin.Text && ((Origin.Text) origin).source.mod.equals(mod);
    }
}
