package gg.moru.mangchi.ui;

/**
 * The numbers of the keys in LWJGL 2, which the game had until 1.12. Everything here goes by those it has had since
 * then, where a letter's is the letter itself.
 */
public final class OldKeys {
    private static final int NONE = -1;
    private static final int[] NEW = new int[256];

    static {
        // The old ones go along the rows of a keyboard.
        row(1, 256);
        row(2, "1234567890-=");
        row(14, 259, 258);
        row(16, "QWERTYUIOP[]");
        row(28, 257, 341);
        row(30, "ASDFGHJKL;'`");
        row(42, 340);
        row(43, "\\ZXCVBNM,./");
        row(54, 344, 332, 342, 32, 280);
        row(59, 290, 291, 292, 293, 294, 295, 296, 297, 298, 299);
        row(69, 282, 281);
        row(71, 327, 328, 329, 333, 324, 325, 326, 334, 321, 322, 323, 320, 330);
        row(87, 300, 301);
        row(100, 302, 303, 304, 305, 306, 307);
        row(113, 308);
        row(141, 336);
        row(156, 335, 345);
        row(181, 331);
        row(183, 283, 346);
        row(197, 284);
        row(199, 268, 265, 266);
        row(203, 263);
        row(205, 262);
        row(207, 269, 264, 267, 260, 261);
        row(219, 343, 347, 348);
    }

    private OldKeys() {}

    private static void row(int from, String keys) {
        for (int i = 0; i < keys.length(); i++) {
            NEW[from + i] = keys.charAt(i);
        }
    }

    private static void row(int from, int... keys) {
        System.arraycopy(keys, 0, NEW, from, keys.length);
    }

    /** -1 for one that has no new number. */
    public static int toNew(int key) {
        return key > 0 && key < NEW.length && NEW[key] != 0 ? NEW[key] : NONE;
    }

    /** 0 for one that has no old number, which is what no key was. */
    public static int toOld(int key) {
        for (int old = 1; old < NEW.length; old++) {
            if (NEW[old] == key) {
                return old;
            }
        }
        return 0;
    }
}
