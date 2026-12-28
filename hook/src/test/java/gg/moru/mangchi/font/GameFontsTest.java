package gg.moru.mangchi.font;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.core.Folder;
import gg.moru.mangchi.core.FontChoice;
import gg.moru.mangchi.core.Fonts;
import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Loader;
import gg.moru.mangchi.core.Settings;
import gg.moru.mangchi.core.Supply;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** In classes with the names and the shapes of the game's, and nothing in them but what is looked at. */
class GameFontsTest {
    private static final String CLIENT = "net.minecraft.client";
    private static final String FONT = CLIENT + ".gui.font";
    private static final String OURS = "gg.moru.mangchi.font.GameFonts.";

    @TempDir Path folder;

    private StandIn game;
    private Fonts fonts;

    @BeforeEach
    void start() throws Exception {
        StandIn.likeMojang("1.20.1");
        Files.createDirectories(folder.resolve("fonts"));
        Files.write(folder.resolve("fonts/test.ttf"), BoxFont.of("AB"));
        game = new StandIn(Collections.emptyList(), "java.util", "java.util.concurrent", CLIENT, FONT, FONT + ".providers",
                "com.mojang.blaze3d.font", "com.mojang.blaze3d.platform", "net.minecraft.resources", "net.minecraft.server.packs.resources",
                "org.lwjgl.stb");
        game.add("com.mojang.blaze3d.platform.Window", "public volatile double scale = 2; public double getGuiScale() { return scale; }");
        // It does what it is given between two frames, and here a frame is whenever somebody asks for one.
        game.add(CLIENT + ".Minecraft implements Executor", "public static final Minecraft it = new Minecraft();"
                + " public final Window window = new Window(); public final FontManager fonts = new FontManager();"
                + " private final Queue<Runnable> tasks = new ConcurrentLinkedQueue<>(); public void execute(Runnable task) { tasks.add(task); }"
                + " public void frame() { for (Runnable task = tasks.poll(); task != null; task = tasks.poll()) task.run(); }");
        game.add(FONT + ".FontManager", "public Map<ResourceLocation, FontSet> fontSets = new LinkedHashMap<>();"
                + " private final List<GlyphProvider> providersToClose = new ArrayList<>(); public FontManager() { read(); }"
                + " public void read() { fontSets.values().forEach(FontSet::close); providersToClose.forEach(GlyphProvider::close);"
                + "  providersToClose.clear(); fontSets = new LinkedHashMap<>();"
                + "  for (String name : List.of(\"default\", \"alt\", \"uniform\")) fontSets.put(new ResourceLocation(\"minecraft\", name), new FontSet()); }"
                + " public String letters(String text) { StringBuilder all = new StringBuilder(); fontSets.forEach((name, font) ->"
                + "  all.append(name.path).append(\": \").append(font.letters(text)).append(\"; \")); return all.toString(); }");
        game.add(FONT + ".FontSet", "private final List<GlyphProvider> providers = new ArrayList<>(List.of(new AllMissingGlyphProvider()));"
                + " private final CodepointMap glyphs = new CodepointMap(); private final CodepointMap glyphInfos = new CodepointMap();"
                // One that a mod has added.
                + " private final Object[] fast = new Object[128]; public final List<FontTexture> textures = new ArrayList<>(List.of(new FontTexture()));"
                + " public void close() { providers.forEach(GlyphProvider::close); providers.clear(); }"
                + " public String letters(String text) { StringBuilder all = new StringBuilder(); for (char letter : text.toCharArray()) all.append("
                + "  fast[letter] = fast[letter] != null ? fast[letter] : glyphs.kept.computeIfAbsent((int) letter, unknown -> draw(letter))); return all.toString(); }"
                + " private Object draw(int letter) { if (textures.stream().noneMatch(FontTexture::add)) { textures.add(new FontTexture()); textures.get(textures.size() - 1).add(); }"
                + "  return glyphInfos.kept.computeIfAbsent(letter, this::find); }"
                + " private Object find(int letter) { for (GlyphProvider one : providers) { Object glyph = one.getGlyph(letter);"
                + "  if (glyph != null) return glyph; } return \"?\"; }");
        // There is room for two letters in each.
        game.add(FONT + ".FontTexture", "private final Node root = new Node(256); private static class Node { final int width; private Node left, right; private boolean occupied;"
                + "  Node(int width) { this.width = width; } boolean add() { if (width == 128) return !occupied && (occupied = true);"
                + "   if (left == null) { left = new Node(128); right = new Node(128); } return left.add() || right.add(); } }"
                + " public boolean add() { return root.add(); }");
        game.add(FONT + ".CodepointMap", "final Map<Integer, Object> kept = new HashMap<>(); public void clear() { kept.clear(); }");
        game.add(FONT + ".AllMissingGlyphProvider implements GlyphProvider",
                "public Object getGlyph(int letter) { return \".\"; } public Set<Integer> getSupportedGlyphs() { return Set.of(); }");
        game.addInterface("com.mojang.blaze3d.font.GlyphProvider extends AutoCloseable",
                "default Object getGlyph(int letter) { return null; } Set<Integer> getSupportedGlyphs(); default void close() {}");
        game.add("org.lwjgl.stb.STBTTFontinfo", "");
        game.add("com.mojang.blaze3d.font.TrueTypeGlyphProvider implements GlyphProvider", "public static int open; private final String about;"
                + " private boolean isOpen = true; public TrueTypeGlyphProvider(STBTTFontinfo font, String about) { this.about = about; open++; }"
                + " public Object getGlyph(int letter) { if (!isOpen) throw new IllegalStateException(\"closed\");"
                + "  if (letter == 'B') throw new IllegalArgumentException(\"no such curve\"); return letter == 'A' ? \"a\" + about : null; }"
                + " public Set<Integer> getSupportedGlyphs() { return Set.of(65, 66); }"
                + " public void close() { if (!isOpen) throw new IllegalStateException(\"closed twice\"); isOpen = false; open--; }");
        game.add(FONT + ".providers.TrueTypeGlyphProviderDefinition", "public static boolean refuses; private final String name; private final String about;"
                + " public static class Shift { final float y; public Shift(float x, float y) { this.y = y; } }"
                + " public TrueTypeGlyphProviderDefinition(ResourceLocation name, float size, float oversample, Shift shift, String skip) {"
                + "  this.name = name.toString(); about = \"<\" + Math.round(size) + \"x\" + Math.round(oversample) + \">\"; }"
                + " private GlyphProvider load(ResourceManager files) throws java.io.IOException {"
                + "  if (refuses || files.open(new ResourceLocation(\"mangchi\", \"font/own.ttf\")).read() != 0) throw new java.io.IOException(\"Invalid ttf\");"
                + "  return new TrueTypeGlyphProvider(new STBTTFontinfo(), about); }");
        game.addInterface("net.minecraft.server.packs.resources.ResourceManager", "java.io.InputStream open(ResourceLocation name) throws java.io.IOException;");
        game.add("net.minecraft.resources.ResourceLocation", "private final String space; public final String path; public ResourceLocation(String space, String path)"
                + " { this.space = space; this.path = path; } public String toString() { return space + \":\" + path; }");
        game.run("gg.moru.mangchi.text.GameLanguage.running(Minecraft.it); return 0;");
    }

