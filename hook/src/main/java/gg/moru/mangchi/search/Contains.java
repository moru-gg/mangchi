package gg.moru.mangchi.search;

import java.nio.charset.StandardCharsets;

/** Whether a class file has the word that names are compared with, without taking it apart. */
final class Contains {
    private static final byte[] WORD = "contains".getBytes(StandardCharsets.US_ASCII);
    /** How far to go on when this letter stands where the word would end. */
    private static final byte[] STEPS = new byte[256];

    static {
        for (int i = 0; i < STEPS.length; i++) {
            STEPS[i] = (byte) WORD.length;
        }
        for (int i = 0; i < WORD.length - 1; i++) {
            STEPS[WORD[i]] = (byte) (WORD.length - 1 - i);
        }
    }

    private Contains() {}

    static boolean isIn(byte[] type) {
        int end = WORD.length - 1;
        for (int at = end; at < type.length; at += STEPS[type[at] & 0xFF]) {
            int same = 0;
            while (same <= end && type[at - same] == WORD[end - same]) {
                same++;
            }
            if (same > end) {
                return true;
            }
        }
        return false;
    }
}
