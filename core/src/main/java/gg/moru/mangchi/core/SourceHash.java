package gg.moru.mangchi.core;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * The hash of an English text as the app writes it in its lock and in the keys of texts in code: XXH3 with
 * 64 bits and no seed over the UTF-8 bytes. {@code data/text/hashes.json} has the values both sides are
 * tested with.
 */
public final class SourceHash {
    private static final long PRIME32_1 = 0x9E3779B1L;
    private static final long PRIME32_2 = 0x85EBCA77L;
    private static final long PRIME32_3 = 0xC2B2AE3DL;
    private static final long PRIME64_1 = 0x9E3779B185EBCA87L;
    private static final long PRIME64_2 = 0xC2B2AE3D27D4EB4FL;
    private static final long PRIME64_3 = 0x165667B19E3779F9L;
    private static final long PRIME64_4 = 0x85EBCA77C2B2AE63L;
    private static final long PRIME64_5 = 0x27D4EB2F165667C5L;
    private static final long PRIME_MX1 = 0x165667919E3779F9L;
    private static final long PRIME_MX2 = 0x9FB21C651E98DF25L;

    private static final ByteBuffer SECRET = secret(
            "b8fe6c3923a44bbe7c01812cf721ad1cded46de9839097db7240a4a4b7b3671f"
                    + "cb79e64eccc0e578825ad07dccff7221b8084674f743248ee03590e6813a264c"
                    + "3c2852bb91c300cb88d0658b1b532ea371644897a20df94e3819ef46a9deacd8"
                    + "a8fa763fe39c343ff9dcbbc7c70b4f1d8a51e04bcdb45931c89f7ec9d9787364"
                    + "eac5ac8334d3ebc3c581a0fffa1363eb170ddd51b7f0da49d316552629d4689e"
                    + "2b16be587d47a1fc8ff8b8d17ad031ce45cb3a8f95160428afd7fbcabb4b407e");
    private static final int STRIPE = 64;
    private static final int STRIPES_IN_BLOCK = (192 - STRIPE) / 8;

    private SourceHash() {}

    /** Sixteen hex digits, as the lock and the keys have it. */
    public static String hex(String text) {
        String digits = Long.toHexString(of(text));
        return "0000000000000000".substring(digits.length()) + digits;
    }

    public static long of(String text) {
        return of(text.getBytes(StandardCharsets.UTF_8));
    }

