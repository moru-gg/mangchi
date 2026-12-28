package gg.moru.mangchi.ui.game;

import com.mojang.blaze3d.platform.Window;
import gg.moru.mangchi.ui.Corner;
import gg.moru.mangchi.ui.CornerButton;
import gg.moru.mangchi.ui.Hammer;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;

/** One of the game's own buttons, so that it looks like the others of a modpack, with a hammer on it. */
public final class GameCorner implements CornerButton, Button.OnPress {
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
    private final Minecraft game = Minecraft.getInstance();
    private final Corner corner = new Corner();
    private final Button button = Button.builder(Component.empty(), this).bounds(0, 0, 20, 20).build();
    /** The screen it was drawn on in the last frame. */
    private Screen on;

    /** @param hasNews whether there is something for the player to take, which a dot says */
    public GameCorner(Runnable open, Supplier<String> label, BooleanSupplier hasNews) {
        this.open = open;
        this.label = label;
        this.hasNews = hasNews;
    }

    @Override
    public void draw(Object drawn, Object with, int mouseX, int mouseY, float partial) {
        if (!(drawn instanceof TitleScreen || drawn instanceof PauseScreen)) {
            return;
        }
        Screen screen = (Screen) drawn;
        on = null;
        String label = this.label.get();
        int width = 28 + game.font.width(label);
        long now = System.nanoTime() / 1_000_000;
        if (corner.begin(screen, screen.width, screen.height, width, now)) {
            look(screen);
        }
        if (corner.looks(now, screen instanceof TitleScreen, false)) {
            Window window = game.getWindow();
            corner.look((x, y, across, down) -> Frame.at(x, y, across, down, (int) window.getGuiScale(), window.getHeight()));
        }
        // Without a menu the game is only paused, to be looked at.
        if (screen.children().isEmpty() || !corner.isFree()) {
            return;
        }
        on = screen;
        GuiGraphics graphics = (GuiGraphics) with;
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, NEAR);
        button.setX(corner.getX());
        button.setY(corner.getY());
        button.setWidth(corner.isWide() ? width : 20);
        button.render(graphics, mouseX, mouseY, partial);
        int x = corner.getX() + (corner.isWide() ? 6 : 4);
        int y = corner.getY() + 4;
        // At once, and not each of them on its own.
        graphics.drawManaged(() -> {
            hammer(graphics, x + 1, y + 1, SHADOW);
            hammer(graphics, x, y, WHITE);
            if (corner.isWide()) {
                graphics.drawString(game.font, label, x + 16, corner.getY() + 6, WHITE, true);
            }
            if (hasNews.getAsBoolean()) {
                dot(graphics, corner.getX() + button.getWidth() - 5, corner.getY() - 2);
            }
        });
        graphics.pose().popPose();
        if (!corner.isWide() && button.isMouseOver(mouseX, mouseY)) {
            graphics.renderTooltip(game.font, Component.literal(label), mouseX, mouseY);
        }
    }

    private void look(Screen screen) {
        for (Object child : screen.children()) {
            if (!(child instanceof AbstractWidget)) {
                corner.take(child);
                continue;
            }
            AbstractWidget widget = (AbstractWidget) child;
            if (widget.visible) {
                corner.take(widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight());
            }
        }
        corner.takeNotices(game.getToasts());
        corner.find();
    }

    private static void dot(GuiGraphics graphics, int x, int y) {
        graphics.fill(x + 1, y, x + 6, y + 7, EDGE);
        graphics.fill(x, y + 1, x + 7, y + 6, EDGE);
        graphics.fill(x + 1, y + 1, x + 6, y + 6, ROUND);
        graphics.fill(x + 2, y + 1, x + 5, y + 6, SAGE);
        graphics.fill(x + 1, y + 2, x + 6, y + 5, SAGE);
    }

    private static void hammer(GuiGraphics graphics, int x, int y, int color) {
        int[] lines = Hammer.LINES;
        for (int i = 0; i < lines.length; i += 4) {
            graphics.fill(x + lines[i], y + lines[i + 1], x + lines[i + 2], y + lines[i + 3], color);
        }
    }

    @Override
    public boolean press() {
        if (on == null || game.screen != on) {
            return false;
        }
        return button.mouseClicked(
                game.mouseHandler.xpos() / game.getWindow().getScreenWidth() * game.getWindow().getWidth() / game.getWindow().getGuiScale(),
                game.mouseHandler.ypos() / game.getWindow().getScreenHeight() * game.getWindow().getHeight() / game.getWindow().getGuiScale(),
                0);
    }

    @Override
    public void onPress(Button pressed) {
        open.run();
    }
}
