package gg.moru.mangchi.ui.game;

import gg.moru.mangchi.ui.Canvas;
import gg.moru.mangchi.ui.Door;
import gg.moru.mangchi.ui.OldKeys;
import gg.moru.mangchi.ui.Overlay;
import gg.moru.mangchi.ui.Pixels;
import gg.moru.mangchi.ui.View;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.IntBuffer;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.GuiLanguage;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ChatAllowedCharacters;
import net.minecraftforge.client.ForgeHooksClient;
import org.lwjgl.BufferUtils;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

/** The game until 1.12: OpenGL as it was before shaders, and keys and the mouse by LWJGL 2. */
public class GameScreen extends GuiScreen implements Canvas, View {
    final Overlay overlay;
    final Minecraft game = Minecraft.getMinecraft();
    private final int texture = GlStateManager.generateTexture();
    /** Where the player goes back to; null for the world. */
    private GuiScreen before;
    /** The same if it is still there to be seen. */
    private GuiScreen behind;
    private float scale = 1;

    public GameScreen(Overlay overlay) {
        this.overlay = overlay;
        GlStateManager.bindTexture(texture);
        // Between two pixels while something moves, and exactly on them when it stands.
        GlStateManager.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GlStateManager.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GlStateManager.glTexImage2D(
                GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, SHEET, SHEET, 0, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, null);
    }

    @Override
    public void open() {
        if (game.currentScreen instanceof Door) {
            // From the list of mods, which has put its pictures away.
            before = (GuiScreen) ((Door) game.currentScreen).before();
        } else {
            if (game.currentScreen instanceof GuiContainer) {
                // The server has to know that a chest is closed.
                game.player.closeScreen();
            }
            behind = isMenu() ? game.currentScreen : null;
            before = behind;
        }
        game.displayGuiScreen(this);
    }

    private boolean isMenu() {
        return game.currentScreen instanceof GuiMainMenu || game.currentScreen instanceof GuiIngameMenu;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partial) {
        try {
            if (behind != before) {
                drawDefaultBackground();
            }
            behind(() -> ForgeHooksClient.drawScreen(behind, -1, -1, partial));
        } catch (RuntimeException | LinkageError problem) {
            overlay.failed(problem);
        }
        draw(null);
    }

    @Override
    public void draw(Object graphics) {
        scale = new ScaledResolution(game).getScaleFactor();
        overlay.frame(this, mouseX(), mouseY());
    }

    float mouseX() {
        return Mouse.getX();
    }

    float mouseY() {
        return fromAbove(Mouse.getY());
    }

    /** The mouse is counted from below. */
    int fromAbove(int y) {
        return game.displayHeight - 1 - y;
    }

    @Override
    public Place place() {
        if (game.currentScreen == null) {
            // With F1 a player has everything taken away that is not the world.
            return game.world == null || game.gameSettings.hideGUI ? Place.ELSEWHERE : Place.WORLD;
        }
        return game.currentScreen instanceof GuiIngameMenu ? Place.PAUSE : Place.ELSEWHERE;
    }

    @Override
    public int pixelsAcross() {
        return game.displayWidth;
    }

    @Override
    public int pixelsDown() {
        return game.displayHeight;
    }

    @Override
    public float gameScale() {
        return scale;
    }

    @Override
    public void refresh(int[] colors, int left, int top, int right, int bottom) {
        // Whole lines, for that is how they lie there.
        IntBuffer lines = BufferUtils.createIntBuffer((bottom - top) * SHEET);
        lines.put(colors, top * SHEET, lines.capacity());
        lines.flip();
        GlStateManager.bindTexture(texture);
        GlStateManager.glTexSubImage2D(
                GL11.GL_TEXTURE_2D, 0, 0, top, SHEET, bottom - top, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, lines);
    }

    @Override
    public void paint(float[] places, int[] colors, int count) {
        begin();
        for (int i = 0; i < count; i++) {
            rectangle(places, i, colors[i]);
        }
        finish();
    }

    @Override
    public void shade(float[] places, int color, int count) {
        begin();
        for (int i = 0; i < count; i++) {
            rectangle(places, i, color);
        }
        finish();
    }

    private void begin() {
        prepare();
        GlStateManager.bindTexture(texture);
        Tessellator.getInstance().getBuffer().begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
    }

