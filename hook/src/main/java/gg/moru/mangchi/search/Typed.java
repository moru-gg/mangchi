package gg.moru.mangchi.search;

/**
 * What somebody has typed to find a name, as the keys that were pressed for it. A name has it when each of its syllables
 * is there whole or by its first letter: 다이아, ㄷㅇㅇ and 다ㅇㅇ are all in 다이아몬드. The last one goes as far as it goes,
 * since it may still be on its way: whoever types 다이아 has 다잉 before. Blanks don't count, and neither do capitals.
 */
final class Typed {
    /** Nobody types more than this to find something. */
    private static final int LONGEST = 64;

    private static final char FIRST_SYLLABLE = '\uAC00';
    private static final int SYLLABLES = 11172;
    private static final int VOWELS_AND_ENDS = 588;
    /** Nobody writes with what is here. */
    private static final char NOWHERE = '\uD800';
    private static final String FIRSTS = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ";
    /** Those of more than one key are typed one after the other. */
    private static final String[] VOWELS = {
        "ㅏ", "ㅐ", "ㅑ", "ㅒ", "ㅓ", "ㅔ", "ㅕ", "ㅖ", "ㅗ", "ㅗㅏ", "ㅗㅐ", "ㅗㅣ", "ㅛ", "ㅜ", "ㅜㅓ", "ㅜㅔ", "ㅜㅣ", "ㅠ", "ㅡ", "ㅡㅣ", "ㅣ",
    };
    private static final String[] ENDS = {
        "", "ㄱ", "ㄲ", "ㄱㅅ", "ㄴ", "ㄴㅈ", "ㄴㅎ", "ㄷ", "ㄹ", "ㄹㄱ", "ㄹㅁ", "ㄹㅂ", "ㄹㅅ", "ㄹㅌ", "ㄹㅍ", "ㄹㅎ", "ㅁ", "ㅂ", "ㅂㅅ",
        "ㅅ", "ㅆ", "ㅇ", "ㅈ", "ㅊ", "ㅋ", "ㅌ", "ㅍ", "ㅎ",
    };
    /** What comes behind the first letter of a syllable. */
    private static final String[] RESTS = new String[VOWELS_AND_ENDS];

    /** Letters that stand alone, from ㄱ to ㅣ, and the vowels among them. */
    private static final char FIRST_LETTER = '\u3131';
    private static final char FIRST_VOWEL = '\u314F';
    private static final char LAST_LETTER = '\u3163';
    private static final String[] LETTERS = new String[LAST_LETTER - FIRST_LETTER + 1];

    static {
        for (int i = 0; i < VOWELS_AND_ENDS; i++) {
            RESTS[i] = VOWELS[i / ENDS.length] + ENDS[i % ENDS.length];
        }
        for (int i = 0; i < LETTERS.length; i++) {
            LETTERS[i] = String.valueOf((char) (FIRST_LETTER + i));
        }
        // ㄳ is what some keyboards make of ㄱ and ㅅ.
        String[] ends = {"ㄳ", "ㄱㅅ", "ㄵ", "ㄴㅈ", "ㄶ", "ㄴㅎ", "ㄺ", "ㄹㄱ", "ㄻ", "ㄹㅁ", "ㄼ", "ㄹㅂ", "ㄽ", "ㄹㅅ", "ㄾ", "ㄹㅌ", "ㄿ", "ㄹㅍ", "ㅀ", "ㄹㅎ", "ㅄ", "ㅂㅅ"};
        for (int i = 0; i < ends.length; i += 2) {
            LETTERS[ends[i].charAt(0) - FIRST_LETTER] = ends[i + 1];
        }
        for (int i = 0; i < VOWELS.length; i++) {
            LETTERS[FIRST_VOWEL - FIRST_LETTER + i] = VOWELS[i];
        }
    }

