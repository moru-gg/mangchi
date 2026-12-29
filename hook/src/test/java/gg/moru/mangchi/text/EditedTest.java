package gg.moru.mangchi.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.core.SourceHash;
import gg.moru.mangchi.core.Switch;
import gg.moru.mangchi.core.TextRow;
import gg.moru.mangchi.core.TextRows;
import gg.moru.mangchi.modpack.OpenPage;
import gg.moru.mangchi.search.Search;
import gg.moru.mangchi.search.SearchRewriter;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Texts that a player has changed by hand, in a game with one mod, a quest and a text in code. */
class EditedTest {
    private static final String CODE = "moru.create." + SourceHash.hex("Only one train");
    private static final String COUNT = "moru.create." + SourceHash.hex("Only %d trains");
    private static final String QUEST = "moru.shown." + SourceHash.hex("Claim rewards");

    @TempDir
    Path folder;
    private OneGame game;

    @BeforeEach
    void start() throws Exception {
        OneGame.write(folder.resolve("mangchi/edits/ko_kr.json"), OneGame.edits(
                OneGame.edit("item.create.cog", "Cog", "톱니바퀴"), OneGame.edit("item.create.old", "Another name", "헌 것"),
                OneGame.edit(CODE, "Only one train", "열차 한 대만"), OneGame.edit(QUEST, "Claim rewards", "보상 받기")));
        OneGame.write(folder.resolve("config/ftbquests/quests/chapters/first.snbt"),
                "{ id: \"0A\" title: \"Welcome aboard\" quests: [{ id: \"0B\" title: \"Claim rewards\" }] }");
        game = new OneGame(folder, "\"on\": [\"translator\"]");
        game.file("create", "en_us", "item.create.cog", "Cog");
        game.file("create", "ko_kr", "item.create.cog", "톱니");
        game.file("create", "en_us", "item.create.old", "A name");
        game.file("create", "ko_kr", "item.create.old", "이름");
        game.file("create", "en_us", "item.create.new", "New");
        game.file("create", "en_us", CODE, "Only one train");
        game.file("create", "ko_kr", CODE, "열차 하나만");
        game.file("create", "en_us", COUNT, "Only %d trains");
        game.file("create", "ko_kr", COUNT, "열차 %d대만");
        game.file("moru", "ko_kr", "moru.shown." + SourceHash.hex("A sword made by hand"), "손으로 만든 검");
        game.file("minecraft", "en_us", "gui.done", "Done");
        game.file("minecraft", "ko_kr", "gui.done", "완료");
        Edited.from(game.translations);
        game.until(() -> game.translations.getTranslator() != null);
    }

