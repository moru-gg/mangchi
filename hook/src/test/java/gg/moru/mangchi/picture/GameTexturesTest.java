package gg.moru.mangchi.picture;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.sun.net.httpserver.HttpServer;
import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.core.Drawn;
import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Loader;
import gg.moru.mangchi.core.Painter;
import gg.moru.mangchi.core.PictureKind;
import gg.moru.mangchi.core.Supply;
import gg.moru.mangchi.hook.ClassRewriter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.EnumSet;
import java.util.concurrent.CountDownLatch;
import java.util.function.Supplier;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** With stand-ins that have the game's names, and pictures that are just their words. */
class GameTexturesTest {
    private static final String TEXTURES = "net.minecraft.client.renderer.texture";
    private static final String FILES = "net.minecraft.server.packs.resources";
    private static final String[] GUIDES = {"guideme.render", "appeng.client.guidebook.render"};
    private static final String MENU = "de.keksuccino.fancymenu.util.resource.resources.texture";

    /** Draws when it may. */
    public static final class KoreanPainter implements Painter {
        static volatile CountDownLatch mayDraw = new CountDownLatch(0);

        @Override
        public String getVersion() {
            return "1";
        }

        @Override
        public void load(Path folder) {}

        @Override
        public Drawn draw(String language, byte[] picture, String recipe, Path fonts) {
            try {
                mayDraw.await();
            } catch (InterruptedException ended) {
                Thread.currentThread().interrupt();
            }
            return new Drawn.Picture((new String(picture, StandardCharsets.UTF_8) + " in Korean").getBytes(StandardCharsets.UTF_8));
        }
    }

    @TempDir
    Path folder;

    private HttpServer site;
    private Supply translations;
    private StandIn game;

