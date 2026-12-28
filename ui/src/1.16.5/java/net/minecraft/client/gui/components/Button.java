package net.minecraft.client.gui.components;

import net.minecraft.network.chat.Component;

public class Button extends AbstractWidget {
    public Button(int x, int y, int width, int height, Component label, OnPress press) {}

    public interface OnPress {
        void onPress(Button button);
    }
}
