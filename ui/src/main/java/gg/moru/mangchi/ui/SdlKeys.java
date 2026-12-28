package gg.moru.mangchi.ui;

/**
 * The numbers of the keys in SDL, which the game has had since 26.3. Everything here goes by those of GLFW before it,
 * where a letter's is the letter itself.
 */
public final class SdlKeys {
    private static final int NONE = -1;
    private static final int[] GLFW = new int[232];

    static {
        row(4, "ABCDEFGHIJKLMNOPQRSTUVWXYZ1234567890");
        row(40, 257, 256, 259, 258);
        row(44, " -=[]\\\u00A2;'`,./");
        row(57, 280, 290, 291, 292, 293, 294, 295, 296, 297, 298, 299, 300, 301);
        row(70, 283, 281, 284, 260, 268, 266, 261, 269, 267, 262, 263, 264, 265);
        // The numbers at the side.
        row(83, 282, 331, 332, 333, 334, 335, 321, 322, 323, 324, 325, 326, 327, 328, 329, 320, 330);
        row(100, 161, 348);
        row(103, 336, 302, 303, 304, 305, 306, 307, 308, 309, 310, 311, 312, 313);
        row(224, 341, 340, 342, 343, 345, 344, 346, 347);
    }

    private SdlKeys() {}

    private static void row(int from, String keys) {
        for (int i = 0; i < keys.length(); i++) {
            GLFW[from + i] = keys.charAt(i);
        }
    }

    private static void row(int from, int... keys) {
        System.arraycopy(keys, 0, GLFW, from, keys.length);
    }

    /** -1 for one that GLFW has no number for. */
    public static int toGlfw(int key) {
        return key > 0 && key < GLFW.length && GLFW[key] != 0 ? GLFW[key] : NONE;
    }

    /** 0 for one that SDL has no number for, which is what no key is. */
    public static int ofGlfw(int key) {
        for (int sdl = 1; sdl < GLFW.length; sdl++) {
            if (GLFW[sdl] == key) {
                return sdl;
            }
        }
        return 0;
    }
}
