package gg.moru.mangchi.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import gg.moru.mangchi.StandIn;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** By which keys a game takes its texts for a frame, when a thing and the title of its page are called the same. */
class AskedTest {
    private static final String THING = "item.create.cog";
    private static final String PAGE = "create.page.cog";

    @TempDir
    Path folder;
    private OneGame game;

    @BeforeEach
    void start() throws Exception {
        OneGame.write(folder.resolve("mangchi/edits/ko_kr.json"), OneGame.edits(OneGame.edit("item.create.own", "Own", "내 것")));
        game = new OneGame(folder, "\"on\": [\"translator\"]");
        for (String key : new String[] {THING, PAGE, "rich.create.cog"}) {
            game.file("create", "en_us", key, "Cog");
            game.file("create", "ko_kr", key, "톱니");
        }
        game.file("create", "en_us", "item.create.own", "Own");
        game.file("minecraft", "en_us", "gui.done", "Done");
        game.file("minecraft", "ko_kr", "gui.done", "완료");
        Edited.from(game.translations);
        game.until(() -> game.translations.getTranslator() != null);
        game.read();
        game.until(() -> game.says("item.create.own").equals("내 것"));
    }

    @AfterEach
    void end() throws InterruptedException {
        game.close();
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    /** Which object the game has for its language, in both places. */
    private String on() {
        return game.run("return System.identityHashCode(Language.getInstance()) + \" \" + System.identityHashCode(I18n.on());");
    }

    @Test
    void whatIsInATooltipIsTakenLastAndWhatIsOverTheWorldFirst() throws Exception {
        CompletableFuture<List<String>> beside = Asked.next(false);
        CompletableFuture<List<String>> inTooltip = Asked.next(true);
        assertEquals("완료", game.says("gui.done"));
        Asked.drawing();
        assertEquals("톱니", game.says(PAGE));
        assertEquals("톱니", game.says(THING));
        assertEquals("내 것", game.says("item.create.own"));
        assertEquals("create.none", game.says("create.none"));
        // Another screen lies over this one.
        Asked.drawing();
        assertEquals("톱니", game.says(THING));
        assertFalse(beside.isDone(), "there is more to come in this frame");
        Drawn.done();
        assertEquals(Arrays.asList(PAGE, THING, "item.create.own", "gui.done"), beside.get());
        assertEquals(Arrays.asList(THING, "item.create.own", PAGE, "gui.done"), inTooltip.get());
    }

    @Test
    void whoeverKeepsATextTakesItAgainAndAfterThatNothingIsLeft() throws Exception {
        Object language = GameLanguage.on();
        String before = on();
        CompletableFuture<List<String>> asked = Asked.next(false);
        assertNotEquals(before.split(" ")[0], on().split(" ")[0], "or a title goes on with what it has made of its text");
        assertNotEquals(before.split(" ")[1], on().split(" ")[1]);
        assertSame(language, GameLanguage.on(), "nobody is told of it");
        Drawn.done();
        assertEquals(before, on());
        game.says(THING);
        Drawn.done();
        assertEquals(Collections.emptyList(), asked.get());
    }

    @Test
    void onlyWhatIsDrawnCounts() throws Exception {
        CompletableFuture<List<String>> asked = Asked.next(false);
        Thread server = new Thread(() -> game.says(THING));
        server.start();
        server.join();
        game.run("return String.valueOf(((ClientLanguage) Language.getInstance()).part(\"rich.create.cog\"));");
        Drawn.done();
        assertEquals(Collections.singletonList("rich.create.cog"), asked.get());
    }

    /** A key is let go or a text is saved while the frame is drawn. */
    @Test
    void anotherLanguageInThatFrameStays() throws Exception {
        Asked.next(false);
        game.put(THING, "Cog", "톱니", "톱니바퀴");
        Drawn.done();
        assertEquals("톱니바퀴", game.says(THING));

        Asked.next(false);
        Original.show(Original.prepare(), StandIn.LOG);
        Drawn.done();
        assertEquals("Cog", game.says(THING));
        CompletableFuture<List<String>> asked = Asked.next(false);
        assertEquals("Cog", game.says(PAGE));
        Drawn.done();
        assertEquals(Collections.singletonList(PAGE), asked.get(), "in the original too");
        Original.hide(StandIn.LOG);
        assertEquals("톱니바퀴", game.says(THING));
    }

    @Test
    void theLanguageOfAModIsGoneThrough() throws Exception {
        game.run("Language.inject(new Levels(Language.getInstance())); return null;");
        CompletableFuture<List<String>> asked = Asked.next(false);
        assertEquals("7", game.run("return Language.getInstance().getOrDefault(\"level.7\");"));
        assertEquals("톱니", game.run("return Language.getInstance().getOrDefault(\"" + THING + "\");"));
        assertEquals("톱니", game.run("return I18n.get(\"" + PAGE + "\");"), "which that mod has forgotten");
        Drawn.done();
        assertEquals(Arrays.asList(THING, PAGE), asked.get());
    }
}
