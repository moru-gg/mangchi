package net.minecraft.client.gui;

import java.util.List;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.util.ResourceLocation;

public class FontRenderer {
    public FontRenderer(GameSettings options, ResourceLocation letters, TextureManager textures, boolean isUnicode) {}

    public native int getStringWidth(String text);

    public native int getCharWidth(char letter);

    public native String trimStringToWidth(String text, int width);

    public native String trimStringToWidth(String text, int width, boolean isFromEnd);

    public native int getWordWrappedHeight(String text, int width);

    public native List<String> listFormattedStringToWidth(String text, int width);

    public native void setUnicodeFlag(boolean isUnicode);

    public native boolean getUnicodeFlag();

    public native void setBidiFlag(boolean isMixed);

    public native boolean getBidiFlag();

    public native int getColorCode(char letter);

    public native int drawString(String text, float x, float y, int color, boolean hasShadow);

    public native void drawSplitString(String text, int x, int y, int width, int color);
}
