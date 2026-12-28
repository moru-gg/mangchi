package gg.moru.mangchi.font;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.core.Folder;
import gg.moru.mangchi.core.FontChoice;
import gg.moru.mangchi.core.Fonts;
import gg.moru.mangchi.core.Settings;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** In classes with the names and the shapes of those of 1.12.2, which draw a letter as the game does it. */
class PagesTest {
    private static final String CLIENT = "net.minecraft.client";
    private static final String TEXTURE = CLIENT + ".renderer.texture";

    @TempDir Path folder;

    private StandIn game;
    private Fonts fonts;

    @BeforeEach
    void start() throws Exception {
        StandIn.likeForge("1.12.2");
        Files.createDirectories(folder.resolve("fonts"));
        Files.write(folder.resolve("fonts/test.ttf"), BoxFont.of("한"));
        // In the game's own pictures every letter is one pixel in the upper left corner of its square.
        BufferedImage own = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < 256; i++) {
            own.setRGB(i % 16 * 16, i / 16 * 16, 0xFFFFFFFF);
        }
        ImageIO.write(own, "png", folder.resolve("own.png").toFile());

        game = new StandIn(Collections.emptyList(), "java.util", "java.util.concurrent", "java.io", CLIENT, CLIENT + ".gui", CLIENT + ".resources",
                TEXTURE, "net.minecraft.util");
        game.add(CLIENT + ".Minecraft implements Executor", "public static final Minecraft it = new Minecraft(); public volatile int scale = 2;"
                + " public final TextureManager textures = new TextureManager(); public final IReloadableResourceManager files = new SimpleReloadableResourceManager();"
                + " public final FontRenderer field_71466_p = new FontRenderer(\"textures/font/ascii.png\"); public final FontRenderer ofAMod = new FontRenderer(\"font.png\");"
                + " private final Queue<Runnable> tasks = new ConcurrentLinkedQueue<>(); public void execute(Runnable task) { tasks.add(task); }"
                + " public Minecraft frame() { for (Runnable task = tasks.poll(); task != null; task = tasks.poll()) task.run(); return this; }"
                + " public void read() { field_71466_p.read(); ofAMod.read(); }");
        game.add(CLIENT + ".gui.ScaledResolution", "private final int scale; public ScaledResolution(Minecraft game) { scale = game.scale; }"
                + " public int func_78325_e() { return scale; }");
        game.add(CLIENT + ".gui.FontRenderer", "private final byte[] field_78287_e = new byte[65536]; private final int[] field_78286_d = new int[256];"
                + " private final float[] charWidthFloat = new float[256]; private final int[] colorCode = new int[32];"
                + " private final ResourceLocation field_111273_g; public FontRenderer(String picture) { field_111273_g = new ResourceLocation(\"minecraft\", picture); read(); }"
                + " public void read() { Arrays.fill(field_78287_e, (byte) 1); Arrays.fill(field_78286_d, 2); Arrays.fill(charWidthFloat, 2); }"
                // How far it is to the next letter, and how much is drawn of this one from left to right and from top to bottom.
                + " public String wide(char letter) { int size = field_78287_e[letter] & 255; float next = ((size & 15) + 1 - (size >> 4)) / 2f + 1;"
                + "  return next + Minecraft.it.textures.seen(new ResourceLocation(\"minecraft\", String.format(\"textures/font/unicode_page_%02x.png\", letter / 256)), letter % 256); }"
                + " public String latin(char letter) { return field_78286_d[letter] + \"=\" + charWidthFloat[letter]"
                + "  + Minecraft.it.textures.seen(field_111273_g, letter); }");
        game.add(TEXTURE + ".TextureManager", "private final Map<ResourceLocation, ITextureObject> field_110585_a = new HashMap<>();"
                + " public String seen(ResourceLocation name, int letter) { int number = field_110585_a.computeIfAbsent(name, unknown -> new SimpleTexture()).func_110552_b();"
                + "  return TextureUtil.seen(number, letter); }");
        game.addInterface(TEXTURE + ".ITextureObject", "int func_110552_b(); void func_110551_a(IResourceManager files);");
        game.add(TEXTURE + ".AbstractTexture implements ITextureObject", "private int number = TextureUtil.func_110996_a();"
                + " public int func_110552_b() { return number; } public void func_147631_c() { TextureUtil.func_147942_a(number); }"
                + " public void func_110551_a(IResourceManager files) {}");
        game.add(TEXTURE + ".SimpleTexture extends AbstractTexture", "");
        game.add(TEXTURE + ".TextureUtil", "private static int last; private static final Map<Integer, int[]> PICTURES = new HashMap<>();"
                + " public static int func_110996_a() { PICTURES.put(++last, new int[0]); return last; }"
                + " public static void func_110991_a(int number, int wide, int high) { PICTURES.put(number, new int[wide * high]); }"
                + " public static void func_110988_a(int number, int[] colors, int wide, int high) { System.arraycopy(colors, 0, PICTURES.get(number), 0, colors.length); }"
                + " public static void func_147942_a(int number) { if (PICTURES.remove(number) == null) throw new IllegalStateException(\"twice\"); }"
                + " public static int kept() { return PICTURES.size(); }"
                + " static String seen(int number, int letter) { int[] colors = PICTURES.get(number); if (colors.length == 0) return \" own\";"
                + "  int side = (int) Math.sqrt(colors.length), square = side / 16, right = 0, bottom = 0;"
                + "  for (int i = 0; i < square * square; i++) if (colors[(letter / 16 * square + i / square) * side + letter % 16 * square + i % square] >>> 24 != 0) {"
                + "   right = Math.max(right, i % square + 1); bottom = Math.max(bottom, i / square + 1); }"
                + "  return \" \" + right + \"x\" + bottom + \" of \" + square; }");
        game.addInterface(CLIENT + ".resources.IResourceManager", "IResource func_110536_a(ResourceLocation name) throws IOException;");
        game.addInterface(CLIENT + ".resources.IReloadableResourceManager extends IResourceManager", "");
        game.addInterface(CLIENT + ".resources.IResource", "InputStream func_110527_b();");
        game.add(CLIENT + ".resources.SimpleReloadableResourceManager implements IReloadableResourceManager",
                "public final List<Object> field_110546_b = new ArrayList<>(); public IResource func_110536_a(ResourceLocation name) throws IOException {"
                + " InputStream file = new FileInputStream(" + StandIn.quoted(folder.resolve("own.png")) + "); return () -> file; }");
        game.add("net.minecraft.util.ResourceLocation", "public final String path; public ResourceLocation(String space, String path) { this.path = space + path; }"
                + " public int hashCode() { return path.hashCode(); } public boolean equals(Object other) { return path.equals(((ResourceLocation) other).path); }");
        game.run("gg.moru.mangchi.text.GameLanguage.running(Minecraft.it);"
                + " ((SimpleReloadableResourceManager) Minecraft.it.files).field_110546_b.addAll(List.of(\"another\", Minecraft.it.ofAMod)); return 0;");

