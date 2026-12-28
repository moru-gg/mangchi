package gg.moru.mangchi.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gg.moru.mangchi.core.Switch;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The usual player, who has never turned on that he can change texts. */
class NothingEditedTest {
    @TempDir
    Path folder;

    private static int registered(String list) throws ReflectiveOperationException {
        Field field = GameLanguage.class.getDeclaredField(list);
        field.setAccessible(true);
        return ((Collection<?>) field.get(null)).size();
    }

    @Test
    void nothingIsReadWrittenOrInTheWay() throws Exception {
        Path file = folder.resolve("mangchi/edits/ko_kr.json");
        OneGame.write(file, OneGame.edits(OneGame.edit("item.create.cog", "Cog", "톱니바퀴")));
        OneGame game = new OneGame(folder, "\"off\": []");
        game.file("create", "en_us", "item.create.cog", "Cog");
        game.file("create", "ko_kr", "item.create.cog", "톱니");
        int whenRead = registered("WHEN_READ");
        int whenUsed = registered("WHEN_USED");
        Edited.from(game.translations);
        Edited.turn();
        game.read();
        assertTrue(game.translations.getCanEdit(), "it could be turned on");

        Object language = GameLanguage.on();
        assertEquals("톱니", game.says("item.create.cog"));
        assertNull(game.translations.getTranslator());
        assertEquals(whenRead, registered("WHEN_READ"));
        assertEquals(whenUsed, registered("WHEN_USED"));
        assertTrue(Thread.getAllStackTraces().keySet().stream().noneMatch(thread -> thread.getName().equals("mangchi edits")));

        // Something else is turned, and the original is shown.
        game.translations.turn(Switch.NOTICES, false);
        Edited.turn();
        Original.show(Original.prepare(), gg.moru.mangchi.StandIn.LOG);
        Original.hide(gg.moru.mangchi.StandIn.LOG);
        assertSame(language, GameLanguage.on());
        assertEquals("java.util.HashMap", game.run("return ((ClientLanguage) Language.getInstance()).rows().getClass().getName();"));

        // Another one of its files would be here if anybody had looked: that one cannot be read.
        OneGame.write(file, "{");
        game.translations.turn(Switch.TRANSLATOR, false);
        Edited.turn();
        game.read();
        assertEquals("{", new String(Files.readAllBytes(file)));
        assertFalse(Files.list(file.getParent()).anyMatch(other -> !other.equals(file)));
        game.close();
    }
}
