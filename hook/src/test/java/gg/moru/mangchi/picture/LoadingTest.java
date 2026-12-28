package gg.moru.mangchi.picture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Origins;
import java.util.ArrayDeque;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.ClassNode;

/** The game's way since 1.21.4, with stand-ins in its shapes; {@link GameTexturesTest} goes the one before. */
class LoadingTest {
    private static final String TEXTURES = "net.minecraft.client.renderer.texture";
    private static final String FILES = "net.minecraft.server.packs.resources";

    /** What waits for a thread beside the game. */
    private final Queue<Runnable> beside = new ArrayDeque<>();
    private StandIn game;
    private Object files;

    @BeforeEach
    void begin() throws ReflectiveOperationException {
        StandIn.likeMojang("26.1.2");
        game = new StandIn(new ClassRewriter() {
            @Override
            public boolean wants(String type, byte[] bytes) {
                return false;
            }

            @Override
            public boolean rewrite(ClassNode node, Origins origins) {
                return false;
            }
        }, "java.io", TEXTURES, FILES, "net.minecraft.resources");
        game.add("net.minecraft.resources.Identifier", "public final String path; public Identifier(String path) { this.path = path; }");
        game.add(FILES + ".ResourceManager", "public String read(Identifier at) throws IOException { "
                + "if (at.path.isEmpty()) throw new FileNotFoundException(); return at.path; }");
        game.add(TEXTURES + ".TextureContents", "public final String text; public TextureContents(String text) { this.text = text; }");
        game.add(TEXTURES + ".ReloadableTexture", "public String text; public void setResource(Identifier at) {} "
                + "public void apply(TextureContents contents) { text = contents.text; }");
        game.add(TEXTURES + ".SimpleTexture extends ReloadableTexture", "private final Identifier at; "
                + "public SimpleTexture(Identifier at) { this.at = at; } "
                + "public TextureContents loadContents(ResourceManager files) throws IOException { return new TextureContents(files.read(at)); }");
        game.run("return new SimpleTexture(null);");
        files = make(FILES + ".ResourceManager");
    }

    @AfterEach
    void end() {
        StandIn.likeMojang("1.20.1");
    }

    private Object make(String type, Object... arguments) throws ReflectiveOperationException {
        return game.loadClass(type).getConstructors()[0].newInstance(arguments);
    }

    @Test
    void aFileIsReadBesideTheGameAndTakenOnItsThread() throws ReflectiveOperationException {
        Loading loading = Loading.ofThisGame();
        CompletableFuture<?> read = loading.read(files, make("net.minecraft.resources.Identifier", "title"), beside::add);
        assertFalse(read.isDone());
        beside.remove().run();
        Object texture = loading.take(files, read.join());
        assertEquals("title", texture.getClass().getField("text").get(texture));
    }

    /** Else the picture would be waited for until the game ends. */
    @Test
    void whatCannotBeReadSaysSo() throws ReflectiveOperationException {
        CompletableFuture<?> read = Loading.ofThisGame().read(files, make("net.minecraft.resources.Identifier", ""), beside::add);
        beside.remove().run();
        assertTrue(read.isCompletedExceptionally());
    }
}