        Settings settings = new Settings(new Folder(folder.resolve("game"), StandIn.LOG));
        fonts = new Fonts(settings, StandIn.LOG, Collections.singletonList(folder.resolve("fonts")), () -> "ko_kr");
        GameFonts.start(fonts, StandIn.LOG);
    }

    @AfterEach
    void close() throws Exception {
        fonts.use(null);
        waitFor("2.0 own", "wide", '한');
        assertEquals("2=2.0 own", drawn("latin", 'A'));
        StandIn.likeMojang("1.20.1");
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    private String drawn(String how, char letter) {
        return game.run("return Minecraft.it.frame().field_71466_p." + how + "('" + letter + "');");
    }

    private void waitFor(String wanted, String how, char letter) throws InterruptedException {
        for (int i = 0; i < 100 && !drawn(how, letter).equals(wanted); i++) {
            Thread.sleep(50);
        }
        assertEquals(wanted, drawn(how, letter));
    }

    @Test
    void drawsWhatTheFontHasAndKeepsTheRest() throws Exception {
        assertEquals("2.0 own", drawn("wide", '한'));
        fonts.use(new FontChoice("Test", 400, 100, 0));
        // Five of the game's pixels wide and seven high, with one between it and the next.
        waitFor("6.0 10x14 of 16", "wide", '한');
        assertEquals("6.0 10x14 of 16", drawn("wide", 'A'));
        assertEquals("6=6.0 10x14 of 16", drawn("latin", 'A'));
        assertEquals("2.0 1x1 of 16", drawn("wide", '픽'), "in the same picture, and the font doesn't have it");
        assertEquals("2=2.0 1x1 of 16", drawn("latin", 'B'));
        assertEquals("2.0 own", drawn("wide", '가'), "in a picture that has none of the font's letters");
    }

    /** They have their own tables, and their pictures are the game's: what has another first picture keeps the widths for that. */
    @Test
    void theFontOfAModGoesWithThem() throws Exception {
        fonts.use(new FontChoice("Test", 400, 100, 0));
        waitFor("6.0 10x14 of 16", "wide", '한');
        assertEquals("6.0 10x14 of 16", game.run("return Minecraft.it.ofAMod.wide('한');"));
        assertEquals("2=2.0 own", game.run("return Minecraft.it.ofAMod.latin('A');"));
    }

    @Test
    void isThereAgainWhenTheGameHasReadAllItsPacks() throws Exception {
        fonts.use(new FontChoice("Test", 400, 100, 0));
        waitFor("6.0 10x14 of 16", "wide", '한');
        game.run("gg.moru.mangchi.font.GameFonts.readingAtOnce(); Minecraft.it.read(); return 0;");
        waitFor("6.0 10x14 of 16", "wide", '한');
        game.run("Minecraft.it.scale = 4; return 0;");
        waitFor("6.0 20x28 of 32", "wide", '한');
        String kept = game.run("return TextureUtil.kept();");
        fonts.use(new FontChoice("Test", 400, 75, 0));
        waitFor("5.0 15x28 of 32", "wide", '한');
        assertEquals(kept, game.run("return TextureUtil.kept();"), "those of before are gone");
    }
}
