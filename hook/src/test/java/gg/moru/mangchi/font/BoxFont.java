package gg.moru.mangchi.font;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/** Makes a font in which every letter is the same box: half of its square wide, and seven tenths high. */
final class BoxFont {
    private BoxFont() {}

    private interface Writing {
        void to(DataOutputStream out) throws IOException;
    }

    private static byte[] table(Writing writing) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        writing.to(new DataOutputStream(bytes));
        return bytes.toByteArray();
    }

    private static void shorts(DataOutputStream out, int... values) throws IOException {
        for (int value : values) {
            out.writeShort(value);
        }
    }

    /** Called "Test", with {@code more} beside those letters that every font has to have. */
    static byte[] of(String more) throws IOException {
        int[] letters = (more + "AZaz09H").chars().distinct().sorted().toArray();
        byte[] box = table(out -> {
            shorts(out, 1, 0, 0, 500, 700, 3, 0);
            out.write(new byte[] {1, 1, 1, 1});
            shorts(out, 0, 0, 500, 0, 0, 700, 0, -700);
        });
        int count = letters.length + 1;
        Map<String, byte[]> tables = new LinkedHashMap<>();
        tables.put("head", table(out -> {
            out.write(new byte[18]);
            shorts(out, 1000);
            out.write(new byte[30]);
            shorts(out, 1, 0);
        }));
        tables.put("hhea", table(out -> {
            out.write(new byte[34]);
            shorts(out, count);
        }));
        tables.put("maxp", table(out -> {
            shorts(out, 1, 0, count);
            out.write(new byte[26]);
        }));
        tables.put("hmtx", table(out -> {
            for (int i = 0; i < count; i++) {
                shorts(out, 600, 0);
            }
        }));
        tables.put("loca", table(out -> {
            out.writeInt(0);
            for (int i = 0; i < count; i++) {
                out.writeInt(i * box.length);
            }
        }));
        tables.put("glyf", table(out -> {
            for (int i = 1; i < count; i++) {
                out.write(box);
            }
        }));
        tables.put("name", table(out -> {
            shorts(out, 0, 1, 18, 3, 1, 0x409, 1, 8, 0);
            out.write("Test".getBytes(StandardCharsets.UTF_16BE));
        }));
        tables.put("cmap", table(out -> {
            shorts(out, 0, 1, 3, 10, 0, 12, 12, 0);
            out.writeInt(16 + 12 * letters.length);
            out.writeInt(0);
            out.writeInt(letters.length);
            for (int i = 0; i < letters.length; i++) {
                out.writeInt(letters[i]);
                out.writeInt(letters[i]);
                out.writeInt(i + 1);
            }
        }));
        return table(out -> {
            out.writeInt(0x00010000);
            shorts(out, tables.size(), 0, 0, 0);
            int at = 12 + 16 * tables.size();
            for (Map.Entry<String, byte[]> one : tables.entrySet()) {
                out.writeBytes(one.getKey());
                out.writeInt(0);
                out.writeInt(at);
                out.writeInt(one.getValue().length);
                at += one.getValue().length;
            }
            for (byte[] one : tables.values()) {
                out.write(one);
            }
        });
    }
}
