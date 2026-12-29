package gg.moru.mangchi.ui.game;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.math.Matrix4f;
import gg.moru.mangchi.ui.Canvas;
import gg.moru.mangchi.ui.Door;
import gg.moru.mangchi.ui.Overlay;
import gg.moru.mangchi.ui.Pixels;
import gg.moru.mangchi.ui.View;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.function.IntUnaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LanguageSelectScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.TextComponent;
import net.minecraftforge.client.ForgeHooksClient;

/** The game until 1.16, which has no shaders for its screens yet. */
public class GameScreen extends Screen implements Canvas, View {
    /** What the graphics card calls four corners. */
    private static final int QUADS = 7;

    final Overlay overlay;
    final Minecraft game = Minecraft.getInstance();
    private final Window window = game.getWindow();
    private final NativeImage picture = new NativeImage(SHEET, SHEET, true);
    private final DynamicTexture texture = new DynamicTexture(picture);
    /** Where the player goes back to; null for the world. */
    private Screen before;
    /** The same if it is still there to be seen. */
    private Screen behind;
    private PoseStack stack;

    public GameScreen(Overlay overlay) {
        super(TextComponent.EMPTY);
        this.overlay = overlay;
    }

    @Override
    public void open() {
        if (game.getOverlay() != null) {
            // The game is loading, and shows only that.
            end();
            return;
        }
        if (game.screen instanceof Door) {
            // From a list of mods, which has put its pictures away.
            before = (Screen) ((Door) game.screen).before();
        } else {
            if (game.screen != null && !isMenu()) {
                // The server has to know that a chest is closed.
                game.screen.onClose();
            }
            behind = isMenu() ? game.screen : null;
            before = behind;
        }
        game.setScreen(this);
    }

    private boolean isMenu() {
        return game.screen instanceof TitleScreen || game.screen instanceof PauseScreen;
    }

    @Override
    public void render(PoseStack stack, int mouseX, int mouseY, float partial) {
        try {
            if (behind != before) {
                renderBackground(stack);
            }
            // Mods lay what they have over a screen when Forge tells them that it is drawn.
            behind(() -> ForgeHooksClient.drawScreen(behind, stack, -1, -1, partial));
        } catch (RuntimeException | LinkageError problem) {
            overlay.failed(problem);
        }
        RenderSystem.clear(256, false); // The depth: texts below us are nearer to the eye than those the game writes for us.
        draw(stack);
    }

    @Override
    public void draw(Object stack) {
        this.stack = (PoseStack) stack;
        overlay.frame(this, mouseX(), mouseY());
    }

    float mouseX() {
        return pixels(game.mouseHandler.xpos());
    }

    float mouseY() {
        return pixels(game.mouseHandler.ypos());
    }

    /** On some computers the mouse has fewer places than the window has pixels. */
    float pixels(double places) {
        return (float) (places * window.getWidth() / window.getScreenWidth());
    }

    @Override
    public Place place() {
        if (game.getOverlay() != null) {
            return Place.ELSEWHERE;
        }
        if (game.screen == null) {
            // With F1 a player has everything taken away that is not the world.
            return game.level == null || game.options.hideGui ? Place.ELSEWHERE : Place.WORLD;
        }
        // Without a menu the game is only paused, to be looked at.
        return game.screen instanceof PauseScreen && !game.screen.children().isEmpty() ? Place.PAUSE : Place.ELSEWHERE;
    }

    @Override
    public int pixelsAcross() {
        return window.getWidth();
    }

    @Override
    public int pixelsDown() {
        return window.getHeight();
    }

    @Override
    public float gameScale() {
        return (float) window.getGuiScale();
    }

    @Override
    public void refresh(int[] colors, int left, int top, int right, int bottom) {
        for (int y = top; y < bottom; y++) {
            for (int x = left; x < right; x++) {
                int argb = colors[y * SHEET + x];
                picture.setPixelRGBA(x, y, argb & 0xFF00FF00 | argb >> 16 & 0xFF | (argb & 0xFF) << 16);
            }
        }
        texture.upload();
        // Between two pixels while something moves, and exactly on them when it stands. The game forgets it with each upload.
        texture.setFilter(true, false);
    }

    @Override
    public void paint(float[] places, int[] colors, int count) {
        paint(places, count, i -> colors[i]);
    }