    @AfterEach
    void close() throws Exception {
        use(null);
        for (Thread thread : threads("mangchi fonts")) {
            thread.join(10_000);
        }
        assertEquals("0", game.run("return TrueTypeGlyphProvider.open;"), "what was read is closed");
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    private static List<Thread> threads(String... names) {
        return Thread.getAllStackTraces().keySet().stream().filter(thread -> Arrays.asList(names).contains(thread.getName())).collect(Collectors.toList());
    }

    private void use(FontChoice choice) throws Exception {
        if (fonts == null) {
            start(folder.resolve("game"));
        }
        fonts.use(choice);
        frames(choice == null ? "default: ..; alt: ..; uniform: ..; " : null);
    }

    private void start(Path folder) {
        Settings settings = new Settings(new Folder(folder, StandIn.LOG));
        fonts = new Fonts(settings, StandIn.LOG, Collections.singletonList(this.folder.resolve("fonts")), () -> "en_us");
        GameFonts.start(fonts, StandIn.LOG);
    }

    private String letters() {
        return game.run("Minecraft.it.frame(); return Minecraft.it.fonts.letters(\"A.\");");
    }

    /** Lets the game go on until its letters are these; null for anything but its own. */
    private void frames(String wanted) throws InterruptedException {
        for (int i = 0; i < 100; i++) {
            String now = letters();
            if (wanted == null ? now.contains("a<") : now.equals(wanted)) {
                return;
            }
            Thread.sleep(50);
        }
        assertEquals(wanted, letters());
    }

    @Test
    void comesBeforeTheGamesOwn() throws Exception {
        assertEquals("default: ..; alt: ..; uniform: ..; ", letters());
        use(choice(100));
        assertEquals("default: a<10x2>.; alt: ..; uniform: a<10x2>.; ", letters());
        for (int size = 110; size <= 150; size += 10) {
            fonts.use(choice(size));
            frames("default: a<" + size / 10 + "x2>.; alt: ..; uniform: a<" + size / 10 + "x2>.; ");
        }
        assertEquals("1", game.run("return TrueTypeGlyphProvider.open;"), "the one before is closed");
        assertEquals("2", game.run("return ((FontSet) Minecraft.it.fonts.fontSets.values().iterator().next()).textures.size();"),
                "the pictures of its letters are used again");
    }

    @Test
    void isThereAgainWhenTheGameHasReadAllItsPacks() throws Exception {
        use(choice(100));
        game.run(OURS + "reading(); return 0;");
        // It takes as long as it wants, and somebody looks at other fonts meanwhile.
        fonts.use(choice(120));
        for (int i = 0; i < 20; i++) {
            Thread.sleep(10);
            assertEquals("default: a<10x2>.; alt: ..; uniform: a<10x2>.; ", letters());
        }
        game.run("Minecraft.it.fonts.read(); " + OURS + "read(); return 0;");
        frames("default: a<12x2>.; alt: ..; uniform: a<12x2>.; ");
        game.run("Minecraft.it.window.scale = 3; return 0;");
        frames("default: a<12x3>.; alt: ..; uniform: a<12x3>.; ");
    }

    @Test
    void aLetterWithSomethingWrongIsTheGames() throws Exception {
        use(choice(100));
        assertEquals("default: a<10x2>.; alt: ..; uniform: a<10x2>.; ", letters());
        assertEquals("default: .; alt: .; uniform: .; ", game.run("return Minecraft.it.fonts.letters(\"B\");"));
        assertEquals(1, StandIn.warnings().size());
    }

    @Test
    void aFontThatTheGameCantReadIsLeft() throws Exception {
        use(null);
        game.run("TrueTypeGlyphProviderDefinition.refuses = true; return 0;");
        fonts.use(choice(100));
        fonts.use(choice(110));
        for (int i = 0; i < 1000 && !fonts.isMissing(); i++) {
            Thread.sleep(10);
        }
        assertTrue(fonts.isMissing());
        assertEquals("default: ..; alt: ..; uniform: ..; ", letters());
        assertEquals(1, StandIn.warnings().size());
    }

    @Test
    void nothingIsDoneForWhoHasChosenNone() throws Exception {
        List<Thread> before = threads("mangchi letters", "mangchi fonts", "mangchi languages");
        start(folder.resolve("game"));
        game.run(OURS + "reading(); Minecraft.it.fonts.read(); " + OURS + "read(); return 0;");
        assertEquals("default: ..; alt: ..; uniform: ..; ", letters());
        assertTrue(before.containsAll(threads("mangchi letters", "mangchi fonts", "mangchi languages")));
        assertTrue(Files.notExists(folder.resolve("game")));
        // And in a version that can't have one nobody even asks.
        GameFonts.start(new Supply(new Game(Loader.FORGE, "0.0.1", folder, StandIn.LOG)));
    }

    private static FontChoice choice(int size) {
        return new FontChoice("Test", 400, size, 0);
    }
}
