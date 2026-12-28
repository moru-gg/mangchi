package gg.moru.mangchi.v1_12;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.core.Edit;
import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Loader;
import gg.moru.mangchi.core.Supply;
import gg.moru.mangchi.core.Switch;
import gg.moru.mangchi.core.TextRow;
import gg.moru.mangchi.text.Edited;
import gg.moru.mangchi.text.GameLanguage;
import gg.moru.mangchi.text.Original;
import gg.moru.mangchi.text.Rows;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The languages of 1.12.2, with rows in one place for what is drawn and in another for messages. */
class OldLanguagesTest {
    private static final String CLIENT = "net.minecraft.client";
    private static final String MAP = "java.util.Map<String, String>";
    private StandIn game;

    @BeforeEach
    void start() throws ReflectiveOperationException {
        StandIn.likeForge("1.12.2");
        OldRows.start(StandIn.LOG);
        game = new StandIn(new OldLanguages(), CLIENT, CLIENT + ".resources", CLIENT + ".gui", "net.minecraft.util.text.translation");
        game.add("net.minecraft.util.ResourceLocation", "private final String file; public ResourceLocation(String domain, String path) { file = domain + ':' + path; }"
                + "public String toString() { return file; }");
        game.add(CLIENT + ".resources.IResource", "private final String text; IResource(String text) { this.text = text; }"
                + "public java.io.InputStream func_110527_b() { return new java.io.ByteArrayInputStream(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }");
        game.add(CLIENT + ".resources.IResourceManager", "public java.util.Set<String> func_135055_a() { return new java.util.TreeSet<>(java.util.Arrays.asList(\"create\", \"silent\")); }"
                + "public java.util.List<IResource> func_135056_b(net.minecraft.util.ResourceLocation place) throws java.io.IOException {"
                + " if (!place.toString().equals(\"create:lang/en_us.lang\")) throw new java.io.FileNotFoundException(place.toString());"
                + " StringBuilder all = new StringBuilder(\"# Create\"); files.get(\"en_us\").forEach((key, text) -> all.append('\\n').append(key).append('=').append(text));"
                + " return java.util.Collections.singletonList(new IResource(all.toString())); }"
                + "public final java.util.Map<String, " + MAP + "> files = new java.util.HashMap<>();"
                + "public void file(String language, String key, String text) { files.computeIfAbsent(language, any -> new java.util.HashMap<>()).put(key, text); }");
        game.add(CLIENT + ".resources.Locale", MAP + " field_135032_a = new java.util.HashMap<>(); private boolean field_135029_d;"
                + "public synchronized void func_135022_a(IResourceManager packs, java.util.List<String> languages) { field_135032_a.clear();"
                + " for (String one : languages) field_135032_a.putAll(packs.files.getOrDefault(one, java.util.Collections.emptyMap()));"
                + " field_135029_d = languages.size() > 1; }"
                + "public boolean func_135025_a() { return field_135029_d; }");
        game.add("net.minecraft.util.text.translation.LanguageMap", "private static final LanguageMap field_74817_a = new LanguageMap();"
                + "private final " + MAP + " field_74816_c = new java.util.HashMap<>(); private long field_150511_e;"
                + "public static void func_135063_a(" + MAP + " rows) { field_74817_a.field_74816_c.clear(); field_74817_a.field_74816_c.putAll(rows); field_74817_a.field_150511_e++; }"
                + "public static " + MAP + " rows() { return field_74817_a.field_74816_c; } public static long time() { return field_74817_a.field_150511_e; }");
        game.add(CLIENT + ".resources.Language", "private final String code; public Language(String code) { this.code = code; }"
                + "public String func_135034_a() { return code; }");
        game.add(CLIENT + ".resources.LanguageManager", "public static final LanguageManager ONLY = new LanguageManager(); public static final IResourceManager PACKS = new IResourceManager();"
                + "protected static final Locale field_135049_a = new Locale(); public String field_135048_c = \"ko_kr\";"
                + "public void func_110549_a(IResourceManager packs) { java.util.List<String> all = new java.util.ArrayList<>(java.util.Collections.singletonList(\"en_us\"));"
                + " all.add(field_135048_c); field_135049_a.func_135022_a(packs, all); LanguageMap.func_135063_a(field_135049_a.field_135032_a); }"
                + "public void func_135045_a(Language language) { field_135048_c = language.func_135034_a(); }"
                + "public static " + MAP + " rows() { return field_135049_a.field_135032_a; } public static boolean isUnicode() { return field_135049_a.func_135025_a(); }");
        game.add(CLIENT + ".gui.FontRenderer", "public boolean isUnicode; public void func_78264_a(boolean isUnicode) { this.isUnicode = isUnicode; }");
        game.add(CLIENT + ".Minecraft", "public static final Minecraft ONLY = new Minecraft(); public FontRenderer field_71466_p = new FontRenderer();"
                + "public Object func_152344_a(Runnable task) { task.run(); return task; } public boolean func_152349_b() { return LanguageManager.isUnicode(); }");
        game.run("IResourceManager files = LanguageManager.PACKS; files.file(\"en_us\", \"cog\", \"Cog\"); files.file(\"en_us\", \"new\", \"New\");"
                + "files.file(\"ko_kr\", \"cog\", \"톱니\"); return null;");
        GameLanguage.running(game.loadClass(CLIENT + ".Minecraft").getField("ONLY").get(null));
        game.run("LanguageManager.ONLY.func_110549_a(LanguageManager.PACKS); return null;");
    }