    @Override
    public void shade(float[] places, int color, int count) {
        paint(places, count, i -> color);
    }

    private void paint(float[] places, int count, IntUnaryOperator colors) {
        game.renderBuffers().bufferSource().endBatch();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableLighting();
        // The game leaves out what is fainter than a tenth.
        RenderSystem.disableAlphaTest();
        RenderSystem.enableTexture();
        RenderSystem.bindTexture(texture.getId());
        Matrix4f pose = stack.last().pose();
        float pixel = 1 / gameScale();
        Tesselator tesselator = Tesselator.getInstance();
        BufferBuilder buffer = tesselator.getBuilder();
        buffer.begin(QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        // The corners of a rectangle against the clock, from the lower left.
        for (int i = 0; i < 4 * count; i++) {
            int at = i / 4 * 8;
            int across = (i + 1 & 2) == 0 ? 0 : 2;
            int down = (i & 2) == 0 ? 3 : 1;
            int argb = colors.applyAsInt(i / 4);
            buffer.vertex(pose, places[at + across] * pixel, places[at + down] * pixel, 0)
                    .uv(places[at + 4 + across], places[at + 4 + down])
                    .color(argb >> 16 & 0xFF, argb >> 8 & 0xFF, argb & 0xFF, argb >>> 24).endVertex();
        }
        tesselator.end();
        RenderSystem.enableAlphaTest();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    @Override
    public float gameTextWidth(String line) {
        return game.font.width(line);
    }

    @Override
    public void gameText(
            String line, float x, float y, float scale, int color, int left, int top, int right, int bottom) {
        float pixel = 1 / gameScale();
        RenderSystem.enableScissor(left, window.getHeight() - bottom, Math.max(0, right - left), Math.max(0, bottom - top));
        stack.pushPose();
        stack.translate(x * pixel, y * pixel, 0);
        stack.scale(scale * pixel, scale * pixel, 1);
        game.font.draw(stack, line, 0, 0, color);
        stack.popPose();
        RenderSystem.disableScissor();
    }

    @Override
    public String clipboard() {
        return game.keyboardHandler.getClipboard();
    }

    @Override
    public void clipboard(String text) {
        game.keyboardHandler.setClipboard(text);
    }

    @Override
    public Pixels read(byte[] file) throws IOException {
        try (NativeImage image = NativeImage.read(new ByteArrayInputStream(file))) {
            int[] colors = new int[image.getWidth() * image.getHeight()];
            for (int i = 0; i < colors.length; i++) {
                int abgr = image.getPixelRGBA(i % image.getWidth(), i / image.getWidth());
                colors[i] = abgr & 0xFF00FF00 | abgr >> 16 & 0xFF | (abgr & 0xFF) << 16;
            }
            return new Pixels(image.getWidth(), image.getHeight(), colors);
        }
    }

    @Override
    public void close() {
        game.setScreen(before);
    }

    @Override
    public void chooseLanguage() {
        game.setScreen(new LanguageSelectScreen(before, game.options, game.getLanguageManager()));
    }

    /** The one behind has to fit when it comes back, and until then. */
    @Override
    public void resize(Minecraft game, int width, int height) {
        super.resize(game, width, height);
        behind(() -> behind.resize(game, width, height));
    }

    /**
     * Does something with the screen behind this one, which is the game's for that long: FancyMenu looks up the
     * places of what it draws by the screen the game says it is in.
     */
    private void behind(Runnable action) {
        if (behind == null) {
            return;
        }
        game.screen = behind;
        try {
            action.run();
        } finally {
            game.screen = this;
        }
    }

    @Override
    public void removed() {
        end();
    }

    @Override
    public void end() {
        overlay.closed();
        texture.close();
    }

    @Override
    public void onClose() {
        close();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        overlay.pressed((float) x * gameScale(), (float) y * gameScale(), button);
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        overlay.released((float) x * gameScale(), (float) y * gameScale(), button);
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double lines) {
        overlay.scrolled((float) x * gameScale(), (float) y * gameScale(), (float) lines);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        return overlay.key(key, (modifiers & 10) != 0, (modifiers & 1) != 0, (modifiers & 4) != 0);
    }

    @Override
    public boolean charTyped(char letter, int modifiers) {
        overlay.typed(letter);
        return true;
    }
}
