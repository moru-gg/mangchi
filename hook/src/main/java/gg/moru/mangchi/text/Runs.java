package gg.moru.mangchi.text;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.function.BiConsumer;

/**
 * A text in several styles, one behind the other, where a file has only what it says. The translation gets the style that
 * most of it is in, and the words that are the same in both get theirs: a name, a key, a number.
 */
final class Runs<S> {
    private final StringBuilder text = new StringBuilder();
    private final List<S> styles = new ArrayList<>();
    /** Where each ends in the text. */
    private final List<Integer> ends = new ArrayList<>();

    void add(S style, String words) {
        if (words.isEmpty()) {
            return;
        }
        text.append(words);
        int last = styles.size() - 1;
        if (last >= 0 && styles.get(last).equals(style)) {
            ends.set(last, text.length());
        } else {
            styles.add(style);
            ends.add(text.length());
        }
    }

    String text() {
        return text.toString();
    }

    /** Gives {@code to} the pieces of a translation of all of it, one behind the other. */
    void over(String translation, BiConsumer<S, String> to) {
        String text = text();
        int most = 0;
        int longest = 0;
        for (int i = 0; i < styles.size(); i++) {
            int length = ends.get(i) - start(i);
            if (length > longest) {
                most = i;
                longest = length;
            }
        }
        S usual = styles.get(most);
        // From where to where in the translation, and in which of the styles.
        TreeMap<Integer, int[]> others = new TreeMap<>();
        for (int i = 0; i < styles.size(); i++) {
            if (!styles.get(i).equals(usual)) {
                String words = text.substring(start(i), ends.get(i)).trim();
                int from = words.isEmpty() ? -1 : free(others, translation, words);
                int end = from + words.length();
                if (from < 0 && i == 0) {
                    from = 0;
                    end = Part.place(text, translation, ends.get(i));
                } else if (from < 0 && i == styles.size() - 1) {
                    from = Part.place(text, translation, start(i));
                    end = translation.length();
                }
                if (from >= 0 && from < end && isFree(others, from, end)) {
                    others.put(from, new int[] {end, i});
                }
            }
        }
        int from = 0;
        for (TreeMap.Entry<Integer, int[]> other : others.entrySet()) {
            if (other.getKey() > from) {
                to.accept(usual, translation.substring(from, other.getKey()));
            }
            from = other.getValue()[0];
            to.accept(styles.get(other.getValue()[1]), translation.substring(other.getKey(), from));
        }
        if (from < translation.length()) {
            to.accept(usual, translation.substring(from));
        }
    }

    private int start(int run) {
        return run == 0 ? 0 : ends.get(run - 1);
    }

    /** Where {@code words} stand that no other has yet, or -1. */
    private static int free(TreeMap<Integer, int[]> others, String translation, String words) {
        int from = translation.indexOf(words);
        while (from >= 0 && !isFree(others, from, from + words.length())) {
            from = translation.indexOf(words, from + 1);
        }
        return from;
    }

    private static boolean isFree(TreeMap<Integer, int[]> others, int from, int end) {
        TreeMap.Entry<Integer, int[]> before = others.lowerEntry(end);
        return before == null || before.getValue()[0] <= from;
    }

    /**
     * The translation of a string with colours in it that a file has without them.
     *
     * @param from where it begins, behind its first colours
     * @param to where it ends, before its last ones
     * @return all of {@code text}, or null if there is none
     */
    static String ofColors(String text, int from, int to, Dictionary dictionary) {
        Runs<String> runs = new Runs<>();
        String first = "";
        for (int i = 0; i + 1 < from; i++) {
            first = text.charAt(i) == Dictionary.COLOR ? after(first, text.charAt(i + 1)) : first;
        }
        String style = first;
        int start = from;
        for (int i = from; i + 1 < to; i++) {
            if (text.charAt(i) == Dictionary.COLOR) {
                runs.add(style, text.substring(start, i));
                style = after(style, text.charAt(++i));
                start = i + 1;
            }
        }
        runs.add(style, text.substring(start, to));
        String words = runs.text();
        String translation = dictionary.between(words, 0, words.length());
        if (translation == null) {
            return null;
        }
        StringBuilder all = new StringBuilder(text.length() + 16).append(text, 0, from);
        String[] now = {first};
        runs.over(translation, (next, piece) -> {
            if (!next.equals(now[0])) {
                all.append(Dictionary.COLOR).append('r').append(next);
                now[0] = next;
            }
            all.append(piece);
        });
        return all.append(text, to, text.length()).toString();
    }

    /** A colour ends all that was before it, and bold and the like come on top. */
    private static String after(String style, char next) {
        char code = Character.toLowerCase(next);
        return code == 'r' ? "" : (code >= 'k' && code <= 'o' ? style : "") + Dictionary.COLOR + code;
    }
}
