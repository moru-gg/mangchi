package gg.moru.mangchi.modpack;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Loader;
import gg.moru.mangchi.text.Drawn;
import gg.moru.mangchi.text.GameLanguage;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OpenPageTest {
    private StandIn patchouli;

    /** As Patchouli has it: what is written comes in as it is, and is laid out in the constructor. */
    @BeforeEach
    void open() {
        patchouli = new StandIn(BookRewriter.start(new Game(Loader.FORGE, "1.20.1", Paths.get("."), StandIn.LOG)),
                "vazkii.patchouli.client.book.gui", "vazkii.patchouli.common.book");
        patchouli.add("vazkii.patchouli.client.book.gui.BookTextRenderer", "private final String words; private final int x;"
                + "public BookTextRenderer(Object screen, Object text, int x, int y) { this(screen, text, x, y, 116, 9, 0); }"
                + "public BookTextRenderer(Object screen, Object text, int x, int y, int width, int lineHeight, int color) {"
                + " if (text.equals(\"broken\") && screen.toString().equals(\"seen\")) throw new IllegalStateException(); this.x = x;"
                + " words = gg.moru.mangchi.text.Drawn.text((String) text) + \" \" + screen + x + y + width + lineHeight + color; }"
                + "public String render(int times) { String all = \"\"; for (int i = 0; i < times; i++) { all += words + \"|\"; } return all; }"
                + "public boolean click(String word, double x) { return x > this.x && words.startsWith(word); }"
                + "public static BookTextRenderer page; public static StringBuilder screen = new StringBuilder(\"book\");");
        patchouli.add("vazkii.patchouli.common.book.Book", "public String subtitle(int edition) { return numberToOrdinal(edition); }"
                + "private static String numberToOrdinal(int i) { return i % 100 == 11 ? i + \"th\" : i + new String[] {\"th\", \"st\"}[i % 2]; }");
    }

    @AfterEach
    void close() {
        Drawn.showOriginals(null);
        GameLanguage.use((Function<String, String>) key -> null);
    }

    private String shown() {
        return patchouli.run("return BookTextRenderer.page.render(2) + BookTextRenderer.page.click(\"Start\", 20);");
    }

    @Test
    void anOpenPageChangesWithTheOriginalAndBack() {
        patchouli.run("return BookTextRenderer.page = new BookTextRenderer(BookTextRenderer.screen, \"시작\", 15, 43);");
        assertEquals("시작 book154311690|시작 book154311690|false", shown());
        Drawn.showOriginals(Collections.singletonMap("시작", "Start"));
        assertEquals("Start book154311690|Start book154311690|true", shown());
        Drawn.showOriginals(null);
        assertEquals("시작 book154311690|시작 book154311690|false", shown());
    }

    @Test
    void whatIsOpenedMeanwhileComesBackToo() {
        Drawn.showOriginals(Collections.singletonMap("시작", "Start"));
        patchouli.run("return BookTextRenderer.page = new BookTextRenderer(BookTextRenderer.screen, \"시작\", 15, 43, 80, 9, 7);");
        assertEquals("Start book15438097|Start book15438097|true", shown());
        Drawn.showOriginals(null);
        assertEquals("시작 book15438097|시작 book15438097|false", shown());
    }

    @Test
    void aPageThatCannotBeLaidOutAgainStays() {
        patchouli.run("return BookTextRenderer.page = new BookTextRenderer(BookTextRenderer.screen, \"broken\", 1, 2);");
        // Its screen is another one by now, with which it goes wrong.
        patchouli.run("BookTextRenderer.screen.replace(0, 4, \"seen\"); return null;");
        Drawn.showOriginals(Collections.emptyMap());
        assertEquals("broken book1211690|broken book1211690|false", shown());
        assertEquals(1, StandIn.warnings().size());
    }

    @Test
    void aNumberCountsTheEditionsWhereNobodyReadsEnglish() {
        GameLanguage.use((Function<String, String>) Collections.singletonMap("language.code", "ko_kr")::get);
        assertEquals("7", patchouli.run("return new Book().subtitle(7);"));
        GameLanguage.use((Function<String, String>) Collections.singletonMap("language.code", "en_us")::get);
        assertEquals("7st", patchouli.run("return new Book().subtitle(7);"));
    }
}
