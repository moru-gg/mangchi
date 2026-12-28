package gg.moru.mangchi.ui.game;

import gg.moru.mangchi.ui.Spot;
import gg.moru.mangchi.ui.Spots;
import gg.moru.mangchi.ui.Swap;
import java.util.List;
import java.util.function.DoubleConsumer;
import java.util.function.UnaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.screens.Screen;

/**
 * The game's screen below ours, from which nobody takes anything: the game draws it, lets it live and closes it as ever. Only
 * while it is drawn there are fonts in it that also write down what they draw.
 */
final class Below {
    /** What is in what else, at most. */
    private static final int DEPTH = 8;
    private static final Swap FONTS = new Swap(Font.class, font -> GameFont.of((Font) font));

    private final Minecraft game;
    /** Null for the world. */
    private final Screen screen;
    private final Spots spots;
    private final Cursor input;
    /** Whether the game tells us when it begins with this screen. It doesn't where a mod draws all of it by itself, as Mekanism does. */
    private boolean isTold;
    private boolean isDrawing;

    /** @param screen null for the world */
    Below(Minecraft game, Screen screen, UnaryOperator<String> shown, DoubleConsumer wheel) {
        this.game = game;
        this.screen = screen;
        spots = new Spots(shown);
        input = new Cursor(game.getWindow().getWindow(), game.mouseHandler.xpos(), game.mouseHandler.ypos(), wheel);
        if (screen != null) {
            ready();
        }
    }

    boolean isWorld() {
        return screen == null;
    }

    /** Whether the game still shows it, and not another one or none. @param ours what the game shows for the world */
    boolean isUnder(Screen ours) {
        return game.screen == (screen == null ? ours : screen);
    }

    Cursor input() {
        return input;
    }

    Throwable problem() {
        return spots.problem();
    }

    /** The game begins to draw a screen. That may be one of several which lie over each other. */
    void drawing() {
        if (!isDrawing && screen != null && game.screen == screen && spots.problem() == null) {
            isTold = true;
            ready();
            begin();
        }
    }

    /** What is written over the world comes before the screen, and in the game's own font. So the first in one of the screen's begins it. */
    private void ready() {
        spots.begin(game.getWindow().getWidth(), game.getWindow().getHeight(), this::begin);
        GameFont.read(spots);
        try {
            all(screen, 0);
            FONTS.inParts(screen, Screen.class);
        } catch (RuntimeException | LinkageError problem) {
            spots.failed(problem);
        }
    }

    private void begin() {
        isDrawing = true;
        input.drawn();
        FONTS.in(game);
    }

    /** Buttons and lists too have the font that they have got as they were made. */
    private static void all(ContainerEventHandler holder, int depth) {
        FONTS.in(holder);
        for (Object child : holder.children()) {
            if (child instanceof ContainerEventHandler && depth < DEPTH) {
                all((ContainerEventHandler) child, depth + 1);
            } else {
                FONTS.in(child);
            }
        }
    }

    void tip(boolean isBeginning) {
        spots.tip(isBeginning);
    }

    /** All of the frame is drawn, and everything has its own font again. @return what was written */
    List<Spot> drawn() {
        back();
        List<Spot> written = spots.end();
        if (screen != null && !isTold && spots.problem() == null) {
            ready();
        }
        return written;
    }

    private void back() {
        isDrawing = false;
        GameFont.read(null);
        FONTS.back();
    }

    void end() {
        back();
        input.giveBack();
        game.tell(input::free);
    }
}
