package gg.moru.mangchi.text;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** The constants a class file begins with, read without the rest of it. */
final class Constants {
    private static final int UTF8 = 1;
    private static final int STRING = 8;
    private static final byte[] MIXED_IN =
            "Lorg/spongepowered/asm/mixin/transformer/meta/MixinMerged;".getBytes(StandardCharsets.UTF_8);
    /** Java's own, {@code sun/misc/Unsafe} and {@code jdk/internal/misc/Unsafe}. */
    private static final byte[] UNSAFE = "/misc/Unsafe".getBytes(StandardCharsets.UTF_8);

    /** What a mod calls to read a component by itself. */
    private static volatile byte[][] readers = {};
    /** Has a bit for each length that one of them has, for hardly any other name is as long. */
    private static volatile long lengths;

    private Constants() {}

    static void find(List<String> names) {
        readers = names.stream().map(name -> name.getBytes(StandardCharsets.UTF_8)).toArray(byte[][]::new);
        lengths = names.stream().mapToLong(name -> 1L << name.length()).reduce(0, (all, one) -> all | one);
    }

    /**
     * Whether a class has a text written in it that somebody could read, or reads a component. One that has only names of
     * the program's, as every fourth of these has, need not be taken apart.
     *
     * @param onlyMixedIn whether it counts only when a mixin has brought something into the class
     */
    static boolean haveText(byte[] type, boolean onlyMixedIn) {
        ByteBuffer in = ByteBuffer.wrap(type);
        in.position(8);
        int count = in.getShort() & 0xFFFF;
        int[] places = new int[count];
        int[] strings = new int[count];
        int found = 0;
        boolean isMixedIn = !onlyMixedIn;
        boolean isReader = false;
        long lengths = Constants.lengths;
        for (int index = 1; index < count; index++) {
            switch (in.get()) {
                case UTF8:
                    places[index] = in.position();
                    int length = in.getShort() & 0xFFFF;
                    int start = in.position();
                    isMixedIn = isMixedIn || length == MIXED_IN.length && endsWith(type, start + length, MIXED_IN);
                    if (!onlyMixedIn && length > UNSAFE.length + 1 && isUnsafe(type, start + length)) {
                        return false;
                    }
                    isReader = isReader || (lengths >>> length & 1) != 0 && isReader(type, start, length);
                    in.position(start + length);
                    break;
                case STRING:
                    strings[found++] = in.getShort() & 0xFFFF;
                    break;
                case 7: case 16: case 19: case 20:
                    in.position(in.position() + 2);
                    break;
                case 15:
                    in.position(in.position() + 3);
                    break;
                case 5: case 6:
                    // A long or a double takes two places.
                    in.position(in.position() + 8);
                    index++;
                    break;
                default:
                    in.position(in.position() + 4);
            }
        }
        if (isReader && !onlyMixedIn) {
            return true;
        }
        for (int i = 0; isMixedIn && i < found; i++) {
            int place = places[strings[i]];
            int length = in.getShort(place) & 0xFFFF;
            String text = new String(type, place + 2, length, StandardCharsets.UTF_8);
            if (Source.reads(text) && !Source.isCode(text) || text.indexOf('\1') >= 0 && Source.isFrame(text)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isReader(byte[] type, int start, int length) {
        for (byte[] reader : readers) {
            if (length == reader.length && endsWith(type, start + length, reader)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether a name that ends there is of what some classes move into Java's own module with, as Reflect does, which
     * ImmediatelyFast has. From there they can't see ours any more: the game would end at the first text of theirs.
     */
    private static boolean isUnsafe(byte[] type, int end) {
        return endsWith(type, type[end - 1] == ';' ? end - 1 : end, UNSAFE);
    }

    private static boolean endsWith(byte[] type, int end, byte[] name) {
        for (int i = 1; i <= name.length; i++) {
            if (type[end - i] != name[name.length - i]) {
                return false;
            }
        }
        return true;
    }
}
