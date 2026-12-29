package gg.moru.mangchi.ui.game;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.state.gui.GuiRenderState;

/** What each version since 26.1 has somewhere else. */
final class GameNow {
    /** The button of the mouse. */
    static final int LEFT = 0;
    /** 지금 그리는 화면이 망치 화면 뒤에 있는지 */
    static boolean drawsBehind;

    private GameNow() {}

    static Screen screen(Minecraft game) {
        return game.screen;
    }

    static void show(Minecraft game, Screen screen) {
        game.setScreen(screen);
    }

    /** The game takes it for the open one, and does nothing of what it does when one opens. */
    static void pretend(Minecraft game, Screen screen) {
        game.screen = screen;
    }

    static boolean isLoading(Minecraft game) {
        return game.getOverlay() != null;
    }

    /** Whether F1 has taken away what lies over the world. */
    static boolean isBare(Minecraft game) {
        return game.options.hideGui;
    }

    static Object notices(Minecraft game) {
        return game.getToastManager();
    }

    /** What it draws into, before that comes into the window. */
    static RenderTarget window(Minecraft game) {
        return game.getMainRenderTarget();
    }

    static GuiRenderState frame(Minecraft game) {
        return game.gameRenderer.getGameRenderState().guiRenderState;
    }

    static int key(KeyEvent event) {
        return event.key();
    }

    static int button(MouseButtonEvent event) {
        return event.button();
    }

    /** @param place among those of the system, from zero */
    static int button(int place) {
        return place;
    }
}
