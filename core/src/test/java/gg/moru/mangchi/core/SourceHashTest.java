package gg.moru.mangchi.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class SourceHashTest {
    private static final Pattern ROW = Pattern.compile("\\[\"([0-9a-f]{16})\", \"((?:[^\"\\\\]++|\\\\.)*+)\"]");

    /** The values come from the app's lock. */
    @Test
    void isTheHashOfTheLock() throws Exception {
        Path file = Paths.get("..", "data", "text", "hashes.json");
        String json = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        Matcher row = ROW.matcher(json);
        int rows = 0;
        while (row.find()) {
            String text = row.group(2).replace("\\n", "\n");
            assertEquals(row.group(1), String.format("%016x", SourceHash.of(text)), text.length() + ": " + text);
            rows++;
        }
        assertEquals(58, rows);
    }
}
