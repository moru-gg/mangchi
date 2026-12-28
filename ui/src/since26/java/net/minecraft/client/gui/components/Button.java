package net.minecraft.client.gui.components;

import net.minecraft.network.chat.Component;

public abstract class Button extends AbstractWidget {
    public static native Builder builder(Component label, OnPress press);

    public static class Builder {
        public native Builder bounds(int x, int y, int width, int height);

        public native Button build();
    }

    public interface OnPress {
        void onPress(Button button);
    }
}
