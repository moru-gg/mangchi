package gg.moru.mangchi.modpack;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Loader;
import gg.moru.mangchi.hook.ClassRewriter;
import java.nio.file.Paths;
import java.util.Collections;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class QuestRewriterTest {
    private static final String MOD = "dev.ftb.mods.ftbquests.";
    /** One for all, as there is one for a game. */
    private static final ClassRewriter REWRITER =
            QuestRewriter.start(new Game(Loader.FORGE, "1.20.1", Paths.get("."), StandIn.LOG));

    private StandIn book;

    /** @param isOld for 1.20.1; the newer ones hand a second thing on with a line */
    private static StandIn book(boolean isOld) {
        String parse = isOld ? "TextUtils.parseRawText(line)" : "TextUtils.parseRawTextAsComponent(line, null)";
        StandIn book = new StandIn(REWRITER, MOD + "client", MOD + "client.gui", MOD + "client.gui.quests", MOD + "quest",
                MOD + "quest.loot", MOD + "util", "dev.ftb.mods.ftblibrary.util.client");
        book.add(MOD + "util.TextUtils", isOld
                ? "public static Object parseRawText(String line) { return line; }"
                : "public static Object parseRawText(String line, Object lookup) { return line; }"
                        + "public static Object parseRawTextAsComponent(String line, Object lookup) { return parseRawText(line, lookup); }");
        book.add(MOD + "quest.loot.RewardTable", "private final String line; private Object title;"
                + "public RewardTable(String title) { line = title; } public void clearCachedData() { title = null; }"
                + "public Object getTitle() { if (title == null) title = " + parse + "; return title; }");
        book.add(MOD + "quest.loot.LootCrate", "public static String name(RewardTable table) {"
                + " return table.getTitle().toString().toLowerCase().replace(' ', '_'); }");
        book.add(MOD + "client.gui.MultilineTextEditorScreen", "public Object toJson(String line) { return " + parse + "; }");
        book.add(MOD + "quest.ChapterImage", "private final java.util.List<String> hover;"
                + "public ChapterImage(String... lines) { hover = java.util.Arrays.asList(lines); }"
                + "public void addHoverText(java.util.List<String> shown) { hover.forEach(shown::add); }");
        String lines = isOld ? "rawDescription" : "getRawDescription()";
        book.add(MOD + "quest.Quest", "private final java.util.List<String> rawDescription; private java.util.List<Object> cached;"
                + "public Quest(String... lines) { rawDescription = java.util.Arrays.asList(lines); }"
                + "public java.util.List<String> getRawDescription() { return rawDescription; }"
                + "public java.util.List<Object> getDescription() { if (cached == null) cached = " + lines
                + ".stream().map(line -> (Object) " + parse + ").toList(); return cached; }");
        book.add(MOD + "client.ClientQuestFile", "public static String did = \"\";"
                + "public void refreshGui() { did += \"all \"; } public void clearCachedData() { did += \"forget \"; }");
        book.add(MOD + "client.gui.quests.QuestScreen", "public void refreshChapterPanel() { ClientQuestFile.did += \"chapters \"; }"
                + "public void refreshQuestPanel() { ClientQuestFile.did += \"quests \"; }"
                + "public void refreshViewQuestPanel() { ClientQuestFile.did += \"quest \"; }");
        book.add("dev.ftb.mods.ftblibrary.util.client.ClientUtils", "public static Object open;"
                + "public static <T> T getCurrentGuiAs(Class<T> type) { return type.isInstance(open) ? type.cast(open) : null; }");
        return book;
    }

    /** What FTB Quests would draw for a line. */
    private String shown(String line) {
        return book.run("return new RewardTable(\"" + line.replace("\"", "\\\"") + "\").getTitle();");
    }

    @BeforeEach
    void open() {
        book = book(true);
        StandIn.speak("First Steps", "첫걸음", "Gold Crate", "금 상자", "Look here", "여기예요", "the wiki", "위키");
    }

    @AfterEach
    void nothingWentWrong() {
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void showsWhatALineSaysInTheLanguage(boolean isOld) {
        book = book(isOld);
        assertEquals("첫걸음", shown("First Steps"));
        assertEquals("Second Steps", shown("Second Steps"));
        assertEquals("[\"See \",{\"text\":\"위키\",\"color\":\"red\"}]", shown("[\"See \",{\"text\":\"the wiki\",\"color\":\"red\"}]"));
        StandIn.speak();
        assertEquals("First Steps", shown("First Steps"));
    }

    @Test
    void showsLinesUnderTheMouse() {
        assertEquals("[여기예요, And there]", book.run("var lines = new java.util.ArrayList<String>();"
                + "new ChapterImage(\"Look here\", \"And there\").addHoverText(lines); return lines;"));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aDescriptionMayHaveItsParagraphsElsewhere(boolean isOld) {
        book = book(isOld);
        StandIn.speak("Go up.", "올라가요.", "Go up, then down.", "올라가고\n\n내려가요.", "Go up,\n\nthen down.", "올라갔다 내려가요.");
        assertEquals("[올라가요., , {@pagebreak}]", described("Go up.", "", "{@pagebreak}"));
        assertEquals("[올라가고\n\n내려가요.]", described("Go up, then down."));
        assertEquals("[올라갔다 내려가요., , ]", described("Go up,", "", "then down."));
        assertEquals("[]", described());
        assertEquals("[Go up,, , then down.]", book.run("return new Quest(\"Go up,\", \"\", \"then down.\").getRawDescription();"));
    }

    private String described(String... lines) {
        return book.run("return new Quest(" + (lines.length == 0 ? "" : "\"" + String.join("\", \"", lines) + "\"") + ").getDescription();");
    }

    /** The editor makes JSON of what is written, and a loot crate has a name made of its table's title. */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void keepsWhatIsSaved(boolean isOld) {
        book = book(isOld);
        assertEquals("First Steps, 첫걸음", book.run(
                "return new MultilineTextEditorScreen().toJson(\"First Steps\") + \", \" + new RewardTable(\"First Steps\").getTitle();"));
        assertEquals("금 상자, gold_crate, 금 상자", book.run("var table = new RewardTable(\"Gold Crate\");"
                + "return table.getTitle() + \", \" + LootCrate.name(table) + \", \" + table.getTitle();"));
    }

    @Test
    void whatOneThreadWritesAnotherMayShow() throws InterruptedException {
        Thread writer = new Thread(() -> QuestText.writing(null));
        writer.start();
        writer.join();
        assertEquals("첫걸음", QuestText.shown("First Steps"));
    }

    /** Until 1.19 a line is made a component by itself, in 1.16.5 by the library, and the parts of the screen are asked one by one. */
    @Test
    void anOldBookIsTheSame() {
        // The one of the last test has the names of another game.
        QuestText.opened(null);
        StandIn.likeForge("1.16.5");
        try {
            String library = "dev.ftb.mods.ftblibrary.util.";
            book = new StandIn(new QuestRewriter(), MOD + "client", MOD + "gui.quests", MOD + "quest",
                    "dev.ftb.mods.ftblibrary.util", "java.util");
            book.add(library + "ClientTextComponentUtils", "public static Object parse(String line) { return line; }");
            book.add(library + "ClientUtils", "public static Object open;"
                    + "public static <T> T getCurrentGuiAs(Class<T> type) { return type.isInstance(open) ? type.cast(open) : null; }");
            book.add(MOD + "quest.Quest", "private final List<String> description;"
                    + "public Quest(String... lines) { description = Arrays.asList(lines); }"
                    + "public String getDescription() { Object[] all = new Object[description.size()];"
                    + " for (int i = 0; i < all.length; i++) all[i] = ClientTextComponentUtils.parse(description.get(i));"
                    + " return Arrays.toString(all); }");
            book.add(MOD + "quest.ChapterImage", "public final List<String> hover = Arrays.asList(\"Look here\", \"And there\");");
            book.add(MOD + "gui.quests.ChapterImageButton", "private final ChapterImage image = new ChapterImage();"
                    + "public void addMouseOverText(List<String> shown) { for (String line : image.hover) shown.add(line); }");
            book.add(MOD + "gui.quests.Panel", "private final String name; public Panel(String name) { this.name = name; }"
                    + "public void refreshWidgets() { ClientQuestFile.did += name; }");
            book.add(MOD + "gui.quests.QuestScreen", "public final Panel chapterPanel = new Panel(\"chapters \");"
                    + "public final Panel questPanel = new Panel(\"quests \"); public final Panel viewQuestPanel = new Panel(\"quest \");");
            book.add(MOD + "client.ClientQuestFile", "public static String did = \"\";"
                    + "public void refreshGui() { did += \"all \"; } public void clearCachedData() { did += \"forget \"; }");

            StandIn.speak("First Steps", "첫걸음", "Look here", "여기예요", "Go up,\n\nthen down.", "올라갔다 내려가요.");
            assertEquals("첫걸음", book.run("return ClientTextComponentUtils.parse(\"First Steps\");"));
            assertEquals("[첫걸음, And on]", described("First Steps", "And on"));
            assertEquals("[올라갔다 내려가요., , ]", described("Go up,", "", "then down."));
            assertEquals("[여기예요, And there]", book.run(
                    "List<String> lines = new ArrayList<>(); new ChapterImageButton().addMouseOverText(lines); return lines;"));

            book.run("new ClientQuestFile().refreshGui(); ClientUtils.open = new QuestScreen(); return ClientQuestFile.did = \"\";");
            StandIn.speak("First Steps", "처음");
            assertEquals("forget chapters quests quest ", book.run("return ClientQuestFile.did;"));
        } finally {
            QuestText.opened(null);
            StandIn.likeMojang("1.20.1");
        }
    }

    /** Nobody has seen the next version yet. */
    @Test
    void aBookUnlikeTheseStaysAsItIs() {
        book.add(MOD + "client.gui.MultilineTextEditorScreen", "");
        book.add(MOD + "quest.Quest", "");
        book.add(MOD + "util.TextUtils", "public Object parseRawText(String line) { return this == null ? null : line; }");
        book.add(MOD + "quest.loot.RewardTable", "private final String line; public RewardTable(String title) { line = title; }"
                + "public Object getTitle() { return new TextUtils().parseRawText(line); }");
        assertEquals("First Steps, first_steps", book.run(
                "return new RewardTable(\"First Steps\").getTitle() + \", \" + LootCrate.name(new RewardTable(\"First Steps\"));"));
        assertEquals(3, StandIn.warnings().size());
    }

    @Test
    void leavesTheServersQuests() throws InterruptedException {
        String[] said = new String[1];
        Thread server = new Thread(() -> said[0] = shown("First Steps"), "Server thread");
        server.start();
        server.join();
        assertEquals("First Steps", said[0]);
    }

    @Test
    void theBookFollowsTheLanguage() {
        StandIn.speak("First Steps", "첫 발걸음");
        book.run("new ClientQuestFile().refreshGui(); return ClientQuestFile.did = \"\";");
        StandIn.speak("First Steps", "처음");
        assertEquals("forget ", book.run("return ClientQuestFile.did;"), "whatever is open stays open");
        // Somebody reads a quest, which a new screen would not show.
        book.run("ClientUtils.open = new QuestScreen(); return ClientQuestFile.did = \"\";");
        StandIn.speak("First Steps", "시작");
        assertEquals("forget chapters quests quest ", book.run("return ClientQuestFile.did;"));
        assertEquals("시작", shown("First Steps"));
    }
}
