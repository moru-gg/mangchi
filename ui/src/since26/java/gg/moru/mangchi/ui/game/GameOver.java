package gg.moru.mangchi.ui.game;

import gg.moru.mangchi.ui.Over;
import gg.moru.mangchi.ui.Overlay;
import gg.moru.mangchi.ui.Spot;
import java.util.Collections;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.client.gui.screens.Screen;

/** Ours over a screen of the game. Whatever could go wrong with that is in classes that nobody needs before. */
public final class GameOver extends GameScreen implements Over {
    private Below below;
    private List<Spot> spots = Collections.emptyList();
    private boolean isEnded;

    public GameOver(Overlay overlay) {
        super(overlay);
    }

    @Override
    public void openOver(UnaryOperator<String> shown) {
        if (GameNow.isLoading(game)) {
            // The game shows only that.
            end();
            return;
        }
        // Another of these is the game's screen only for the world.
        Screen now = GameNow.screen(game);
        Screen screen = now instanceof GameOver ? null : now;
        if (screen == null) {
            // From here on the player stands still, and his mouse is free.
            GameNow.show(game, this);
        }
        below = new Below(game, screen, shown, lines -> overlay.scrolled(mouseX(), mouseY(), (float) lines), overlay::composing);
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
        if (!GameNow.isLoading(game)) {
            super.draw(graphics);
        }
    }

    @Override
    float mouseX() {
        return pixels(below.input().x());
    }

    @Override
    float mouseY() {
        return pixels(below.input().y());
    }

    @Override
    public void mouse(int button, boolean isDown) {
        if (isDown) {
            overlay.pressed(mouseX(), mouseY(), GameNow.button(button));
        } else {
            overlay.released(mouseX(), mouseY(), GameNow.button(button));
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
        }
        super.end();
    }
}
