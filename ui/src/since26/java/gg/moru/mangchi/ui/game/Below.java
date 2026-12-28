package gg.moru.mangchi.ui.game;

import gg.moru.mangchi.ui.Spot;
import gg.moru.mangchi.ui.Spots;
import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.UnaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Vector2f;

/**
 * The game's screen below ours, from which nobody takes anything: the game puts it together, lets it live and closes it as ever.
 * Until a frame is drawn it has every line in it, and there we read them.
 */
final class Below {
    /** How high a line is. */
    private static final int LINE = 9;
    /** In the place of the number of a tooltip: what is written over the world was there before the screen. */
    private static final int WORLD = -1;

    private final Minecraft game;
    /** Null for the world. */
    private final Screen screen;
    private final Spots spots;
    private final GameInput input;
    /** In which tooltip each line of this frame is. It doesn't say that itself. */
    private final Map<GuiTextRenderState, Integer> lines = new IdentityHashMap<>();
    private final Field font = of("font");
    private final Field text = of("text");
    private final Field x = of("x");
    private final Field y = of("y");
    private final Vector2f corner = new Vector2f();
    private boolean isDrawing;

    /** @param screen null for the world */
    Below(Minecraft game, Screen screen, UnaryOperator<String> shown, DoubleConsumer wheel, Consumer<String> composing) {
        this.game = game;
        this.screen = screen;
        spots = new Spots(shown);
        input = new GameInput(game, wheel, composing);
    }

    private static Field of(String name) {
        try {
            Field field = GuiTextRenderState.class.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException changed) {
            throw new IllegalStateException(changed);
        }
    }

    boolean isWorld() {
        return screen == null;
    }

    /** Whether the game still shows it, and not another one or none. @param ours what the game shows for the world */
    boolean isUnder(Screen ours) {
        return GameNow.screen(game) == (screen == null ? ours : screen);
    }

    GameInput input() {
        return input;
    }

    Throwable problem() {
        return spots.problem();
    }

    /** The game begins with a screen. That may be one of several which lie over each other. */
    void drawing() {
        if (isDrawing || screen == null || GameNow.screen(game) != screen || spots.problem() != null) {
            return;
        }
        isDrawing = true;
        input.drawn();
        spots.begin(game.getWindow().getWidth(), game.getWindow().getHeight());
        take(WORLD);
    }

    void tip(boolean isBeginning) {
        if (isDrawing) {
            int last = spots.tooltip();
            spots.tip(isBeginning);
            if (spots.tooltip() != last) {
                take(last);
            }
        }
    }

    /** What has come since the last time is all in this one. */
    private void take(int tooltip) {
        GameNow.frame(game).forEachText(line -> lines.putIfAbsent(line, tooltip));
    }

    /** All of the frame is there. @return what is written in it */
    List<Spot> drawn() {
        if (isDrawing) {
            isDrawing = false;
            try {
                take(spots.tooltip());
                GameNow.frame(game).forEachText(this::see);
            } catch (RuntimeException | LinkageError problem) {
                spots.failed(problem);
            }
            lines.clear();
        }
        return spots.end();
    }

    void end() {
        input.giveBack();
        game.schedule(input::free);
    }

    private void see(GuiTextRenderState line) {
        int tooltip = lines.get(line);
        if (tooltip == WORLD) {
            return;
        }
        try {
            FormattedCharSequence text = (FormattedCharSequence) this.text.get(line);
            int x = this.x.getInt(line);
            int y = this.y.getInt(line);
            int width = ((Font) font.get(line)).width(text);
            int scale = game.getWindow().getGuiScale();
            float fromX = Float.MAX_VALUE;
            float fromY = Float.MAX_VALUE;
            float toX = -Float.MAX_VALUE;
            float toY = -Float.MAX_VALUE;
            for (int i = 0; i < 4; i++) {
                line.pose.transformPosition((i & 1) == 0 ? x : x + width, (i & 2) == 0 ? y : y + LINE, corner);
                fromX = Math.min(fromX, corner.x * scale);
                fromY = Math.min(fromY, corner.y * scale);
                toX = Math.max(toX, corner.x * scale);
                toY = Math.max(toY, corner.y * scale);
            }
            ScreenRectangle cut = line.scissor;
            spots.add(GameLine.of(text), fromX, fromY, toX, toY, cut == null ? null
                    : new float[] {cut.left() * scale, cut.top() * scale, cut.right() * scale, cut.bottom() * scale}, tooltip);
        } catch (IllegalAccessException changed) {
            throw new IllegalStateException(changed);
        }
    }
}