    @BeforeEach
    void begin() throws IOException {
        StandIn.warnings();
        KoreanPainter.mayDraw = new CountDownLatch(0);
        Files.createDirectories(folder.resolve("mods"));
        try (ZipOutputStream mod = new ZipOutputStream(Files.newOutputStream(folder.resolve("mods/atm.jar")))) {
            mod.putNextEntry(new ZipEntry("assets/atm/lang/en_us.json"));
            mod.write("{\"a\":\"A\"}".getBytes(StandardCharsets.UTF_8));
        }
        Files.createDirectories(folder.resolve("config/menu"));
        Files.write(folder.resolve("config/menu/Exit.png"), "exit".getBytes(StandardCharsets.UTF_8));
        byte[] file = gzip("{\"mods\":{\"atm\":{\"pictures\":{" + recipe("", "title") + "," + recipe("", "map") + "," + recipe("guide/", "page") + "}}},"
                + "\"pictures\":{" + recipe("config/menu/", "exit") + "}}");
        byte[] index = gzip("{\"format\":1,\"files\":{},\"modpacks\":[{\"file\":[\"" + sha256(file) + "\"," + file.length
                + ",[]],\"mods\":[\"atm\"]}],\"packs\":[]}");
        site = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        site.createContext("/", exchange -> {
            byte[] body = exchange.getRequestURI().getPath().endsWith("ko_kr.json.gz") ? index : file;
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        site.start();
    }

    @AfterEach
    void end() {
        site.stop(0);
        for (Thread thread : Thread.getAllStackTraces().keySet()) {
            if (thread.getName().startsWith("mangchi")) {
                thread.interrupt();
            }
        }
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    private static String recipe(String folder, String word) {
        return "\"" + folder + word + ".png\":[{\"of\":\"" + sha256(word.getBytes(StandardCharsets.UTF_8)) + "\",\"pieces\":[{\"text\":\"글\"}]}]";
    }

    private static String sha256(byte[] bytes) {
        try {
            StringBuilder hex = new StringBuilder();
            for (byte each : MessageDigest.getInstance("SHA-256").digest(bytes)) {
                hex.append(String.format("%02x", each));
            }
            return hex.toString();
        } catch (Exception impossible) {
            throw new AssertionError(impossible);
        }
    }

    private static byte[] gzip(String text) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream out = new GZIPOutputStream(bytes)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
        return bytes.toByteArray();
    }

    /** The game with us in it, right after it has started. */
    private void start() {
        Game about = new Game(Loader.FABRIC, "1.20.1", folder, StandIn.LOG);
        translations = new Supply(about, "http://127.0.0.1:" + site.getAddress().getPort() + "/", 5_000,
                "http://127.0.0.1:1/", 0);
        ClassRewriter rewriter = TextureRewriter.start(about, translations);
        translations.start();
        translations.settle("ko_kr");
        translations.await();
        game = new StandIn(rewriter, "java.io", "java.util", "java.util.concurrent", "java.util.concurrent.atomic", TEXTURES, FILES,
                "net.minecraft.resources", "net.minecraft.client", MENU);
        game.add("net.minecraft.resources.ResourceLocation", "private final String name; "
                + "public ResourceLocation(String namespace, String path) { name = namespace + \":\" + path; } "
                + "public String toString() { return name; } public int hashCode() { return name.hashCode(); } "
                + "public boolean equals(Object other) { return name.equals(String.valueOf(other)); }");
        game.add(FILES + ".Resource", "private final String text; public Resource(String text) { this.text = text; } "
                + "public InputStream open() { return new ByteArrayInputStream(text.getBytes()); }");
        game.add(FILES + ".ResourceManager", "public Optional<Resource> getResource(ResourceLocation at) { String name = at.toString(); "
                + "return Optional.of(new Resource(name.substring(Math.max(3, name.lastIndexOf('/')) + 1, name.length() - 4))); }");
        game.add(TEXTURES + ".AbstractTexture", "public boolean isGone; public void releaseId() { isGone = true; } "
                + "public void load(ResourceManager files) throws IOException {}");
        game.add(TEXTURES + ".SimpleTexture extends AbstractTexture", "protected final ResourceLocation location; public String text; "
                + "public SimpleTexture(ResourceLocation location) { this.location = location; } "
                + "public void load(ResourceManager files) throws IOException { text = image(files).text; } "
                + "protected TextureImage image(ResourceManager files) { return TextureImage.load(files, location); } "
                + "public static class TextureImage { public String text; "
                + "public static TextureImage load(ResourceManager files, ResourceLocation location) { try { "
                + "InputStream file = files.getResource(location).get().open(); TextureImage image = new TextureImage(); "
                + "image.text = new String(file.readAllBytes()); return image; } catch (IOException failed) { return null; } } }");
        game.add(TEXTURES + ".PreloadedTexture extends SimpleTexture", "private final CompletableFuture<TextureImage> image; "
                + "public PreloadedTexture(ResourceManager files, ResourceLocation location, Executor beside) { super(location); "
                + "image = CompletableFuture.supplyAsync(() -> TextureImage.load(files, location), beside); } "
                + "protected TextureImage image(ResourceManager files) { return image.join(); } "
                + "public CompletableFuture<Void> getFuture() { return image.thenApply(done -> null); }");
        game.add(TEXTURES + ".TextureManager", "private final Map<ResourceLocation, AbstractTexture> byPath = new HashMap<>(); "
                + "public void register(ResourceLocation at, AbstractTexture texture) { byPath.put(at, texture); } "
                + "public String seen(ResourceLocation at) { return ((DynamicTexture) byPath.get(at)).text; } "
                + "public AbstractTexture get(String path) throws IOException { ResourceLocation at = new ResourceLocation(\"atm\", path); "
                + "AbstractTexture known = byPath.get(at); if (known == null) { known = new SimpleTexture(at); "
                + "known.load(Minecraft.GAME.getResourceManager()); byPath.put(at, known); } return known; } "
                + "public void reload() throws IOException { for (AbstractTexture each : byPath.values()) each.load(Minecraft.GAME.getResourceManager()); }");
        game.add("com.mojang.blaze3d.platform.NativeImage", "public String text; public static NativeImage read(InputStream file) "
                + "throws IOException { NativeImage image = new NativeImage(); image.text = new String(file.readAllBytes()); return image; }");
        game.add(TEXTURES + ".DynamicTexture extends AbstractTexture", "public final String text; "
                + "public DynamicTexture(com.mojang.blaze3d.platform.NativeImage image) { text = image.text; }");
        game.add(MENU + ".PngTexture", "public boolean isClosed; private ResourceLocation location; "
                + "private com.mojang.blaze3d.platform.NativeImage image; public boolean isClosed() { return isClosed; } "
                + "public static PngTexture of(String path) { try { return of(new FileInputStream(path), path, new PngTexture()); } "
                + "catch (IOException failed) { throw new UncheckedIOException(failed); } } "
                + "static PngTexture of(InputStream file, String path, PngTexture into) { "
                + "((Runnable) () -> populateTexture(into, file, path)).run(); return into; } "
                + "static void populateTexture(PngTexture into, InputStream file, String path) { "
                + "try { into.image = com.mojang.blaze3d.platform.NativeImage.read(file); } "
                + "catch (IOException failed) { throw new UncheckedIOException(failed); } } "
                + "public ResourceLocation getResourceLocation() { if (location == null) { location = new ResourceLocation(\"fancymenu\", \"1\"); "
                + "Minecraft.GAME.getTextureManager().register(location, new DynamicTexture(image)); } return location; }");
        for (String guide : GUIDES) {
            game.add(guide + ".GuidePageTexture", "public final String text; GuidePageTexture(byte[] image) { text = new String(image); } "
                    + "public static GuidePageTexture load(ResourceLocation location, byte[] image) { return new GuidePageTexture(image); }");
        }
        game.add("net.minecraft.client.Minecraft implements java.util.concurrent.Executor", "public static final Minecraft GAME = new Minecraft(); "
                + "private final TextureManager textures = new TextureManager(); private final ResourceManager files = new ResourceManager(); "
                + "private final Queue<Runnable> waiting = new ConcurrentLinkedQueue<>(); "
                + "public TextureManager getTextureManager() { return textures; } public ResourceManager getResourceManager() { return files; } "
                + "public void execute(Runnable action) { waiting.add(action); } "
                + "public void frame() { for (Runnable next; (next = waiting.poll()) != null; ) next.run(); } ");
        game.run("gg.moru.mangchi.text.GameLanguage.running(Minecraft.GAME); return null;");
        translations.gameIsUp();
    }

    /** What is to be seen under a name in the next frame, and whether the graphics card still has it. */
    private String look(String word) {
        return game.run("Minecraft.GAME.frame(); try { SimpleTexture seen = (SimpleTexture) Minecraft.GAME.getTextureManager().get(\"" + word + ".png\"); "
                + "return seen.text + (seen.isGone ? \", but gone\" : \"\"); } catch (IOException failed) { return failed; }");
    }

    private void readPacksAgain() {
        GameTextures.forget();
        game.run("Minecraft.GAME.frame(); try { Minecraft.GAME.getTextureManager().reload(); } catch (IOException failed) { return failed; } return null;");
    }

    private void awaitSeeing(String word, String text) throws InterruptedException {
        await(text, () -> look(word));
    }

    private static void await(String text, Supplier<String> look) throws InterruptedException {
        long until = System.nanoTime() + 10_000_000_000L;
        String seen = look.get();
        while (!seen.equals(text) && System.nanoTime() < until) {
            Thread.sleep(10);
            seen = look.get();
        }
        assertEquals(text, seen);
    }

    @Test
    void aPictureIsChangedOnceItIsDrawn() throws InterruptedException {
        KoreanPainter.mayDraw = new CountDownLatch(1);
        start();
        assertEquals("title", look("title"));
        KoreanPainter.mayDraw.countDown();
        awaitSeeing("title", "title in Korean");
        assertEquals("other", look("other"));
    }

    @Test
    void theOriginalComesBackForAsLongAsSomebodyWantsIt() throws InterruptedException {
        start();
        awaitSeeing("title", "title in Korean");
        for (int time = 0; time < 2; time++) {
            GameTextures.showOriginals(true);
            awaitSeeing("title", "title");
            assertEquals("map", look("map"));
            GameTextures.showOriginals(false);
            awaitSeeing("title", "title in Korean");
            awaitSeeing("map", "map in Korean");
        }
        // Whoever has looked at both has both at hand.
        GameTextures.showOriginals(true);
        assertEquals("title", look("title"));
        GameTextures.showOriginals(false);
        assertEquals("title in Korean", look("title"));
    }

    @Test
    void turnedOffEverythingIsAsItWasMade() throws InterruptedException {
        start();
        awaitSeeing("title", "title in Korean");
        GameTextures.show(Collections.emptySet());
        awaitSeeing("title", "title");
        assertEquals("map", look("map"));
        GameTextures.show(EnumSet.allOf(PictureKind.class));
        awaitSeeing("title", "title in Korean");
        awaitSeeing("map", "map in Korean");
        GameTextures.show(Collections.emptySet());
        readPacksAgain();
        assertEquals("title", look("title"));
        GameTextures.show(EnumSet.allOf(PictureKind.class));
        awaitSeeing("title", "title in Korean");
    }

    @Test
    void whatIsForOneThingStaysWhileAnotherIsTurnedOff() throws InterruptedException {
        start();
        look("other");
        game.add("run.Menu", "public static final PngTexture EXIT = PngTexture.of(" + StandIn.quoted(folder.resolve("config/menu/Exit.png")) + "); "
                + "public static final guideme.render.GuidePageTexture page() { "
                + "return guideme.render.GuidePageTexture.load(new ResourceLocation(\"atm\", \"page.png\"), \"page\".getBytes()); }");
        Supplier<String> menu = () -> game.run("Minecraft.GAME.frame(); "
                + "return Minecraft.GAME.getTextureManager().seen(run.Menu.EXIT.getResourceLocation());");
        Supplier<String> guide = () -> game.run("return run.Menu.page().text;");
        await("exit in Korean", menu);
        await("page in Korean", guide);
        GameTextures.show(EnumSet.of(PictureKind.GUIDE));
        await("exit", menu);
        assertEquals("page in Korean", guide.get());
        GameTextures.show(EnumSet.of(PictureKind.MENU));
        await("exit in Korean", menu);
        assertEquals("page", guide.get());
    }

    @Test
    void afterTheGameHasReadItsPacksAgainNothingOldComesBack() throws InterruptedException {
        start();
        awaitSeeing("title", "title in Korean");
        GameTextures.showOriginals(true);
        awaitSeeing("title", "title");
        GameTextures.showOriginals(false);
        assertEquals("title in Korean", look("title"));
        readPacksAgain();
        assertEquals("title in Korean", look("title"));
        GameTextures.showOriginals(true);
        awaitSeeing("title", "title");
    }

    /** FancyMenu loads its pictures itself, from the game's folder, and keeps them under names of its own. */
    @Test
    void aMenusPictureIsChangedToo() throws InterruptedException {
        KoreanPainter.mayDraw = new CountDownLatch(1);
        start();
        look("other");
        game.add("run.Menu", "public static final PngTexture EXIT = PngTexture.of(" + StandIn.quoted(folder.resolve("config/menu/Exit.png")) + ");");
        Supplier<String> look = () -> game.run("Minecraft.GAME.frame(); "
                + "return Minecraft.GAME.getTextureManager().seen(run.Menu.EXIT.getResourceLocation());");
        assertEquals("exit", look.get());
        KoreanPainter.mayDraw.countDown();
        await("exit in Korean", look);
        for (int time = 0; time < 3; time++) {
            GameTextures.showOriginals(true);
            await("exit", look);
            GameTextures.showOriginals(false);
            assertEquals("exit in Korean", look.get());
        }
        // The menu keeps what it has when somebody chooses another language.
        translations.remember("en_us");
        await("exit", look);
        translations.remember("ko_kr");
        await("exit in Korean", look);
    }

    /** The first translation of a modpack may be made while its menu is open. */
    @Test
    void aMenusPictureIsChangedThatWasThereBeforeItsTranslation() throws InterruptedException {
        start();
        awaitSeeing("title", "title in Korean");
        translations.remember("en_us");
        awaitSeeing("title", "title");
        game.add("run.Menu", "public static final PngTexture EXIT = PngTexture.of(" + StandIn.quoted(folder.resolve("config/menu/Exit.png")) + ");");
        Supplier<String> look = () -> game.run("Minecraft.GAME.frame(); "
                + "return Minecraft.GAME.getTextureManager().seen(run.Menu.EXIT.getResourceLocation());");
        assertEquals("exit", look.get());
        translations.remember("ko_kr");
        await("exit in Korean", look);
        GameTextures.showOriginals(true);
        await("exit", look);
    }

    /** GuideME and the guide of AE2 load them for each page, whenever somebody opens it, and name them from their own folder. */
    @Test
    void aGuidesPictureIsOursOnceItIsDrawn() throws InterruptedException {
        start();
        look("other");
        for (String guide : GUIDES) {
            await("page in Korean", () -> game.run("Minecraft.GAME.frame(); return " + guide
                    + ".GuidePageTexture.load(new ResourceLocation(\"atm\", \"page.png\"), \"page\".getBytes()).text;"));
        }
    }
}
