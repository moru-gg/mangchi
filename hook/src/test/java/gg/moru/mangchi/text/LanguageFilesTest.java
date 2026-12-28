package gg.moru.mangchi.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LanguageFilesTest {
    private final Map<String, Map<String, String>> files = new HashMap<>();
    /** How often the game has read English and nothing else. */
    private int times;

    /** As the game does it. Every string is a new one, as those of a file are. */
    private Object read(Object packs, List<?> languages) {
        times += languages.size() == 1 ? 1 : 0;
        Map<String, String> rows = new HashMap<>();
        for (Object language : languages) {
            files.get(language).forEach((key, text) -> rows.put(new String(key), new String(text)));
        }
        return GameLanguage.read(rows);
    }

    private Map<?, ?> load(String... languages) throws ReflectiveOperationException {
        MethodHandle game = MethodHandles.lookup().findVirtual(LanguageFilesTest.class, "read",
                MethodType.methodType(Object.class, Object.class, List.class)).bindTo(this);
        return (Map<?, ?>) LanguageFiles.load(game.asSpreader(Object[].class, 2).asType(MethodType.methodType(Object.class, Object[].class)),
                new Object[] {null, Arrays.asList(languages)});
    }

    @BeforeEach
    void start() {
        files.put("en_us", new HashMap<>());
        files.get("en_us").put("item.cog", "Cog");
        files.get("en_us").put("item.new", "Not translated yet");
        files.put("ko_kr", Collections.singletonMap("item.cog", "톱니"));
    }

    @Test
    void englishIsThereBeforeAnybodyAsks() throws ReflectiveOperationException {
        load("en_us", "ko_kr");
        LanguageFiles.ready();
        LanguageFiles.ready();
        assertEquals("Cog", ((Map<?, ?>) Original.prepare()).get("item.cog"));
        assertEquals(1, times);

        files.get("en_us").put("item.cog", "Cogwheel");
        load("en_us", "ko_kr");
        LanguageFiles.ready();
        times = 0;
        assertEquals("Cogwheel", ((Map<?, ?>) Original.prepare()).get("item.cog"));
        assertEquals(0, times);
    }

    @Test
    void aGameInEnglishNeedsNoOther() throws ReflectiveOperationException {
        load("en_us");
        times = 0;
        LanguageFiles.ready();
        assertEquals(0, times);
    }

    /** A large modpack has some hundred thousand rows. */
    @Test
    void englishTakesWhatTheGameHasAlready() throws ReflectiveOperationException {
        Map<?, ?> game = load("en_us", "ko_kr");
        Map<?, ?> english = (Map<?, ?>) Original.prepare();
        assertEquals("Cog", english.get("item.cog"));
        Map<Object, Object> keys = new HashMap<>();
        game.keySet().forEach(key -> keys.put(key, key));
        english.keySet().forEach(key -> assertSame(keys.get(key), key));
        assertSame(game.get("item.new"), english.get("item.new"));
    }
}
