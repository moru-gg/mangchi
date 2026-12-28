package gg.moru.mangchi.v1_16;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.core.Pack;
import gg.moru.mangchi.modpack.BookPages;
import gg.moru.mangchi.text.GameLanguage;
import java.io.IOException;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PageRewriterTest {
    private static final String BOOK = "vazkii.patchouli.client.book.";

    private volatile Pack pack;
    private StandIn patchouli;

    /** As Patchouli has it: a page in the language, and else the English one, which it looks for by the same method. */
    @BeforeEach
    void open() {
        StandIn.likeForge("1.16.5");
        BookPages.from(() -> pack);
        patchouli = new StandIn(new PageRewriter(), "java.io", "java.nio.charset", "vazkii.patchouli.client.book");
        patchouli.add(BOOK + "BookContents", "public static String tried = \"\";"
                + "public String text(String english) throws IOException { InputStream file = loadJson(english.replace(\"en_us\", \"ko_kr\"), english);"
                + " return new String(file.readAllBytes(), StandardCharsets.UTF_8); }"
                + "protected InputStream loadJson(String file, String english) { tried += file + \" \";"
                + " if (file.equals(english)) return new ByteArrayInputStream(\"{\\\"name\\\": \\\"Start\\\"}\".getBytes());"
                + " if (file.contains(\"en_us\") || file.contains(\"own\")) return new ByteArrayInputStream((\"theirs: \" + file).getBytes());"
                + " return english == null ? null : loadJson(english, null); }");
        patchouli.add(BOOK + "ClientBookRegistry", "public static final ClientBookRegistry INSTANCE = new ClientBookRegistry();"
                + "public static volatile int times; public void reload() { times++; }");
        patchouli.add("run.Game implements java.util.concurrent.Executor",
                "public Object field_71441_e; public Game(Object world) { field_71441_e = world; } public void execute(Runnable run) { run.run(); }");
    }

    @AfterEach
    void asEverywhereElse() {
        BookPages.from(() -> null);
        StandIn.likeMojang("1.20.1");
    }

    private String page(String name) {
        return patchouli.run("try { return new BookContents().text(\"mod:patchouli_books/guide/en_us/entries/" + name + ".json\"); }"
                + " catch (IOException broken) { return broken; }");
    }

    @Test
    void aPageOfOursGoesBeforeTheEnglishOne() throws IOException {
        assertEquals("theirs: mod:patchouli_books/guide/en_us/entries/start.json", page("start"));
        pack = StandIn.pack("assets/mod/patchouli_books/guide/ko_kr/entries/start.json", "시작");
        patchouli.run("return BookContents.tried = \"\";");
        assertEquals("시작", page("start"));
        assertEquals("", patchouli.run("return BookContents.tried;"), "it would say that it has not found one");
        assertEquals("theirs: mod:patchouli_books/guide/ko_kr/entries/own.json", page("own"));
        assertEquals("theirs: mod:patchouli_books/guide/en_us/entries/other.json", page("other"));
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    @Test
    void aPageOfOursKnowsWhatItSaysInEnglish() throws IOException {
        pack = StandIn.pack("assets/mod/patchouli_books/guide/ko_kr/entries/start.json", "{\"name\": \"시작\"}");
        page("start");
        assertEquals(Collections.singletonMap("시작", "Start"), BookPages.english());
    }

    @Test
    void otherPagesComeWhileSomebodyPlays() throws Exception {
        page("start");
        assertEquals("0", readAgainIn("null"), "it reads them all when a world opens");
        assertEquals("1", readAgainIn("\"a world\""));
    }

    private String readAgainIn(String world) throws InterruptedException {
        patchouli.run("gg.moru.mangchi.text.GameLanguage.running(new run.Game(" + world + ")); return null;");
        BookPages.readAgain();
        // What is given there later runs after it.
        CountDownLatch done = new CountDownLatch(1);
        GameLanguage.beside(done::countDown);
        done.await();
        // Books of other tests, which this game's names don't fit.
        StandIn.warnings();
        return patchouli.run("return ClientBookRegistry.times;");
    }
}
