package gg.moru.mangchi.modpack;

import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Loader;
import gg.moru.mangchi.core.Pack;
import gg.moru.mangchi.hook.ClassRewriter;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Paths;
import java.util.Collections;
import org.junit.jupiter.api.Test;

class BookRewriterTest {
    private static final String BOOK = "vazkii.patchouli.client.book.";
    private static final ClassRewriter REWRITER =
            BookRewriter.start(new Game(Loader.FORGE, "1.20.1", Paths.get("."), StandIn.LOG));

    private static StandIn patchouli() {
        StandIn.likeForge();
        StandIn patchouli = new StandIn(REWRITER, "vazkii.patchouli.client.book", "java.io");
        patchouli.add(BOOK + "Book", "public String toString() { return \"cte2\"; }");
        patchouli.add(BOOK + "LoadResult", "final String json, by; LoadResult(String json, String by) { this.json = json; this.by = by; }"
                + "public String json() { return json; } public String toString() { return json; }");
        patchouli.add(BOOK + "BookContentExternalLoader", "public LoadResult loadJson(Book book, String file) { try {"
                + " if (file.contains(\"broken\")) throw new IOException(file); boolean isHere = file.contains(\"en_us\");"
                + " return isHere ? new LoadResult(book + \" in the folder\", null) : null;"
                + " } catch (IOException broken) { return null; } }");
        return patchouli;
    }

    private static String page(StandIn patchouli, String file) {
        return patchouli.run("return new BookContentExternalLoader().loadJson(new Book(), \"" + file + "\");");
    }

    @AfterEach
    void asEverywhereElse() {
        BookPages.from(() -> null);
        StandIn.likeMojang("1.20.1");
    }

    @Test
    void aBookInTheGameFolderHasPagesInResourcePacks() {
        StandIn patchouli = patchouli();
        patchouli.add(BOOK + "BookContentResourceListenerLoader",
                "public static final BookContentResourceListenerLoader INSTANCE = new BookContentResourceListenerLoader();"
                        + "public LoadResult loadJson(Book book, String file) {"
                        + " return file.contains(\"ko_kr\") ? new LoadResult(book + \" in Korean\", null) : null; }");
        assertEquals("cte2 in the folder", page(patchouli, "en_us/start"));
        assertEquals("cte2 in Korean", page(patchouli, "ko_kr/start"));
        assertEquals("cte2 in Korean", page(patchouli, "ko_kr/broken"));
        assertEquals("null", page(patchouli, "ja_jp/start"));
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    /** As Patchouli has it on Forge: the game has it read the packs, and what is open is made of that. */
    @Test
    void otherPagesComeWithoutTheGameReadingItsPacksAgain() throws Exception {
        StandIn patchouli = patchouli();
        patchouli.add("run.Listener", "public void reload(Object packs) { m_5787_(m_5944_(packs, null), packs, null); }"
                + "protected Object m_5944_(Object packs, Object profiler) { return packs.toString(); }"
                + "protected void m_5787_(Object read, Object packs, Object profiler) {}");
        patchouli.add(BOOK + "BookContentResourceListenerLoader extends run.Listener", "String read;"
                + "public static final BookContentResourceListenerLoader INSTANCE = new BookContentResourceListenerLoader();"
                + "protected void m_5787_(Object read, Object packs, Object profiler) { this.read = (String) read; }");
        patchouli.add(BOOK + "ClientBookRegistry", "public static String open;"
                + "public static final ClientBookRegistry INSTANCE = new ClientBookRegistry();"
                + "public void reload() { open = BookContentResourceListenerLoader.INSTANCE.read; }");
        patchouli.add("run.Game implements java.util.concurrent.Executor", "public Object f_91073_ = \"a world\";"
                + "public static final StringBuilder PACKS = new StringBuilder(\"old\"); public void execute(Runnable run) { run.run(); }");
        patchouli.run("gg.moru.mangchi.text.GameLanguage.running(new Game());"
                + "BookContentResourceListenerLoader.INSTANCE.reload(Game.PACKS); Game.PACKS.replace(0, 3, \"new\"); return null;");
        BookPages.readAgain();
        Field open = patchouli.loadClass(BOOK + "ClientBookRegistry").getField("open");
        for (int i = 0; i < 1000 && open.get(null) == null; i++) {
            Thread.sleep(10);
        }
        assertEquals("new", open.get(null));
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    /** Since 1.20 Patchouli finds ours in the packs by itself, and asks for the English one only where there is no other. */
    @Test
    void aPageOfOursKnowsWhatItSaysInEnglish() throws IOException {
        StandIn patchouli = patchouli();
        patchouli.add(BOOK + "Readers", "public interface Reader { LoadResult loadJson(Book book, String file); }"
                + "public static final Reader PACKS = (book, file) -> file.contains(\"other\") && file.contains(\"ko_kr\") ? null"
                + " : new LoadResult(\"{\\\"name\\\": \\\"\" + (file.contains(\"ko_kr\") ? \"시작\" : \"Start\") + \"\\\"}\", null);");
        patchouli.add(BOOK + "BookContentsBuilder", "public static String page(String english) {"
                + " return loadLocalizedJson(new Book(), Readers.PACKS, english).json(); }"
                + "private static LoadResult loadLocalizedJson(Book book, Readers.Reader reader, String english) {"
                + " LoadResult input = reader.loadJson(book, english.replace(\"en_us\", \"ko_kr\"));"
                + " if (input == null) { input = reader.loadJson(book, english); } return input; }");
        Pack pack = StandIn.pack("assets/mod/patchouli_books/guide/ko_kr/entries/start.json", "{\"name\": \"시작\"}");
        BookPages.from(() -> pack);
        String file = "\"mod:patchouli_books/guide/en_us/entries/";
        assertEquals("{\"name\": \"Start\"}", patchouli.run("return BookContentsBuilder.page(" + file + "other.json\");"));
        assertEquals(Collections.emptyMap(), BookPages.english());
        assertEquals("{\"name\": \"시작\"}", patchouli.run("return BookContentsBuilder.page(" + file + "start.json\");"));
        assertEquals(Collections.singletonMap("시작", "Start"), BookPages.english());
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    @Test
    void withoutThoseItsPagesStay() {
        StandIn patchouli = patchouli();
        assertEquals("cte2 in the folder", page(patchouli, "en_us/start"));
        assertEquals("null", page(patchouli, "ko_kr/start"));
        assertEquals(1, StandIn.warnings().size());
    }
}
