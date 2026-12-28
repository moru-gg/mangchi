package gg.moru.mangchi.ui.game;

import gg.moru.mangchi.ui.Spot;
import gg.moru.mangchi.ui.Spots;
import gg.moru.mangchi.ui.Swap;
import java.util.List;
import java.util.function.DoubleConsumer;
import java.util.function.UnaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;

/**
 * The game's screen below ours, from which nobody takes anything: the game draws it, lets it live and closes it as ever. Only
 * while it is drawn there are fonts in it that also write down what they draw.
 */
final class Below {
    private static final Swap FONTS = new Swap(FontRenderer.class, font -> GameFont.of((FontRenderer) font));

    private final Minecraft game;
    /** Null for the world. */
    private final GuiScreen screen;
    private final Spots spots;
    private final Cursor input;

    /** @param screen null for the world */
    Below(Minecraft game, GuiScreen screen, UnaryOperator<String> shown, DoubleConsumer wheel) {
        this.game = game;
        this.screen = screen;
        spots = new Spots(shown);
        input = new Cursor(wheel);
    }

    boolean isWorld() {
        return screen == null;
    }

    /** Whether the game still shows it, and not another one or none. @param ours what the game shows for the world */
    boolean isUnder(GuiScreen ours) {
        return game.currentScreen == (screen == null ? ours : screen);
    }

    Cursor input() {
        return input;
    }

    Throwable problem() {
        return spots.problem();
    }

    /** The game begins to draw a screen. */
    void drawing() {
        if (GameFont.isRead() || screen == null || game.currentScreen != screen || spots.problem() != null) {
            return;
        }
        input.drawn();
        spots.begin(game.displayWidth, game.displayHeight);
        GameFont.read(spots);
        try {
            FONTS.in(game);
            FONTS.in(screen);
            // Its buttons, its texts and its fields.
            FONTS.inParts(screen, Gui.class);
        } catch (RuntimeException | LinkageError problem) {
            spots.failed(problem);
        }
    }

    void tip(boolean isBeginning) {
        spots.tip(isBeginning);
    }

    /** All of the frame is drawn, and everything has its own font again. @return what was written */
    List<Spot> drawn() {
        GameFont.read(null);
        FONTS.back();
        return spots.end();
    }

    void end() {
        drawn();
        input.giveBack();
    }
}
