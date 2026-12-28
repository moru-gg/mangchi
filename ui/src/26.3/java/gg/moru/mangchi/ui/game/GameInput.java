package gg.moru.mangchi.ui.game;

import com.mojang.blaze3d.platform.TextInputManager;
import java.lang.reflect.Field;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDLEvents;
import org.lwjgl.sdl.SDL_Event;
import org.lwjgl.sdl.SDL_EventFilter;

/**
 * The mouse, and what an input method is at. While ours lies over a screen of the game that is not for the one below. SDL asks
 * here about everything that happens, before the game hears of it.
 */
final class GameInput {
    private static final int WRITING = 770;
    private static final int MOVING = 1024;
    private static final int TURNING = 1027;

    private final Minecraft game;
    private final DoubleConsumer wheel;
    private final Consumer<String> composing;
    private final SDL_EventFilter filter;
    private final TextInputManager writing;
    /** The field below that somebody was writing in, and goes on with; null for none. */
    private final Object writer;
    private double x;
    private double y;
    /** Where the game had it as it drew its screen last. */
    private double drawnX;
    private double drawnY;
    private boolean isHeld;

    /**
     * @param wheel gets how far that is turned; up is more than 0
     * @param composing gets what is being written, and nothing when that is done
     */
    GameInput(Minecraft game, DoubleConsumer wheel, Consumer<String> composing) {
        this.game = game;
        this.wheel = wheel;
        this.composing = composing;
        x = game.mouseHandler.xpos();
        y = game.mouseHandler.ypos();
        drawn();
        filter = SDL_EventFilter.create((nothing, event) -> goesOn(SDL_Event.create(event)));
        SDLEvents.SDL_SetEventFilter(filter, 0);
        writing = game.textInputManager();
        try {
            Field owner = TextInputManager.class.getDeclaredField("owner");
            owner.setAccessible(true);
            writer = owner.get(writing);
        } catch (ReflectiveOperationException moved) {
            throw new IllegalStateException(moved);
        }
        // Without this SDL gives nobody any letters.
        writing.startTextInput(this);
    }

    private boolean goesOn(SDL_Event event) {
        switch (event.type()) {
            case WRITING:
                composing.accept(event.edit().textString());
                return false;
            case MOVING:
                x = event.motion().x();
                y = event.motion().y();
                return !isHeld;
            case TURNING:
                wheel.accept(event.wheel().y());
                return false;
            default:
                return true;
        }
    }

    double x() {
        return x;
    }

    double y() {
        return y;
    }

    /** The game draws its screen, with the mouse where that has it. */
    void drawn() {
        if (!isHeld) {
            drawnX = x;
            drawnY = y;
        }
    }

    /** What stays is what one sees. The mouse may have gone on since that was drawn, and goes back there. */
    void hold(boolean isHeld) {
        if (isHeld != this.isHeld) {
            this.isHeld = isHeld;
            game.mouseHandler.onMove(game.getWindow().handle(), isHeld ? drawnX : x, isHeld ? drawnY : y, 0, 0);
        }
    }

    void giveBack() {
        SDLEvents.SDL_SetEventFilter(null, 0);
        hold(false);
        if (writer == null) {
            writing.stopTextInput(this);
        } else {
            writing.startTextInput(writer);
        }
    }

    /** Not before what SDL has asked is through. */
    void free() {
        filter.free();
    }
}
