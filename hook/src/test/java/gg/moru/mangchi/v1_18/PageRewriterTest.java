package gg.moru.mangchi.v1_18;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Loader;
import gg.moru.mangchi.core.Pack;
import gg.moru.mangchi.modpack.BookPages;
import gg.moru.mangchi.modpack.BookRewriter;
import gg.moru.mangchi.text.GameLanguage;
import java.io.IOException;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PageRewriterTest {
    private static final String BOOK = "vazkii.patchouli.client.book.";

    private volatile Pack pack;
    private StandIn patchouli;

    /** As Patchouli has it: whatever reads a book looks for the page in the language, and else for the English one. */
    @BeforeEach
    void open() {
        StandIn.likeForge("1.19.2");
        BookRewriter.start(new Game(Loader.FORGE, "1.19.2", Paths.get("."), StandIn.LOG));
        BookPages.from(() -> pack);
        patchouli = new StandIn(new PageRewriter(), "java.io", "java.nio.charset", "com.google.gson", "vazkii.patchouli.client.book");
        patchouli.add("com.google.gson.JsonElement", "private final String said; public JsonElement(String said) { this.said = said; }"
                + "public String toString() { return said; }");
        patchouli.add(BOOK + "Loaders", "public interface Loader { JsonElement loadJson(String book, String file, String english);"
                + " static JsonElement streamToJson(InputStream file) throws IOException { String all = new String(file.readAllBytes(), StandardCharsets.UTF_8);"
                + " if (all.isEmpty()) throw new IllegalStateException(\"no JSON\"); return new JsonElement(all); } }"
                + "public static final Loader JAR = (book, file, english) -> new JsonElement(english == null ? \"{\\\"name\\\": \\\"Start\\\"}\""
                + " : book + \": \" + (file.contains(\"own\") ? file : english));");
        patchouli.add(BOOK + "BookContentsBuilder", "public static JsonElement page(String english) {"
                + " return Loaders.JAR.loadJson(\"guide\", english.replace(\"en_us\", \"ko_kr\"), english); }");
        patchouli.add(BOOK + "ClientBookRegistry", "public static final ClientBookRegistry INSTANCE = new ClientBookRegistry();"
                + "public static volatile String told = \"\"; public void reload(boolean onlyInPacks) { told += onlyInPacks; }");
        patchouli.add(BOOK + "BookContentResourceListenerLoader", "public Object m_5944_(Object packs, Object profiler) { return null; }"
                + "public void m_5787_(Object read, Object packs, Object profiler) {}");
        patchouli.add("run.Game implements java.util.concurrent.Executor",
                "public Object f_91073_ = \"a world\"; public void execute(Runnable run) { run.run(); }");
    }

    @AfterEach
    void asEverywhereElse() {
        BookPages.from(() -> null);
        StandIn.likeMojang("1.20.1");
    }

    private String page(String name) {
        return patchouli.run("return BookContentsBuilder.page(\"mod:patchouli_books/guide/en_us/entries/" + name + ".json\");");
    }

    @Test
    void aPageOfOursGoesBeforeTheEnglishOneWhereverTheBookIs() throws IOException {
        assertEquals("guide: mod:patchouli_books/guide/en_us/entries/start.json", page("start"));
        pack = StandIn.pack("assets/mod/patchouli_books/guide/ko_kr/entries/start.json", "시작");
        assertEquals("시작", page("start"));
        assertEquals("guide: mod:patchouli_books/guide/ko_kr/entries/own.json", page("own"));
        assertEquals("guide: mod:patchouli_books/guide/en_us/entries/other.json", page("other"));
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    @Test
    void aPageOfOursKnowsWhatItSaysInEnglish() throws IOException {
        pack = StandIn.pack("assets/mod/patchouli_books/guide/ko_kr/entries/start.json", "{\"name\": \"시작\"}");
        page("start");
        assertEquals(Collections.singletonMap("시작", "Start"), BookPages.english());
    }

    @Test
    void aDamagedPageLeavesTheBookAsItIs() throws IOException {
        pack = StandIn.pack("assets/mod/patchouli_books/guide/ko_kr/entries/start.json", "");
        assertEquals("guide: mod:patchouli_books/guide/en_us/entries/start.json", page("start"));
        assertEquals(1, StandIn.warnings().size());
    }

    @Test
    void otherPagesComeWhileSomebodyPlays() throws Exception {
        patchouli.run("gg.moru.mangchi.text.GameLanguage.running(new run.Game());"
                + "gg.moru.mangchi.modpack.BookPages.read(new BookContentResourceListenerLoader(), \"packs\", \"profiler\"); return null;");
        BookPages.readAgain();
        // What is given there later runs after it.
        CountDownLatch done = new CountDownLatch(1);
        GameLanguage.beside(done::countDown);
        done.await();
        // Books of other tests, which this game's names don't fit.
        StandIn.warnings();
        assertEquals("false", patchouli.run("return ClientBookRegistry.told;"), "all books, not only those in packs");
    }
}
