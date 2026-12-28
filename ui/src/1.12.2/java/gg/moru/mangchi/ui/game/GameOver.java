package gg.moru.mangchi.ui.game;

import gg.moru.mangchi.ui.Over;
import gg.moru.mangchi.ui.Overlay;
import gg.moru.mangchi.ui.Spot;
import java.util.Collections;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/** Ours over a screen of the game. Whatever could go wrong with that is in classes that nobody needs before. */
public final class GameOver extends GameScreen implements Over {
    private Below below;
    private List<Spot> spots = Collections.emptyList();
    private boolean isEnded;
    /** Whether a key that stays down is said again and again to the screen below. */
    private boolean isRepeating;

    public GameOver(Overlay overlay) {
        super(overlay);
    }

    @Override
    public void openOver(UnaryOperator<String> shown) {
        // Another of these is the game's screen only for the world.
        GuiScreen screen = game.currentScreen instanceof GameOver ? null : game.currentScreen;
        if (screen == null) {
            // From here on the player stands still, and his mouse is free.
            game.displayGuiScreen(this);
        }
        below = new Below(game, screen, shown, lines -> overlay.scrolled(mouseX(), mouseY(), (float) lines));
        isRepeating = Keyboard.areRepeatEventsEnabled();
        Keyboard.enableRepeatEvents(true);
    }

    @Override
    public void drawing() {
        below.drawing();
    }

    @Override
    public void tip(boolean isBeginning) {
        below.tip(isBeginning);
    }

    /** As the screen of the game, which it is for the world, it has nothing to draw: all else of the frame has to be there first. */
    @Override
    public void draw(Object graphics) {}

    @Override
    public void drawn(Object graphics) {
        spots = below.drawn();
        if (!below.isUnder(this)) {
            end();
            return;
        }
        if (below.problem() != null) {
            overlay.failed(below.problem());
        }
        super.draw(graphics);
    }

    @Override
    float mouseX() {
        return below.input().x();
    }

    @Override
    float mouseY() {
        return fromAbove(below.input().y());
    }

    @Override
    public void mouse(int button, boolean isDown) {
        // The game comes for it only with the next tick, and the mouse has gone on since.
        float x = Mouse.getEventX();
        float y = fromAbove(Mouse.getEventY());
        if (isDown) {
            overlay.pressed(x, y, button);
        } else {
            overlay.released(x, y, button);
        }
    }

    @Override
    public List<Spot> spots() {
        return spots;
    }

    @Override
    public void hold(boolean isHeld) {
        below.input().hold(isHeld);
    }

    @Override
    public void close() {
        if (below.isWorld()) {
            super.close();
        } else {
            end();
        }
    }

    @Override
    public void end() {
        if (isEnded) {
            return;
        }
        isEnded = true;
        if (below != null) {
            below.end();
            Keyboard.enableRepeatEvents(isRepeating);
        }
        super.end();
    }
}