    /** As it was typed. */
    final String text;
    /** Whether an English name could have it. */
    final boolean isLatin;
    /**
     * Whether it is no more than one syllable. That is found as it stands by whoever was asked, and with what it may yet
     * become 검 would find every 거미.
     */
    final boolean isSyllable;
    private final String keys;
    /** What a name has where this begins: the syllables from here on that begin with the first key, or one of two letters. */
    private final char block;
    private final char first;
    private final char capital;

    private Typed(String text, String keys, boolean isLatin, boolean isSyllable) {
        this.text = text;
        this.keys = keys;
        this.isLatin = isLatin;
        this.isSyllable = isSyllable;
        first = keys.charAt(0);
        capital = Character.toUpperCase(first);
        int consonant = FIRSTS.indexOf(first);
        block = consonant < 0 ? NOWHERE : (char) (FIRST_SYLLABLE + consonant * VOWELS_AND_ENDS);
    }

    /** Null for nothing, and for more than anybody types. */
    static Typed of(String text) {
        if (text.length() > LONGEST) {
            return null;
        }
        StringBuilder keys = new StringBuilder(3 * text.length());
        boolean isLatin = false;
        int letters = 0;
        int syllables = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = Character.toLowerCase(text.charAt(i));
            if (isBlank(c)) {
                continue;
            }
            int syllable = c - FIRST_SYLLABLE;
            letters++;
            if (syllable >= 0 && syllable < SYLLABLES) {
                syllables++;
                keys.append(FIRSTS.charAt(syllable / VOWELS_AND_ENDS)).append(RESTS[syllable % VOWELS_AND_ENDS]);
            } else if (c >= FIRST_LETTER && c <= LAST_LETTER) {
                keys.append(LETTERS[c - FIRST_LETTER]);
            } else {
                isLatin |= c >= 'a' && c <= 'z';
                keys.append(c);
            }
        }
        return letters == 0 ? null : new Typed(text, keys.toString(), isLatin, letters == 1 && syllables == 1);
    }

    private static boolean isBlank(char c) {
        return c == ' ' || c == '\u00A0' || c == '\u3000' || c == '\t';
    }

    boolean in(String name) {
        // Most names have it nowhere, and there may be a hundred thousand of them for each key somebody presses.
        for (int from = 0; from < name.length(); from++) {
            char c = name.charAt(from);
            if ((c == first || c == capital || c >= block && c < block + VOWELS_AND_ENDS) && isFrom(name, from)) {
                return true;
            }
        }
        return false;
    }

    /** @param english a name as {@link #bare} leaves it */
    boolean inBare(String english) {
        return english.contains(keys);
    }

    /** A name in English as it is compared: in small letters and without blanks. */
    static String bare(String english) {
        StringBuilder bare = new StringBuilder(english.length());
        for (int i = 0; i < english.length(); i++) {
            if (!isBlank(english.charAt(i))) {
                bare.append(Character.toLowerCase(english.charAt(i)));
            }
        }
        return bare.toString();
    }

    /** Whether {@code name} goes on like this from its letter at {@code from}. */
    private boolean isFrom(String name, int from) {
        int end = keys.length();
        int next = 0;
        for (int at = from; at < name.length(); at++) {
            char c = name.charAt(at);
            int syllable = c - FIRST_SYLLABLE;
            boolean isSyllable = syllable >= 0 && syllable < SYLLABLES;
            if (isBlank(c)) {
                continue;
            }
            if (keys.charAt(next) != (isSyllable ? FIRSTS.charAt(syllable / VOWELS_AND_ENDS) : Character.toLowerCase(c))) {
                return false;
            }
            next++;
            if (isSyllable && next < end && isVowel(keys.charAt(next))) {
                String rest = RESTS[syllable % VOWELS_AND_ENDS];
                for (int i = 0; i < rest.length() && next < end; i++) {
                    if (keys.charAt(next++) != rest.charAt(i)) {
                        return false;
                    }
                }
            }
            if (next == end) {
                return true;
            }
        }
        return false;
    }

    private static boolean isVowel(char key) {
        return key >= FIRST_VOWEL && key <= LAST_LETTER;
    }
}
