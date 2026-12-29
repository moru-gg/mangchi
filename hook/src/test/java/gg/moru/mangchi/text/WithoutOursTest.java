package gg.moru.mangchi.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.core.SourceHash;
import gg.moru.mangchi.core.Switch;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Somebody wants to see what the game would be without our translations: of a mod that says some of its texts in Korean
 * itself, of its code and of a quest.
 */
class WithoutOursTest {
    private static final String CODE = "Only one train";
    private static final String QUEST = "Claim rewards";
    private static final String TITLE = "Engineer";
    /** What the mod says itself, and what we make of that. */
    private static final String ITS_BELT = "벨트";
    private static final String BELT = "컨베이어 벨트";

    @TempDir
    Path folder;
    private OneGame game;

    private void start(String settings) throws Exception {
        Files.createDirectories(folder.resolve("mods"));
        try (ZipOutputStream mod = new ZipOutputStream(Files.newOutputStream(folder.resolve("mods/create.jar")))) {
            put(mod, "assets/create/lang/en_us.json", "{\"item.create.cog\": \"Cog\", \"item.create.belt\": \"Belt\"}");
            put(mod, "assets/create/lang/ko_kr.json", "{\"item.create.belt\": \"" + ITS_BELT + "\"}");
        }
        Path made = folder.resolve("made.json.gz");
        try (OutputStream file = new GZIPOutputStream(Files.newOutputStream(made))) {
            file.write(("{\"mods\": {\"create\": {\"lang\": {\"item.create.cog\": [[\"톱니\"]], \"item.create.belt\": [[\"" + BELT + "\", null, 1]],"
                    + " \"" + Source.key("create", CODE) + "\": [[\"열차 하나만\"]]}}},"
                    + " \"shown\": {\"" + SourceHash.hex(QUEST) + "\": \"보상 받기\", \"" + SourceHash.hex(TITLE) + "\": \"기술자\"},"
                    + " \"words\": {\"said\": [\"" + SourceHash.hex(TITLE) + "\"]}}").getBytes(StandardCharsets.UTF_8));
        }
        OneGame.write(folder.resolve("mangchi/launcher.json"), "{\"format\": 1, \"first\": [\"" + made.toString().replace('\\', '/') + "\"]}");
        game = new OneGame(folder, settings);
        game.file("create", "en_us", "item.create.cog", "Cog");
        game.file("create", "en_us", "item.create.belt", "Belt");
        game.file("create", "ko_kr", "item.create.belt", ITS_BELT);
        game.translations.whenChanged(GameLanguage::readAgain);
        game.withOurs();
        game.read();
        Drawn.done();
    }

    private static void put(ZipOutputStream zip, String path, String text) throws Exception {
        zip.putNextEntry(new ZipEntry(path));
        zip.write(text.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    @AfterEach
    void end() throws InterruptedException {
        game.close();
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    /** All that is seen in one frame. */
    private String seen() {
        String seen = String.join(", ", game.says("item.create.cog"), game.says("item.create.belt"), Drawn.text(Written.of("create", CODE)),
                Drawn.shown(QUEST), Drawn.text("- " + QUEST));
        Drawn.done();
        return seen;
    }

    private static final String WITH = "톱니, " + BELT + ", 열차 하나만, 보상 받기, - 보상 받기";
    private static final String WITHOUT = "Cog, " + ITS_BELT + ", " + CODE + ", " + QUEST + ", - " + QUEST;
    private static final String ORIGINAL = "Cog, Belt, " + CODE + ", " + QUEST + ", - " + QUEST;

    /** Until then all is as it was, and nothing is seen without the rest. */
    private void turn(boolean isOn) throws InterruptedException {
        String before = seen();
        game.translations.turn(Switch.MORU, isOn);
        game.until(() -> !seen().equals(before));
        assertEquals(isOn ? WITH : WITHOUT, seen());
    }

    @Test
    void allOfItGoesAndComesBackWithTheSameFrame() throws Exception {
        start("\"off\": []");
        assertEquals(WITH, seen());
        for (int i = 0; i < 2; i++) {
            turn(false);
            Original.show(Original.prepare(), StandIn.LOG);
            assertEquals(ORIGINAL, seen(), "the key shows English as ever");
            Original.hide(StandIn.LOG);
            assertEquals(WITHOUT, seen());
            game.read();
            assertEquals(WITHOUT, seen(), "the game has read all its packs");
            turn(true);
            Original.show(Original.prepare(), StandIn.LOG);
            assertEquals(ORIGINAL, seen());
            Original.hide(StandIn.LOG);
            assertEquals(WITH, seen());
        }
    }

    @Test
    void aGameThatStartsWithoutKnowsWhatItReadsAllTheSame() throws Exception {
        start("\"off\": [\"moru\"]");
        assertEquals(WITHOUT, seen());
        assertFalse(game.run("return ((ClientLanguage) Language.getInstance()).rows().values();").contains(BELT));
        // One word is known for ours only where the game reads it, and what he types is his.
        String title = Written.read(TITLE);
        String typed = Kept.typed(new String(QUEST));
        assertEquals(TITLE, Drawn.text(title));
        turn(true);
        assertEquals("기술자", Drawn.text(title));
        assertEquals(QUEST, Drawn.text(typed));
    }
}