    /** Whatever was drawn before may have left it in any way. */
    private static void prepare() {
        GlStateManager.disableLighting();
        GlStateManager.disableFog();
        GlStateManager.disableDepth();
        // It leaves out what is fainter than a tenth.
        GlStateManager.disableAlpha();
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        GlStateManager.color(1, 1, 1, 1);
    }

    private static void giveBack() {
        GlStateManager.enableAlpha();
        GlStateManager.enableDepth();
        GlStateManager.color(1, 1, 1, 1);
    }

    /** Against the clock, from the lower left. */
    private void rectangle(float[] places, int i, int color) {
        BufferBuilder buffer = Tessellator.getInstance().getBuffer();
        int at = 8 * i;
        for (int corner = 0; corner < 4; corner++) {
            int across = at + ((corner + 1 & 2) == 0 ? 0 : 2);
            int down = at + ((corner & 2) == 0 ? 3 : 1);
            buffer.pos(places[across] / scale, places[down] / scale, 0).tex(places[across + 4], places[down + 4])
                    .color(color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF, color >>> 24).endVertex();
        }
    }

    private static void finish() {
        Tessellator.getInstance().draw();
        giveBack();
    }

    @Override
    public float gameTextWidth(String line) {
        return game.fontRenderer.getStringWidth(line);
    }

    @Override
    public void gameText(
            String line, float x, float y, float size, int color, int left, int top, int right, int bottom) {
        prepare();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(left, game.displayHeight - bottom, Math.max(0, right - left), Math.max(0, bottom - top));
        GlStateManager.pushMatrix();
        GlStateManager.translate(x / scale, y / scale, 0);
        GlStateManager.scale(size / scale, size / scale, 1);
        game.fontRenderer.drawString(line, 0, 0, color, false);
        GlStateManager.popMatrix();
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        giveBack();
    }

    @Override
    public String clipboard() {
        return getClipboardString();
    }

    @Override
    public void clipboard(String text) {
        setClipboardString(text);
    }

    @Override
    public Pixels read(byte[] file) throws IOException {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(file));
        if (image == null) {
            throw new IOException("this is no picture");
        }
        int width = image.getWidth();
        return new Pixels(width, image.getHeight(), image.getRGB(0, 0, width, image.getHeight(), null, 0, width));
    }

    @Override
    public void close() {
        game.displayGuiScreen(before);
    }

    @Override
    public void chooseLanguage() {
        game.displayGuiScreen(new GuiLanguage(before, game.gameSettings, game.getLanguageManager()));
    }

    /** The one behind has to fit when it comes back, and until then. */
    @Override
    public void onResize(Minecraft game, int width, int height) {
        super.onResize(game, width, height);
        behind(() -> behind.onResize(game, width, height));
    }

    /** Does something with the screen behind this one, which is the game's for that long. */
    private void behind(Runnable action) {
        if (behind == null) {
            return;
        }
        game.currentScreen = behind;
        try {
            action.run();
        } finally {
            game.currentScreen = this;
        }
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        end();
    }

    @Override
    public void end() {
        overlay.closed();
        GlStateManager.deleteTexture(texture);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    /** The game would count in its own pixels, which are larger. */
    @Override
    public void handleMouseInput() {
        float x = Mouse.getEventX();
        float y = fromAbove(Mouse.getEventY());
        int button = Mouse.getEventButton();
        if (button >= 0 && Mouse.getEventButtonState()) {
            overlay.pressed(x, y, button);
        } else if (button >= 0) {
            overlay.released(x, y, button);
        }
        if (Mouse.getEventDWheel() != 0) {
            overlay.scrolled(x, y, Mouse.getEventDWheel() / 120f);
        }
    }

    @Override
    protected void keyTyped(char letter, int key) {
        boolean isControl = isCtrlKeyDown();
        boolean isAlt = isAltKeyDown();
        overlay.key(OldKeys.toNew(key), isControl, isShiftKeyDown(), isAlt);
        // The later games tell of the letter on its own, whatever its key has done. Both together are how Windows says AltGr.
        if ((!isControl || isAlt) && ChatAllowedCharacters.isAllowedCharacter(letter)) {
            overlay.typed(letter);
        }
    }
}