    public static long of(byte[] bytes) {
        return of(ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN), bytes.length);
    }

    /** @param in the least byte of a number first; the text is its first {@code length} bytes */
    public static long of(ByteBuffer in, int length) {
        if (length <= 16) {
            return upTo16(in, length);
        }
        long hash = length * PRIME64_1;
        if (length <= 128) {
            for (int from = (length - 1) / 32 * 16; from >= 0; from -= 16) {
                hash += mix16(in, from, from * 2) + mix16(in, length - 16 - from, from * 2 + 16);
            }
            return avalanche(hash);
        }
        if (length <= 240) {
            for (int from = 0; from < 128; from += 16) {
                hash += mix16(in, from, from);
            }
            hash = avalanche(hash);
            for (int from = 128; from + 16 <= length; from += 16) {
                hash += mix16(in, from, from - 128 + 3);
            }
            return avalanche(hash + mix16(in, length - 16, 136 - 17));
        }
        return over240(in, length);
    }

    private static long upTo16(ByteBuffer in, int length) {
        if (length > 8) {
            long low = in.getLong(0) ^ SECRET.getLong(24) ^ SECRET.getLong(32);
            long high = in.getLong(length - 8) ^ SECRET.getLong(40) ^ SECRET.getLong(48);
            return avalanche(length + Long.reverseBytes(low) + high + fold(low, high));
        }
        if (length >= 4) {
            long both = (in.getInt(length - 4) & 0xFFFFFFFFL) + ((long) in.getInt(0) << 32);
            long hash = both ^ SECRET.getLong(8) ^ SECRET.getLong(16);
            hash ^= Long.rotateLeft(hash, 49) ^ Long.rotateLeft(hash, 24);
            hash *= PRIME_MX2;
            hash ^= (hash >>> 35) + length;
            hash *= PRIME_MX2;
            return hash ^ hash >>> 28;
        }
        long hash;
        if (length > 0) {
            int first = in.get(0) & 0xFF;
            int middle = in.get(length >> 1) & 0xFF;
            int last = in.get(length - 1) & 0xFF;
            int all = first << 16 | middle << 24 | last | length << 8;
            hash = (all ^ SECRET.getInt(0) ^ SECRET.getInt(4)) & 0xFFFFFFFFL;
        } else {
            hash = SECRET.getLong(56) ^ SECRET.getLong(64);
        }
        hash = (hash ^ hash >>> 33) * PRIME64_2;
        hash = (hash ^ hash >>> 29) * PRIME64_3;
        return hash ^ hash >>> 32;
    }

    private static long over240(ByteBuffer in, int length) {
        long[] sums = {
            PRIME32_3, PRIME64_1, PRIME64_2, PRIME64_3, PRIME64_4, PRIME32_2, PRIME64_5, PRIME32_1
        };
        int stripes = (length - 1) / STRIPE;
        for (int stripe = 0; stripe < stripes; stripe++) {
            int inBlock = stripe % STRIPES_IN_BLOCK;
            if (inBlock == 0 && stripe > 0) {
                scramble(sums);
            }
            add(sums, in, stripe * STRIPE, inBlock * 8);
        }
        if (stripes % STRIPES_IN_BLOCK == 0) {
            scramble(sums);
        }
        add(sums, in, length - STRIPE, 192 - STRIPE - 7);
        long hash = length * PRIME64_1;
        for (int i = 0; i < 4; i++) {
            int secret = 11 + 16 * i;
            hash += fold(sums[2 * i] ^ SECRET.getLong(secret), sums[2 * i + 1] ^ SECRET.getLong(secret + 8));
        }
        return avalanche(hash);
    }

    private static void add(long[] sums, ByteBuffer in, int at, int secret) {
        for (int i = 0; i < 8; i++) {
            long value = in.getLong(at + 8 * i);
            long key = value ^ SECRET.getLong(secret + 8 * i);
            sums[i ^ 1] += value;
            sums[i] += (key & 0xFFFFFFFFL) * (key >>> 32);
        }
    }

    private static void scramble(long[] sums) {
        for (int i = 0; i < 8; i++) {
            sums[i] = (sums[i] ^ sums[i] >>> 47 ^ SECRET.getLong(192 - STRIPE + 8 * i)) * PRIME32_1;
        }
    }

    private static long mix16(ByteBuffer in, int at, int secret) {
        return fold(in.getLong(at) ^ SECRET.getLong(secret), in.getLong(at + 8) ^ SECRET.getLong(secret + 8));
    }

    /** Both halves of the 128 bit product in one. */
    private static long fold(long a, long b) {
        long aLow = a & 0xFFFFFFFFL;
        long aHigh = a >>> 32;
        long bLow = b & 0xFFFFFFFFL;
        long bHigh = b >>> 32;
        long middle = aHigh * bLow + (aLow * bLow >>> 32);
        long other = aLow * bHigh + (middle & 0xFFFFFFFFL);
        return a * b ^ aHigh * bHigh + (middle >>> 32) + (other >>> 32);
    }

    private static long avalanche(long hash) {
        hash = (hash ^ hash >>> 37) * PRIME_MX1;
        return hash ^ hash >>> 32;
    }

    private static ByteBuffer secret(String hex) {
        byte[] bytes = new byte[hex.length() / 2];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) Integer.parseInt(hex.substring(2 * i, 2 * i + 2), 16);
        }
        return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
    }
}
