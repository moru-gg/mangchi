package gg.moru.mangchi.ui.game;

import java.util.function.DoubleConsumer;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWCursorPosCallback;
import org.lwjgl.glfw.GLFWScrollCallback;

/**
 * The mouse while ours lies over a screen of the game. That hears nothing of the wheel, and not of where the mouse is as long
 * as it is held. Until 26.3 it is GLFW that tells. Places are as it counts, with fewer of them than pixels on some computers.
 */
class Cursor {
    private final long window;
    private final GLFWCursorPosCallback moves;
    private final GLFWScrollCallback turns;
    /** Those of the game. */
    private final GLFWCursorPosCallback gameMoves;
    private final GLFWScrollCallback gameTurns;
    private double x;
    private double y;
    /** Where the game had it as it drew its screen last. */
    private double drawnX;
    private double drawnY;
    private boolean isHeld;

    /** @param wheel gets how far that is turned; up is more than 0 */
    Cursor(long window, double x, double y, DoubleConsumer wheel) {
        this.window = window;
        this.x = x;
        this.y = y;
        drawn();
        moves = GLFWCursorPosCallback.create(this::move);
        turns = GLFWScrollCallback.create((where, across, lines) -> wheel.accept(lines));
        gameMoves = GLFW.glfwSetCursorPosCallback(window, moves);
        gameTurns = GLFW.glfwSetScrollCallback(window, turns);
    }

    double x() {
        return x;
    }

    double y() {
        return y;
    }

    private void move(long where, double x, double y) {
        this.x = x;
        this.y = y;
        if (!isHeld) {
            gameMoves.invoke(where, x, y);
        }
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
            gameMoves.invoke(window, isHeld ? drawnX : x, isHeld ? drawnY : y);
        }
    }

    void giveBack() {
        GLFW.glfwSetCursorPosCallback(window, gameMoves);
        GLFW.glfwSetScrollCallback(window, gameTurns);
        hold(false);
    }

    /** Not before what GLFW has called is through. */
    void free() {
        moves.free();
        turns.free();
    }
}
