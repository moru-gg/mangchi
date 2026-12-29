package gg.moru.mangchi.ui.game;

import com.mojang.blaze3d.pipeline.RenderTarget;
import gg.moru.mangchi.ui.SdlKeys;
import java.lang.reflect.Field;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.state.gui.GuiRenderState;

/** What each version since 26.1 has somewhere else. */
final class GameNow {
    /** The buttons of the mouse, as SDL has them. */
    static final int LEFT = 1;
    private static final int RIGHT = 3;
    /** 지금 그리는 화면이 망치 화면 뒤에 있는지 */
    static boolean drawsBehind;

    private GameNow() {}

    static Screen screen(Minecraft game) {
        return game.gui.screen();
    }

    static void show(Minecraft game, Screen screen) {
        game.gui.setScreen(screen);
    }

    /** The game takes it for the open one, and does nothing of what it does when one opens. */
    static void pretend(Minecraft game, Screen screen) {
        try {
            Field open = Gui.class.getDeclaredField("screen");
            open.setAccessible(true);
            open.set(game.gui, screen);
        } catch (ReflectiveOperationException moved) {
            // What is behind ours is then drawn as a guest of ours, which few mods mind.
        }
    }

    static boolean isLoading(Minecraft game) {
        return game.gui.overlay() != null;
    }

    /** Whether F1 has taken away what lies over the world. */
    static boolean isBare(Minecraft game) {
        return game.gui.hud.isHidden();
    }

    static Object notices(Minecraft game) {
        return game.gui.toastManager();
    }

    /** What it draws into, before that comes into the window. */
    static RenderTarget window(Minecraft game) {
        return game.gameRenderer.mainRenderTarget();
    }

    static GuiRenderState frame(Minecraft game) {
        return game.gameRenderer.gameRenderState().guiRenderState;
    }

    static int key(KeyEvent event) {
        return SdlKeys.toGlfw(event.key());
    }

    static int button(MouseButtonEvent event) {
        return button(event.button() - LEFT);
    }

    /** The second of ours is the right one. @param place among those of the system, from zero */
    static int button(int place) {
        return place == 0 ? 0 : place == RIGHT - LEFT ? 1 : 2;
    }
}
