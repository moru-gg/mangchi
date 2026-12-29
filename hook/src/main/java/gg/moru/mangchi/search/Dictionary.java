package gg.moru.mangchi.search;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a name that is shown is called in English, by what it says alone: whoever compares names has nothing else left of
 * them. It has the English as {@link Typed#bare} leaves it, and of two things with one name both.
 */
final class Dictionary {
    /** No name is longer, and what is longer is a sentence. */
    private static final int LONGEST = 48;
    /** Between two names. Nobody can type it, so nothing is found that begins in one and ends in the other. */
    private static final char OR = '\n';
    /** Names are made of names, but not without an end. */
    private static final int DEEPEST = 3;
    private static final String NONE = "";
    private static final int MOST_VALUES = 9;
    /** More than a large modpack has names. Lines with a number in them may come without an end. */
    private static final int MOST_MADE = 200_000;

    private static final Pattern PLACE = Pattern.compile("%(?:(\\d)\\$)?([a-zA-Z%])");
    private static final Pattern COLOR = Pattern.compile("\u00A7.");

    private final Map<String, String> words;
    /** For names that are put together, as "%s 검" is of a material: by the letter they end with, or begin with if that is a value. */
    private final Map<Character, List<Shape>> shapes = new HashMap<>();
    /** Those that somebody has asked for. */
    private final Map<String, String> made = new ConcurrentHashMap<>();
    /** What was called something else a while ago is called this now, by what it was called. */
    private final Map<String, String> renamed = new HashMap<>();

    private Dictionary(int rows) {
        words = new HashMap<>(rows);
    }

    /**
     * @param english all rows of it
     * @param shown tells what a key says in the language that is on
     */
    static Dictionary of(Map<?, ?> english, Function<String, ?> shown) {
        Dictionary dictionary = new Dictionary(english.size());
        for (Map.Entry<?, ?> row : english.entrySet()) {
            Object text = row.getKey() instanceof String && row.getValue() instanceof String ? shown.apply((String) row.getKey()) : null;
            if (text instanceof String) {
                dictionary.add((String) text, (String) row.getValue());
            }
        }
        return dictionary;
    }

    /** Whether it can be what something is called. */
    static boolean isName(String text) {
        return !text.isEmpty() && text.length() <= LONGEST && text.indexOf('\n') < 0;
    }

    /** @param before what something was called that is {@code shown} now: an index that was made then has it like that */
    void rename(String before, String shown, String english) {
        add(before, english);
        if (!before.equals(shown) && isName(shown)) {
            renamed.merge(small(before), shown, Dictionary::both);
        }
    }

    /** Two names stand on a line each. Null for what is called as it was. */
    String now(String name) {
        return renamed.isEmpty() ? null : renamed.get(small(name));
    }

    boolean hasRenamed() {
        return !renamed.isEmpty();
    }

    static String both(String known, String other) {
        return (OR + known + OR).contains(OR + other + OR) ? known : known + OR + other;
    }

    private void add(String shown, String english) {
        if (!isName(shown) || english.length() > 2 * LONGEST || shown.equals(english) || english.indexOf('\n') >= 0) {
            return;
        }
        if (shown.indexOf('%') >= 0) {
            Shape shape = Shape.of(small(shown), Typed.bare(plain(english)));
            if (shape != null) {
                shapes.computeIfAbsent(shape.letter, unknown -> new ArrayList<>()).add(shape);
            }
            return;
        }
        words.merge(small(shown), Typed.bare(plain(english)), Dictionary::both);
    }

    /** As names are compared: in small letters, and without colors. */
    private static String small(String text) {
        return plain(text).toLowerCase(Locale.ROOT);
    }

    private static String plain(String text) {
        return (text.indexOf('\u00A7') < 0 ? text : COLOR.matcher(text).replaceAll("")).trim();
    }

    int size() {
        return words.size();
    }

    /** Two names stand on a line each. Null where there is none. */
    String english(String name) {
        String english = words.get(name);
        if (english == null && name.length() <= LONGEST) {
            english = made.get(name);
            if (english == null) {
                english = english(small(name), 0);
                if (made.size() >= MOST_MADE) {
                    made.clear();
                }
                made.put(name, english == null ? NONE : english);
            }
        }
        return NONE.equals(english) ? null : english;
    }

    private String english(String name, int depth) {
        String english = words.get(name);
        if (english != null || name.isEmpty() || depth == DEEPEST) {
            return english;
        }
        Shape best = null;
        for (char letter : new char[] {name.charAt(name.length() - 1), name.charAt(0)}) {
            for (Shape shape : shapes.getOrDefault(letter, Collections.emptyList())) {
                if ((best == null || shape.letters > best.letters) && shape.values(name) != null) {
                    best = shape;
                }
            }
        }
        if (best == null) {
            return null;
        }
        String[] values = best.values(name);
        for (int i = 0; i < values.length; i++) {
            String value = values[i] == null ? null : english(values[i].trim(), depth + 1);
            // One of two is enough here.
            int end = value == null ? -1 : value.indexOf(OR);
            values[i] = value == null ? values[i] : end < 0 ? value : value.substring(0, end);
        }
        return best.filled(values);
    }

    /** A name with places for others in it, in both languages. */
    private static final class Shape {
        /** What it is looked for with. */
        final char letter;
        /** How much it has of its own. */
        final int letters;
        private final String[] pieces;
        private final int[] places;
        private final String[] english;
        private final int[] englishPlaces;

        private Shape(char letter, int letters, String[] pieces, int[] places, String[] english, int[] englishPlaces) {
            this.letter = letter;
            this.letters = letters;
            this.pieces = pieces;
            this.places = places;
            this.english = english;
            this.englishPlaces = englishPlaces;
        }

        /** Null for one that begins and ends with a value: any name would do for it. */
        static Shape of(String shown, String english) {
            List<Integer> places = new ArrayList<>();
            List<Integer> others = new ArrayList<>();
            String[] pieces = pieces(shown, places);
            String[] englishPieces = pieces(english, others);
            if (pieces == null || englishPieces == null || places.isEmpty() || !places.containsAll(others)) {
                return null;
            }
            String first = pieces[0];
            String last = pieces[pieces.length - 1];
            int letters = 0;
            for (String piece : pieces) {
                letters += (int) piece.chars().filter(Character::isLetter).count();
            }
            if (letters == 0 || first.isEmpty() && last.isEmpty()) {
                return null;
            }
            return new Shape(last.isEmpty() ? first.charAt(0) : last.charAt(last.length() - 1), letters, pieces, numbers(places), englishPieces, numbers(others));
        }

        private static int[] numbers(List<Integer> places) {
            return places.stream().mapToInt(Integer::intValue).toArray();
        }

        /** What stands between the places. Null when it has something else than texts and numbers in it. */
        private static String[] pieces(String text, List<Integer> places) {
            List<String> pieces = new ArrayList<>();
            StringBuilder piece = new StringBuilder();
            Matcher place = PLACE.matcher(text);
            int from = 0;
            int next = 0;
            while (place.find()) {
                piece.append(text, from, place.start());
                from = place.end();
                char kind = place.group(2).charAt(0);
                if (kind == '%') {
                    piece.append('%');
                    continue;
                }
                if (kind != 's' && kind != 'd') {
                    return null;
                }
                int value = place.group(1) == null ? next++ : place.group(1).charAt(0) - '1';
                if (value < 0 || value >= MOST_VALUES) {
                    return null;
                }
                places.add(value);
                pieces.add(piece.toString());
                piece.setLength(0);
            }
            pieces.add(piece.append(text, from, text.length()).toString());
            return pieces.toArray(new String[0]);
        }

        /** What {@code name} has in the places; null when it is not made of this. */
        String[] values(String name) {
            String last = pieces[pieces.length - 1];
            int end = name.length() - last.length();
            int at = pieces[0].length();
            if (end < at || !name.startsWith(pieces[0]) || !name.endsWith(last)) {
                return null;
            }
            // A chest that is of no wood and has no color says nothing in the places for both.
            String[] values = new String[MOST_VALUES];
            for (int i = 0; i < places.length; i++) {
                int to = i == places.length - 1 ? end : name.indexOf(pieces[i + 1], at);
                if (to < at || to > end) {
                    return null;
                }
                values[places[i]] = name.substring(at, to);
                at = to + pieces[i + 1].length();
            }
            return values;
        }

        String filled(String[] values) {
            StringBuilder name = new StringBuilder(english[0]);
            for (int i = 0; i < englishPlaces.length; i++) {
                name.append(values[englishPlaces[i]]).append(english[i + 1]);
            }
            return name.toString();
        }
    }
}
