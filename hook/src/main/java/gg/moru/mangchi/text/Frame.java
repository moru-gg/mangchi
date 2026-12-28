package gg.moru.mangchi.text;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A mod's text with places for values, {@code Set %s to %.1f}, that can tell what the values were from what was made
 * of it. One with little of its own would find itself in what players write, so there is none for such a text.
 */
final class Frame {
    private static final int FEWEST_WORDS = 2;
    private static final int FEWEST_LETTERS = 8;
    private static final int LONGEST_VALUE = 60;
    private static final int MOST_WORDS_OF_VALUE = 6;

    private static final Pattern PLACE = Pattern.compile("%(?:(\\d{1,2})\\$)?[-+,0(#]*\\d{0,3}(?:\\.\\d{1,2})?([a-zA-Z%])");
    private static final Pattern NUMBER = Pattern.compile("[-+(]?\\d[\\d.,'\\s\\u00a0\\u202f]*(?:[eE][-+]?\\d+)?\\)?");

    final String mod;
    /** The longest word that is in every text made of it. */
    final String word;
    /** How many it has of its own. */
    final int letters;
    private final Format english;
    private final Format translation;

    private Frame(String mod, String word, int letters, Format english, Format translation) {
        this.mod = mod;
        this.word = word;
        this.letters = letters;
        this.english = english;
        this.translation = translation;
    }

    /** Null when it has no values, no translation, or too little to be known by. */
    static Frame of(String mod, String text, String translation) {
        if (translation == null || translation.equals(text) || text.indexOf('%') < 0) {
            return null;
        }
        Format english = Format.of(text);
        Format shown = Format.of(translation);
        if (english == null || shown == null || english.places.length == 0) {
            return null;
        }
        String longest = "";
        int words = 0;
        int letters = 0;
        for (int i = 0; i < english.pieces.length; i++) {
            String piece = english.pieces[i];
            for (int start = nextWord(piece, 0), end; start < piece.length(); start = nextWord(piece, end)) {
                end = endOfWord(piece, start);
                words++;
                letters += end - start;
                // What a value touches is only a part of a word.
                boolean isWhole = (start > 0 || i == 0) && (end < piece.length() || i == english.places.length);
                longest = isWhole && end - start > longest.length() ? piece.substring(start, end) : longest;
            }
        }
        return words < FEWEST_WORDS || letters < FEWEST_LETTERS || longest.isEmpty()
                ? null : new Frame(mod, longest, letters, english, shown);
    }

    /** Where the next letters begin, or the end of the text. */
    static int nextWord(String text, int from) {
        int at = from;
        while (at < text.length() && !Character.isLetter(text.charAt(at))) {
            // The letter behind this sign is a color.
            at += text.charAt(at) == '\u00A7' ? 2 : 1;
        }
        return Math.min(at, text.length());
    }

    static int endOfWord(String text, int start) {
        int end = start;
        while (end < text.length() && Character.isLetter(text.charAt(end))) {
            end++;
        }
        return end;
    }

    /** What {@code text} has in the places; null if it was not made of this. */
    String[] values(String text) {
        String[] pieces = english.pieces;
        int count = english.places.length;
        if (!text.startsWith(pieces[0])) {
            return null;
        }
        String[] values = new String[english.values];
        int at = pieces[0].length();
        for (int i = 0; i < count; i++) {
            String next = pieces[i + 1];
            int end = i == count - 1 ? text.length() - next.length() : text.indexOf(next, at);
            if (end < at || !text.startsWith(next, end)) {
                return null;
            }
            String value = text.substring(at, end);
            String other = values[english.places[i]];
            if (!isValue(value) || english.isNumber[i] && !NUMBER.matcher(value).matches()
                    || other != null && !other.equals(value)) {
                return null;
            }
            values[english.places[i]] = value;
            at = end + next.length();
        }
        return values;
    }

    /** A number, an id, or a name: only small words inside of it have no capital. All else is a part of a sentence. */
    private static boolean isValue(String value) {
        if (value.length() > LONGEST_VALUE || value.indexOf('\n') >= 0) {
            return false;
        }
        String[] words = value.trim().split(" +");
        for (int i = 0; i < words.length && words.length > 1; i++) {
            int start = nextWord(words[i], 0);
            int letters = endOfWord(words[i], start) - start;
            boolean isInside = i > 0 && i < words.length - 1;
            if (letters > (isInside ? 3 : 0) && Character.isLowerCase(words[i].charAt(start))) {
                return false;
            }
        }
        return words.length <= MOST_WORDS_OF_VALUE;
    }

    /** Null when the translation wants a value the English does not have. */
    String filled(String[] values) {
        StringBuilder out = new StringBuilder(translation.pieces[0]);
        for (int i = 0; i < translation.places.length; i++) {
            int place = translation.places[i];
            if (place >= values.length || values[place] == null) {
                return null;
            }
            out.append(values[place]).append(translation.pieces[i + 1]);
        }
        return out.toString();
    }

    /** What stands between the places, and which value each of them is for. */
    private static final class Format {
        final String[] pieces;
        final int[] places;
        final boolean[] isNumber;
        final int values;

        private Format(List<String> pieces, List<Integer> places, List<Boolean> isNumber) {
            this.pieces = pieces.toArray(new String[0]);
            this.places = new int[places.size()];
            this.isNumber = new boolean[places.size()];
            int values = 0;
            for (int i = 0; i < places.size(); i++) {
                this.places[i] = places.get(i);
                this.isNumber[i] = isNumber.get(i);
                values = Math.max(values, places.get(i) + 1);
            }
            this.values = values;
        }

        /** Null for one with something in it that is seldom used. */
        static Format of(String text) {
            List<String> pieces = new ArrayList<>();
            List<Integer> places = new ArrayList<>();
            List<Boolean> isNumber = new ArrayList<>();
            StringBuilder piece = new StringBuilder();
            Matcher place = PLACE.matcher(text);
            int at = 0;
            int next = 0;
            while (place.find()) {
                piece.append(text, at, place.start());
                at = place.end();
                char kind = place.group(2).charAt(0);
                if (kind == '%' || kind == 'n') {
                    piece.append(kind == '%' ? '%' : '\n');
                    continue;
                }
                if ("sSdfgGeExXcCbB".indexOf(kind) < 0) {
                    return null;
                }
                int value = place.group(1) == null ? next++ : Integer.parseInt(place.group(1)) - 1;
                if (value < 0) {
                    return null;
                }
                places.add(value);
                isNumber.add("dfgGeE".indexOf(kind) >= 0);
                pieces.add(piece.toString());
                piece.setLength(0);
            }
            pieces.add(piece.append(text, at, text.length()).toString());
            return new Format(pieces, places, isNumber);
        }
    }
}