    @AfterEach
    void end() throws InterruptedException {
        game.close();
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    private void readAndWait() throws InterruptedException {
        game.read();
        game.until(() -> game.says("item.create.cog").equals("톱니바퀴"));
    }

    private int times() {
        return Integer.parseInt(game.run("return Packs.ONLY.times;"));
    }

    @Test
    void theyLieOverAllThatTheLanguageHas() throws Exception {
        game.read();
        assertEquals("보상 받기", Drawn.shown("Claim rewards"), "nobody has translated it, and its key says what it is in English");
        assertEquals("열차 한 대만", game.says(CODE));
        game.until(() -> game.says("item.create.cog").equals("톱니바퀴"));
        assertEquals("이름", game.says("item.create.old"), "its English is another one by now");
        assertEquals("New", game.says("item.create.new"));
        assertEquals("완료", game.says("gui.done"));
        assertEquals("item.create.none", game.says("item.create.none"));
    }

    @Test
    void aTextIsThereAtOnceAndNoFileIsRead() throws Exception {
        readAndWait();
        int times = times();
        Object before = GameLanguage.on();
        game.put("gui.done", "Done", "완료", "다 됐어요");
        assertEquals("다 됐어요", game.says("gui.done"));
        assertTrue(before != GameLanguage.on(), "or whoever has kept the text goes on with it");

        game.put("item.create.new", "New", null, "새 것");
        game.put(CODE, "Only one train", "열차 하나만", "기차 한 대만");
        assertEquals("새 것", game.says("item.create.new"));
        assertEquals("기차 한 대만", game.says(CODE));
        assertEquals("기차 한 대만", new Source("create", "Only one train").in(Drawn.language()));

        game.translations.getTranslator().getEdits().undo();
        assertEquals("열차 한 대만", game.says(CODE));
        game.translations.getTranslator().getEdits().drop(Collections.singletonList(CODE));
        assertEquals("열차 하나만", game.says(CODE));
        assertEquals("열차 %s대만", game.says(COUNT));
        game.put(COUNT, "Only %d trains", "열차 %s대만", "기차 %d대만");
        assertEquals("기차 %s대만", game.says(COUNT));
        assertEquals(times, times());
    }

    /** JEI has made its index of names before. */
    @Test
    void whatHasAnotherNameNowIsStillFoundInEnglishByItsOldOne() throws Exception {
        SearchRewriter.start(game.about, game.translations);
        Search.show(true);
        readAndWait();
        game.until(() -> Search.contains("톱니바퀴", "cog"));
        game.put("item.create.cog", "Cog", "톱니", "기어");
        game.until(() -> Search.contains("기어", "cog"));
        assertTrue(Search.contains("톱니바퀴", "cog"));
        assertTrue(Search.contains("톱니바퀴", "기어"));
        assertFalse(Search.contains("이름", "cog"));
    }

    /** Whether he turns off this alone, or all that is not from the mods. */
    @ParameterizedTest
    @EnumSource(value = Switch.class, names = {"TRANSLATOR", "MORU"})
    void turnedOffTheTranslationIsBackAndTheTextsWait(Switch one) throws Exception {
        readAndWait();
        game.translations.turn(one, false);
        Edited.turn();
        assertEquals("톱니", game.says("item.create.cog"));
        assertEquals("열차 하나만", game.says(CODE));
        assertEquals("Claim rewards", Drawn.shown("Claim rewards"));
        assertEquals("java.util.HashMap", game.run("return ((ClientLanguage) Language.getInstance()).rows().getClass().getName();"));
        game.read();
        assertEquals("톱니", game.says("item.create.cog"));

        game.translations.turn(one, true);
        Edited.turn();
        game.until(() -> game.says("item.create.cog").equals("톱니바퀴"));
        assertEquals("열차 한 대만", game.says(CODE));
        assertEquals("보상 받기", Drawn.shown("Claim rewards"));
    }

    @Test
    void theOriginalStaysTheOriginal() throws Exception {
        readAndWait();
        Original.show(Original.prepare(), StandIn.LOG);
        assertEquals("Cog", game.says("item.create.cog"));
        game.put("item.create.new", "New", null, "새 것");
        assertEquals("New", game.says("item.create.new"), "the key is still held");
        Original.hide(StandIn.LOG);
        assertEquals("새 것", game.says("item.create.new"));
        assertEquals("톱니바퀴", game.says("item.create.cog"));
        assertEquals("Cog", LanguageFiles.englishRows().get("item.create.cog"));
        assertNull(LanguageFiles.englishRows().get(QUEST));
    }

    @Test
    void theyStayWhenTheLanguageIsReadAgain() throws Exception {
        readAndWait();
        game.file("create", "ko_kr", "item.create.new", "새로 온 번역");
        GameLanguage.readAgain();
        game.until(() -> game.says("item.create.new").equals("새로 온 번역"));
        assertEquals("톱니바퀴", game.says("item.create.cog"));

        game.file("create", "en_us", "item.create.cog", "Cogwheel");
        game.read();
        assertEquals("톱니", game.says("item.create.cog"));
        game.file("create", "en_us", "item.create.old", "Another name");
        game.read();
        game.until(() -> game.says("item.create.old").equals("헌 것"));
        assertEquals("톱니", game.says("item.create.cog"), "the mod has another text there now");
        assertEquals(4, game.translations.getTranslator().getEdits().getAll().size());
    }

    @Test
    void anotherLanguageHasNoneOfThem() throws Exception {
        readAndWait();
        game.file("create", "ja_jp", "item.create.cog", "歯車");
        game.translations.remember("ja_jp");
        Edited.turn();
        game.run("LanguageManager.ONLY.code = \"ja_jp\"; return null;");
        game.read();
        assertEquals("歯車", game.says("item.create.cog"));
        game.until(() -> game.translations.getTranslator() != null);
        assertEquals("歯車", game.says("item.create.cog"));
        assertEquals("Only one train", game.says(CODE));
    }

    /** Universal Enchants does so. Its own class knows nothing of rows. */
    @Test
    void whatAModHasPutAroundTheLanguageStays() throws Exception {
        readAndWait();
        game.run("Language around = new Levels(Language.getInstance()); Language.inject(around); return null;");
        game.put("item.create.new", "New", null, "새 것");
        assertEquals("새 것", game.run("return Language.getInstance().getOrDefault(\"item.create.new\");"));
        assertEquals("7", game.run("return Language.getInstance().getOrDefault(\"level.7\");"));
        assertEquals("Levels", game.run("return Language.getInstance().getClass().getSimpleName();"));
    }

    @Test
    void whatElseALanguageKnowsStays() throws Exception {
        game.file("create", "en_us", "rich.create.tip", "Shown in red");
        game.file("create", "en_us", "rich.create.other", "Shown in blue");
        readAndWait();
        game.run("((ClientLanguage) Language.getInstance()).mixedIn = \"of a mod\"; ((ClientLanguage) Language.getInstance()).rows().put(\"mod.own\", \"later\"); return null;");
        game.until(() -> LanguageFiles.englishIfHere() != null);
        game.put("rich.create.tip", "Shown in red", null, "빨갛게 보여요");
        String parts = "ClientLanguage on = (ClientLanguage) Language.getInstance(); return on.part(\"rich.create.tip\") + \" \" + on.part(\"rich.create.other\") + \" \" + on.mixedIn;";
        assertEquals("빨갛게 보여요", game.says("rich.create.tip"));
        assertEquals("null Shown in blue of a mod", game.run(parts), "or NeoForge goes on with the parts");
        assertEquals("later", game.says("mod.own"));
        game.translations.getTranslator().getEdits().undo();
        assertEquals("Shown in red Shown in blue of a mod", game.run(parts));
    }

    /** As Patchouli makes them once, for a page that is open. */
    public static final class Lines {
        private final String text;

        public Lines(Object screen, Object key, int x, int y, int width, int lineHeight, int color) {
            text = GameLanguage.text((String) key);
        }
    }

    @Test
    void theLinesOfAnOpenPageAreMadeAgain() throws Exception {
        readAndWait();
        Lines lines = new Lines(null, "item.create.new", 0, 0, 116, 9, 0);
        Object madeOf = OpenPage.madeOf(null, "item.create.new", 0, 0, 116, 9, 0);
        assertSame(lines, OpenPage.shown(lines, madeOf));
        for (String text : new String[] {"새 것", "더 새 것"}) {
            game.put("item.create.new", "New", null, text);
            assertEquals(text, ((Lines) OpenPage.shown(lines, madeOf)).text);
        }
        assertSame(OpenPage.shown(lines, madeOf), OpenPage.shown(lines, madeOf), "once for each change, and not for each frame");
    }

    @Test
    void theRowsOfALanguageAreAllThereAndNotCopied() throws Exception {
        readAndWait();
        Map<String, String> under = Edited.under();
        game.put(QUEST, "Claim rewards", null, "보상 챙기기");
        assertSame(under, Edited.under());
        assertEquals(under.size() + 1, Integer.parseInt(game.run("return ((ClientLanguage) Language.getInstance()).rows().size();")));
        assertEquals("true", game.run("Map<String, String> rows = ((ClientLanguage) Language.getInstance()).rows(); Map<String, String> copy = new HashMap<>(rows);"
                + " return copy.size() == rows.size() && copy.equals(rows) && copy.get(\"item.create.cog\").equals(\"톱니바퀴\") && rows.containsKey(\"" + QUEST + "\");"));
    }

    @Test
    void allTextsAreThereWithWhoseTheyAre() throws Exception {
        game.file("other", "en_us", "item.create.addon", "Of another mod");
        readAndWait();
        CompletableFuture<TextRows> asked = game.translations.getTexts().rows();
        assertSame(asked, game.translations.getTexts().rows());
        game.until(asked::isDone);
        TextRows rows = asked.get();
        assertSame(asked, game.translations.getTexts().rows(), "a screen may ask in every frame");
        TextRow cog = rows.get("item.create.cog");
        assertEquals("create Cog 톱니바퀴 톱니", String.join(" ", cog.getMod(), cog.getSource(), cog.getShown(), cog.getTranslation()));
        assertEquals("other", rows.get("item.create.addon").getMod(), "by its file and not by its key");
        assertFalse(rows.get("item.create.addon").isTranslated());
        assertEquals("minecraft", rows.get("gui.done").getMod());
        assertEquals("보상 받기", rows.get(QUEST).getShown());
        assertEquals("", rows.get(QUEST).getMod());
        Set<String> found = new HashSet<>();
        rows.find("Welcome aboard", Collections.emptyList()).forEach(row -> found.add(row.getSource()));
        assertEquals(Collections.singleton("Welcome aboard"), found, "a quest that nobody has translated");

        // Of what a script has put together only the translation is here, until the game draws it.
        assertEquals(Collections.emptyList(), rows.find("손으로 만든 검", Collections.emptyList()));
        assertEquals("손으로 만든 검", Drawn.text("A sword made by hand"));
        assertEquals("A sword made by hand", rows.find("손으로 만든 검", Collections.emptyList()).get(0).getSource());

        game.put("item.create.cog", "Cog", "톱니", "톱니 하나");
        assertEquals("톱니 하나", rows.get("item.create.cog").getShown());
        assertNotNull(rows.find("톱니 하나", Collections.emptyList()).get(0));
    }
}
