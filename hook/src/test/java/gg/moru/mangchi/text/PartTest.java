package gg.moru.mangchi.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gg.moru.mangchi.core.SourceHash;
import java.util.Collections;
import java.util.Random;
import org.junit.jupiter.api.Test;

class PartTest {
    private final Random random = new Random(7);

    /** However a text is cut, all its parts say the whole translation, and nothing twice. */
    @Test
    void partsSayTheWholeTranslation() {
        for (int round = 0; round < 20_000; round++) {
            String english = text("ab cd, e: f§\n%", 1 + random.nextInt(24));
            String korean = text("가나 다라, 마: 바§\n%\uD83C\uDF89", random.nextInt(24));
            Drawn.use(new Language(Collections.singletonMap("moru.test." + SourceHash.hex(english), korean), true));
            String marked = new String(english);
            new Origin.Text(marked, new Source("test", english));
            StringBuilder all = new StringBuilder();
            StringBuilder same = new StringBuilder();
            for (int from = 0; from < english.length(); ) {
                int to = from + 1 + random.nextInt(english.length() - from);
                String part = Written.substring(marked, from, to);
                same.append(part);
                all.append(Drawn.text(part));
                from = to;
            }
            assertEquals(english, same.toString());
            assertEquals(korean, all.toString(), english);
        }
    }

    /** What a mod gets for what fits is never longer than its text, and something when something fitted. */
    @Test
    void whatFitsIsABeginningOrAnEnd() {
        for (int round = 0; round < 20_000; round++) {
            String english = text("ab cd, e: f", 1 + random.nextInt(24));
            String korean = text("가나 다라, 마: 바", 1 + random.nextInt(24));
            int fits = random.nextInt(korean.length() + 1);
            String beginning = Part.fitting(english, korean, korean.substring(0, fits));
            assertTrue(english.startsWith(beginning));
            assertEquals(fits == 0, beginning.isEmpty());
        }
        Drawn.use(Language.NONE);
    }

    private String text(String letters, int length) {
        StringBuilder text = new StringBuilder();
        while (text.length() < length) {
            text.appendCodePoint(letters.codePointAt(random.nextInt(letters.length())));
        }
        return text.toString();
    }
}
