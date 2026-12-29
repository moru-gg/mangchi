package gg.moru.mangchi.ui.game;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Window;
import gg.moru.mangchi.ui.Canvas;
import gg.moru.mangchi.ui.Door;
import gg.moru.mangchi.ui.Overlay;
import gg.moru.mangchi.ui.Pixels;
import gg.moru.mangchi.ui.View;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.PreeditEvent;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import org.joml.Matrix3x2fStack;

/** The game from 26.1 on: a frame is put together first, and drawn when all of it is there. */
public class GameScreen extends Screen implements Canvas, View {
    final Overlay overlay;
    final Minecraft game = Minecraft.getInstance();
    private final Window window = game.getWindow();
    private final NativeImage picture = new NativeImage(SHEET, SHEET, true);
    private final DynamicTexture texture = new DynamicTexture(() -> "mangchi", picture);
    /** Where the player goes back to; null for the world. */
    private Screen before;
    /** The same if it is still there to be seen. */
    private Screen behind;
    private GuiGraphicsExtractor graphics;

    public GameScreen(Overlay overlay) {
        super(Component.empty());
        this.overlay = overlay;
    }

    @Override
    public void open() {
        if (GameNow.isLoading(game)) {
            // The game shows only that.
            end();
            return;
        }
        Screen now = GameNow.screen(game);
        if (now instanceof Door) {
            // From a list of mods, which has put its pictures away.
            before = (Screen) ((Door) now).before();
        } else {
            boolean isMenu = now instanceof TitleScreen || now instanceof PauseScreen;
            if (now != null && !isMenu) {
                // The server has to know that a chest is closed.
                now.onClose();
            }
            behind = isMenu ? now : null;
            before = behind;
        }
        GameNow.show(game, this);
        // Without this the game turns off what Korean and Chinese are written with.
        game.onTextInputFocusChange(this, true);
    }

    /** What is behind has its own, and the game blurs only once in a frame. */
    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partial) {
        if (before != null && !fits()) {
            super.extractBackground(graphics, mouseX, mouseY, partial);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partial) {
        try {
            if (fits()) {
                behind(() -> behind.extractRenderStateWithTooltipAndSubtitles(graphics, -1, -1, partial));
            }
        } catch (RuntimeException | LinkageError problem) {
            overlay.failed(problem);
        }
        draw(graphics);
    }

    @Override
    public void draw(Object graphics) {
        this.graphics = (GuiGraphicsExtractor) graphics;
        this.graphics.nextStratum();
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
        if (GameNow.isLoading(game)) {
            return Place.ELSEWHERE;
        }
        Screen now = GameNow.screen(game);
        if (now == null) {
            // With F1 a player has everything taken away that is not the world.
            return game.level == null || GameNow.isBare(game) ? Place.ELSEWHERE : Place.WORLD;
        }
        // Without a menu the game is only paused, to be looked at.
        return now instanceof PauseScreen && !now.children().isEmpty() ? Place.PAUSE : Place.ELSEWHERE;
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
        return window.getGuiScale();
    }

    @Override
    public void refresh(int[] colors, int left, int top, int right, int bottom) {
        for (int y = top; y < bottom; y++) {
            for (int x = left; x < right; x++) {
                picture.setPixel(x, y, colors[y * SHEET + x]);
            }
        }
        texture.upload();
    }

    @Override
    public void paint(float[] places, int[] colors, int count) {
        add(places, Arrays.copyOf(colors, count));
    }

    @Override
    public void shade(float[] places, int color, int count) {
        int[] colors = new int[count];
        Arrays.fill(colors, color);
        add(places, colors);
    }

    /** The painter goes on with its lists at once, and these are read when the frame is drawn. */
    private void add(float[] places, int[] colors) {
        GameNow.frame(game).addGuiElement(
                new GamePaint(texture, Arrays.copyOf(places, 8 * colors.length), colors, 1 / gameScale()));
    }

    @Override
    public float gameTextWidth(String line) {
        return game.font.width(line);
    }

    @Override
    public void gameText(
            String line, float x, float y, float scale, int color, int left, int top, int right, int bottom) {
        float pixel = 1 / gameScale();
        // The game cuts only between its own pixels.
        int fromX = (int) Math.ceil(left * pixel);
        int fromY = (int) Math.ceil(top * pixel);
        graphics.enableScissor(
                fromX, fromY, Math.max(fromX, (int) (right * pixel)), Math.max(fromY, (int) (bottom * pixel)));
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x * pixel, y * pixel);
        pose.scale(scale * pixel, scale * pixel);
        graphics.text(game.font, line, 0, 0, color, false);
        pose.popMatrix();
        graphics.disableScissor();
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
            return new Pixels(image.getWidth(), image.getHeight(), image.getPixels());
        }
    }

    @Override
    public void close() {
        GameNow.show(game, before);
    }

    @Override
    public void chooseLanguage() {
        GameNow.show(game, new LanguageSelectScreen(before, game.options, game.getLanguageManager()));
    }

    /** 배율이나 창 크기가 다른 화면은 제외. 닫으면 게임이 다시 배치함 */
    private boolean fits() {
        return behind != null && behind.width == width && behind.height == height;
    }

    /**
     * Does something with the screen behind this one, which is the game's for that long: FancyMenu looks up the
     * places of what it draws by the screen the game says it is in.
     */
    private void behind(Runnable action) {
        if (behind == null) {
            return;
        }
        GameNow.pretend(game, behind);
        GameNow.drawsBehind = true;
        try {
            action.run();
        } finally {
            GameNow.drawsBehind = false;
            GameNow.pretend(game, this);
        }
    }

    @Override
    public void removed() {
        game.onTextInputFocusChange(this, false);
        end();
    }

    @Override
    public void end() {
        overlay.closed();
        // The frame that is being put together may have something of it, and is drawn after this.
        game.schedule(texture::close);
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
    public boolean mouseClicked(MouseButtonEvent event, boolean isSecond) {
        overlay.pressed((float) event.x() * gameScale(), (float) event.y() * gameScale(), GameNow.button(event));
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        overlay.released((float) event.x() * gameScale(), (float) event.y() * gameScale(), GameNow.button(event));
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double across, double lines) {
        overlay.scrolled((float) x * gameScale(), (float) y * gameScale(), (float) lines);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        return overlay.key(GameNow.key(event), event.hasControlDownWithQuirk(), event.hasShiftDown(), event.hasAltDown());
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        overlay.typed(event.codepoint());
        return true;
    }

    /** The game shows what an input method is at only in fields of its own. */
    @Override
    public boolean preeditUpdated(PreeditEvent event) {
        overlay.composing(event == null ? "" : event.fullText());
        return true;
    }

    @Override
    public void writing(float left, float top, float right, float bottom) {
        float pixel = 1 / gameScale();
        game.textInputManager().setTextInputArea(
                (int) (left * pixel), (int) (top * pixel), (int) Math.ceil(right * pixel), (int) Math.ceil(bottom * pixel));
    }
}
