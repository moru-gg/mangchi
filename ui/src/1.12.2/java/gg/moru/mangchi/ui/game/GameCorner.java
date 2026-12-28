package gg.moru.mangchi.ui.game;

import gg.moru.mangchi.ui.Corner;
import gg.moru.mangchi.ui.CornerButton;
import gg.moru.mangchi.ui.Hammer;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.input.Mouse;

/** One of the game's own buttons, so that it looks like the others of a modpack, with a hammer on it. */
public final class GameCorner implements CornerButton {
    private static final int WHITE = 0xFFFFFFFF;
    private static final int SHADOW = 0xFF3F3F3F;
    /** The dot: its edge, its middle, and between them where it is round. */
    private static final int EDGE = 0xFF141311;
    private static final int SAGE = 0xFFA6C875;
    private static final int ROUND = 0xFF697B4B;
    /** Nothing that a screen draws comes as near. */
    private static final int NEAR = 400;

    private final Runnable open;
    private final Supplier<String> label;
    private final BooleanSupplier hasNews;
    private final Minecraft game = Minecraft.getMinecraft();
    private final Corner corner = new Corner();
    private final GuiButton button = new GuiButton(0, 0, 0, 20, 20, "");
    /** The screen it was drawn on in the last frame. */
    private GuiScreen on;

    /** @param hasNews whether there is something for the player to take, which a dot says */
    public GameCorner(Runnable open, Supplier<String> label, BooleanSupplier hasNews) {
        this.open = open;
        this.label = label;
        this.hasNews = hasNews;
    }

    @Override
    public void draw(Object drawn, Object title, int mouseX, int mouseY, float partial) {
        if (!(drawn == title || drawn instanceof GuiMainMenu || drawn instanceof GuiIngameMenu)) {
            return;
        }
        GuiScreen screen = (GuiScreen) drawn;
        on = null;
        String label = this.label.get();
        int width = 28 + game.fontRenderer.getStringWidth(label);
        long now = System.nanoTime() / 1_000_000;
        if (corner.begin(screen, screen.width, screen.height, width, now)) {
            look(screen);
        }
        if (corner.looks(now, !(screen instanceof GuiIngameMenu), false)) {
            int scale = new ScaledResolution(game).getScaleFactor();
            corner.look((x, y, across, down) -> Frame.at(x, y, across, down, scale, game.displayHeight));
        }
        if (!corner.isFree()) {
            return;
        }
        on = screen;
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, 0, NEAR);
        GlStateManager.disableLighting();
        GlStateManager.enableTexture2D();
        button.x = corner.getX();
        button.y = corner.getY();
        button.width = corner.isWide() ? width : 20;
        button.drawButton(game, mouseX, mouseY, partial);
        int x = corner.getX() + (corner.isWide() ? 6 : 4);
        int y = corner.getY() + 4;
        hammer(x + 1, y + 1, SHADOW);
        hammer(x, y, WHITE);
        if (corner.isWide()) {
            game.fontRenderer.drawString(label, x + 16, corner.getY() + 6, WHITE, true);
        }
        if (hasNews.getAsBoolean()) {
            dot(corner.getX() + button.width - 5, corner.getY() - 2);
        }
        GlStateManager.popMatrix();
        if (!corner.isWide() && button.mousePressed(game, mouseX, mouseY)) {
            screen.drawHoveringText(label, mouseX, mouseY);
        }
    }

    private void look(GuiScreen screen) {
        for (GuiButton other : screen.buttonList) {
            if (other.visible) {
                corner.take(other.x, other.y, other.width, other.height);
            }
        }
        corner.takeNotices(game.getToastGui());
        corner.find();
    }

    private static void dot(int x, int y) {
        Gui.drawRect(x + 1, y, x + 6, y + 7, EDGE);
        Gui.drawRect(x, y + 1, x + 7, y + 6, EDGE);
        Gui.drawRect(x + 1, y + 1, x + 6, y + 6, ROUND);
        Gui.drawRect(x + 2, y + 1, x + 5, y + 6, SAGE);
        Gui.drawRect(x + 1, y + 2, x + 6, y + 5, SAGE);
    }

    private static void hammer(int x, int y, int color) {
        int[] lines = Hammer.LINES;
        for (int i = 0; i < lines.length; i += 4) {
            Gui.drawRect(x + lines[i], y + lines[i + 1], x + lines[i + 2], y + lines[i + 3], color);
        }
    }

    @Override
    public boolean press() {
        if (on == null || game.currentScreen != on) {
            return false;
        }
        int scale = new ScaledResolution(game).getScaleFactor();
        int x = Mouse.getEventX() / scale;
        int y = (game.displayHeight - 1 - Mouse.getEventY()) / scale;
        if (!button.mousePressed(game, x, y)) {
            return false;
        }
        button.playPressSound(game.getSoundHandler());
        open.run();
        return true;
    }
}