    @AfterEach
    void asEverywhereElse() {
        StandIn.likeMojang("1.20.1");
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    /** What is drawn, and what a message says. */
    private String says(String key) {
        return game.run("return LanguageManager.rows().get(\"" + key + "\") + \" \" + LanguageMap.rows().get(\"" + key + "\");");
    }

    private void added(String key, String text) {
        game.run("LanguageManager.rows().put(\"" + key + "\", \"" + text + "\"); LanguageMap.rows().put(\"" + key + "\", \"" + text + "\"); return null;");
    }

    private void readAgain() throws InterruptedException {
        CountDownLatch isDone = new CountDownLatch(1);
        GameLanguage.readAgain();
        GameLanguage.beside(isDone::countDown);
        isDone.await();
    }

    @Test
    void bothPlacesAreInEnglishWhileAKeyIsHeld() {
        assertEquals("톱니 톱니", says("cog"));
        String time = game.run("return LanguageMap.time();");
        Original.show(Original.prepare(), StandIn.LOG);
        assertEquals("Cog Cog", says("cog"));
        assertEquals("false", game.run("return Minecraft.ONLY.field_71466_p.isUnicode;"));
        assertEquals("true", game.run("return LanguageMap.time() > " + time + "L;"), "or messages stay what they were");
        Original.hide(StandIn.LOG);
        assertEquals("톱니 톱니", says("cog"));
        assertEquals("true", game.run("return Minecraft.ONLY.field_71466_p.isUnicode;"));
    }

    /** Such as the line below an item in a quest book: its name, how many there are, and in red that it's not done. */
    @Test
    void whatWasPutTogetherIsTurnedPartByPart() {
        assertEquals("톱니", OldGuides.now("톱니"));
        Original.show(Original.prepare(), StandIn.LOG);
        assertEquals("Cog", OldGuides.now("톱니"));
        assertEquals("Cog\n0/1\n\u00a7cCog", OldRows.parts("톱니\n0/1\n\u00a7c톱니"));
        assertEquals("3 Cog", OldRows.parts("3 톱니"));
        Original.hide(StandIn.LOG);
        assertEquals("톱니", OldGuides.now("톱니"));
    }

    @Test
    void whatModsHavePutInStays() throws InterruptedException {
        added("own", "모드가 넣은 것");
        added("cog", "모드팩의 톱니");
        Original.show(Original.prepare(), StandIn.LOG);
        assertEquals("모드가 넣은 것 모드가 넣은 것", says("own"));
        Original.hide(StandIn.LOG);
        assertEquals("모드가 넣은 것 모드가 넣은 것", says("own"));

        game.run("LanguageManager.PACKS.file(\"ko_kr\", \"new\", \"새 것\"); return null;");
        readAgain();
        assertEquals("새 것 새 것", says("new"));
        assertEquals("모드가 넣은 것 모드가 넣은 것", says("own"));
        assertEquals("모드팩의 톱니 모드팩의 톱니", says("cog"));
        Original.show(Original.prepare(), StandIn.LOG);
        assertEquals("New New", says("new"));
        Original.hide(StandIn.LOG);

        game.run("LanguageManager.ONLY.func_110549_a(LanguageManager.PACKS); return null;");
        assertEquals("null null", says("own"), "when the game begins it, the mods put theirs in again");
    }

    /** The player has written these himself. A mod may still put its own rows below. */
    @Test
    void whatIsChangedByHandLiesOverBothPlaces(@TempDir Path folder) throws Exception {
        Files.createDirectories(folder.resolve("mangchi"));
        Files.write(folder.resolve("mangchi/settings.json"), "{\"format\": 1, \"on\": [\"translator\"]}".getBytes(StandardCharsets.UTF_8));
        Supply translations = new Supply(new Game(Loader.FORGE, "1.12.2", folder, StandIn.LOG), "http://127.0.0.1:1/", 100);
        translations.remember("ko_kr");
        Edited.from(translations);
        until(() -> translations.getTranslator() != null);
        change(translations, "cog", "Cog", "톱니바퀴");
        until(() -> says("cog").equals("톱니바퀴 톱니바퀴"));
        added("own", "모드가 넣은 것");
        change(translations, "new", "New", "새 것");
        assertEquals("새 것 새 것", says("new"));
        assertEquals("모드가 넣은 것 모드가 넣은 것", says("own"));

        Original.show(Original.prepare(), StandIn.LOG);
        assertEquals("Cog Cog", says("cog"));
        assertEquals("Cog", OldGuides.now("톱니바퀴"));
        change(translations, "new", "New", "더 새 것");
        assertEquals("New New", says("new"));
        Original.hide(StandIn.LOG);
        assertEquals("톱니바퀴 톱니바퀴", says("cog"));
        assertEquals("더 새 것 더 새 것", says("new"));

        readAgain();
        assertEquals("톱니바퀴 톱니바퀴", says("cog"));
        assertEquals("모드가 넣은 것 모드가 넣은 것", says("own"));
        TextRow cog = translations.getTexts().rows().get(10, TimeUnit.SECONDS).get("cog");
        assertEquals("create Cog 톱니바퀴 톱니", String.join(" ", cog.getMod(), cog.getSource(), cog.getShown(), cog.getTranslation()));
        translations.turn(Switch.TRANSLATOR, false);
        Edited.turn();
        assertEquals("톱니 톱니", says("cog"));
        assertEquals("New New", says("new"));
        assertEquals("모드가 넣은 것 모드가 넣은 것", says("own"));
        for (Thread thread : Thread.getAllStackTraces().keySet()) {
            if (thread.getName().equals("mangchi")) {
                thread.interrupt();
                thread.join(10_000);
            }
        }
    }

    private static void change(Supply translations, String key, String english, String text) {
        translations.getTranslator().getEdits().put(Collections.singletonList(new Edit(key, "create", english, null, text, System.currentTimeMillis())));
    }

    private static void until(BooleanSupplier isSo) throws InterruptedException {
        for (long end = System.nanoTime() + 10_000_000_000L; !isSo.getAsBoolean(); Thread.sleep(2)) {
            assertTrue(System.nanoTime() < end, "nothing happens");
        }
    }

    @Test
    void forAFrameBothPlacesTellWhatIsTaken() throws Exception {
        List<String> asked = new ArrayList<>();
        UnaryOperator<Map<String, String>> others = rows -> new HashMap<String, String>(rows) {
            @Override
            public String get(Object key) {
                asked.add((String) key);
                return super.get(key);
            }
        };
        long time = Long.parseLong(game.run("return String.valueOf(LanguageMap.time());"));
        Runnable end = ((Rows) Original.usual()).through(others);
        assertTrue(Long.parseLong(game.run("return String.valueOf(LanguageMap.time());")) > time, "or a message stays as it has made itself");
        assertEquals("톱니 톱니", says("cog"));
        end.run();
        says("new");
        assertEquals(Arrays.asList("cog", "cog"), asked);

        Runnable late = ((Rows) Original.usual()).through(others);
        Original.show(Original.prepare(), StandIn.LOG);
        late.run();
        assertEquals("Cog Cog", says("cog"), "the player has another language by now");
        Original.hide(StandIn.LOG);
        assertEquals("톱니 톱니", says("cog"));
    }

    @Test
    void anotherLanguageComesWhileAKeyIsHeld() {
        Original.show(Original.prepare(), StandIn.LOG);
        game.run("LanguageManager.PACKS.file(\"ja_jp\", \"cog\", \"歯車\"); LanguageManager.ONLY.field_135048_c = \"ja_jp\";"
                + "LanguageManager.ONLY.func_110549_a(LanguageManager.PACKS); return null;");
        Original.hide(StandIn.LOG);
        assertEquals("歯車 歯車", says("cog"));
    }

    @Test
    void aNameIsAskedForInEnglish() throws Exception {
        OldRows english = (OldRows) Original.prepare();
        assertEquals("톱니 Cog", english.during(() -> says("cog")));
        assertEquals("톱니 톱니", says("cog"));
    }

    @Test
    void linesAreWrittenAsTheGameReadsThem() throws IOException {
        Map<String, String> lines = new HashMap<>();
        lines.put("of", "%2$d 중 %.1f = 끝");
        lines.put("two", "하나\n둘 \\n #!");
        lines.put("moru.create.00000000000000aa", "%d개");
        try (BufferedReader file = new BufferedReader(new InputStreamReader(OldPack.lang(lines), StandardCharsets.UTF_8))) {
            assertEquals("#PARSE_ESCAPES", file.readLine());
            Properties read = new Properties();
            read.load(file);
            lines.put("of", "%2$s 중 %s = 끝");
            assertEquals(lines, read);
        }
    }
}
