package gg.moru.mangchi.typing;

/**
 * The Korean syllable that somebody is in the middle of. On the usual keyboard (두벌식) there are only consonants and
 * vowels, and which consonant ends a syllable and which begins the next one shows only with the key after it.
 */
final class Syllable {
    /** What the keys from A to Z are, and what they are with Shift. */
    private static final String PLAIN = "ㅁㅠㅊㅇㄷㄹㅎㅗㅑㅓㅏㅣㅡㅜㅐㅔㅂㄱㄴㅅㅕㅍㅈㅌㅛㅋ";
    private static final String SHIFTED = "ㅁㅠㅊㅇㄸㄹㅎㅗㅑㅓㅏㅣㅡㅜㅒㅖㅃㄲㄴㅆㅕㅍㅉㅌㅛㅋ";

    /** In the order Unicode has the syllables in. No final counts as one too. */
    private static final String INITIALS = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ";
    private static final String VOWELS = "ㅏㅐㅑㅒㅓㅔㅕㅖㅗㅘㅙㅚㅛㅜㅝㅞㅟㅠㅡㅢㅣ";
    private static final String FINALS = "\0ㄱㄲㄳㄴㄵㄶㄷㄹㄺㄻㄼㄽㄾㄿㅀㅁㅂㅄㅅㅆㅇㅈㅊㅋㅌㅍㅎ";

    /** Two keys, and the one letter they make. */
    private static final String[] PAIRS = {
        "ㅗㅏㅘ", "ㅗㅐㅙ", "ㅗㅣㅚ", "ㅜㅓㅝ", "ㅜㅔㅞ", "ㅜㅣㅟ", "ㅡㅣㅢ",
        "ㄱㅅㄳ", "ㄴㅈㄵ", "ㄴㅎㄶ", "ㄹㄱㄺ", "ㄹㅁㄻ", "ㄹㅂㄼ", "ㄹㅅㄽ", "ㄹㅌㄾ", "ㄹㅍㄿ", "ㄹㅎㅀ", "ㅂㅅㅄ",
    };
    private static final char NONE = 0;

    private char initial;
    private char vowel;
    private char end;
    /** What it was typed with. The longest is one consonant, two vowels and two consonants, as in 뷁. */
    private final char[] keys = new char[5];
    private int count;
    private boolean isInPlace;

    /** The Korean letter on a key; 0 for a key without one. @param key the Latin letter on it, small or not */
    static char letter(int key, boolean isShifted) {
        int at = (key | 0x20) - 'a';
        return at < 0 || at >= PLAIN.length() ? NONE : (isShifted ? SHIFTED : PLAIN).charAt(at);
    }

    /** What it is until now: a syllable, or a consonant or a vowel alone. 0 for nothing. */
    char now() {
        if (vowel == NONE || initial == NONE) {
            return vowel == NONE ? initial : vowel;
        }
        int number = INITIALS.indexOf(initial) * VOWELS.length() + VOWELS.indexOf(vowel);
        return (char) ('가' + number * FINALS.length() + FINALS.indexOf(end));
    }

    /** What it was typed with, letter by letter. */
    String keys() {
        return new String(keys, 0, count);
    }

    /**
     * One more key.
     *
     * @return what there is to write. {@link #isInPlace} says whether that comes in the place of what there was, or behind it.
     */
    String type(char letter) {
        isInPlace = count > 0;
        if (letter >= 'ㅏ') {
            if (end != NONE) {
                // It was no final at all, or only one half of it was.
                String pair = pairOf(end);
                char next = pair == null ? end : pair.charAt(1);
                end = pair == null ? NONE : pair.charAt(0);
                char done = now();
                begin();
                type(next);
                return done + type(letter);
            }
            char both = vowel == NONE ? letter : join(vowel, letter);
            if (both != NONE) {
                vowel = both;
                return add(letter);
            }
        } else if (vowel != NONE && initial != NONE) {
            char both = end == NONE ? letter : join(end, letter);
            if (both != NONE && FINALS.indexOf(both) > 0) {
                end = both;
                return add(letter);
            }
        }
        if (count > 0) {
            begin();
            type(letter);
            isInPlace = false;
            return String.valueOf(now());
        }
        initial = letter;
        return add(letter);
    }

    private String add(char letter) {
        keys[count++] = letter;
        return String.valueOf(now());
    }

    /** Whether what the last key wrote stands in the place of what was there. */
    boolean isInPlace() {
        return isInPlace;
    }

    /** Takes the last key back. @return whether anything is left */
    boolean back() {
        int left = count - 1;
        begin();
        for (int i = 0; i < left; i++) {
            type(keys[i]);
        }
        return left > 0;
    }

    /** What was typed stays as it is, and the next key begins another one. */
    void begin() {
        initial = NONE;
        vowel = NONE;
        end = NONE;
        count = 0;
    }

    private static char join(char first, char second) {
        for (String pair : PAIRS) {
            if (pair.charAt(0) == first && pair.charAt(1) == second) {
                return pair.charAt(2);
            }
        }
        return NONE;
    }

    private static String pairOf(char both) {
        for (String pair : PAIRS) {
            if (pair.charAt(2) == both) {
                return pair;
            }
        }
        return null;
    }
}
