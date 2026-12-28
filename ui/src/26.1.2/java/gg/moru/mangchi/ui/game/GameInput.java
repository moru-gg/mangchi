package gg.moru.mangchi.ui.game;

import com.mojang.blaze3d.platform.TextInputManager;
import java.lang.reflect.Field;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.PreeditEvent;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWPreeditCallback;

/** The mouse, and what an input method is at. While ours lies over a screen of the game that is not for the one below. */
final class GameInput extends Cursor {
    private final long window;
    private final GLFWPreeditCallback writes;
    /** The game's. */
    private final GLFWPreeditCallback gameWrites;
    private final TextInputManager writing;
    /** Whether somebody was writing below, and goes on with that. */
    private final boolean wasWriting;

    /** @param composing gets what is being written, and nothing when that is done */
    GameInput(Minecraft game, DoubleConsumer wheel, Consumer<String> composing) {
        super(game.getWindow().handle(), game.mouseHandler.xpos(), game.mouseHandler.ypos(), wheel);
        window = game.getWindow().handle();
        writes = GLFWPreeditCallback.create((where, count, text, blocks, sizes, focused, caret) -> {
            PreeditEvent event = PreeditEvent.createFromCallback(count, text, blocks, sizes, focused, caret);
            composing.accept(event == null ? "" : event.fullText());
        });
        gameWrites = GLFW.glfwSetPreeditCallback(window, writes);
        writing = game.textInputManager();
        try {
            Field isWriting = TextInputManager.class.getDeclaredField("textInputEnabled");
            isWriting.setAccessible(true);
            wasWriting = isWriting.getBoolean(writing);
        } catch (ReflectiveOperationException moved) {
            throw new IllegalStateException(moved);
        }
        // Without this the game turns off what Korean and Chinese are written with.
        writing.startTextInput();
    }

    @Override
    void giveBack() {
        super.giveBack();
        GLFW.glfwSetPreeditCallback(window, gameWrites);
        if (!wasWriting) {
            writing.stopTextInput();
        }
    }

    @Override
    void free() {
        super.free();
        writes.free();
    }
}
