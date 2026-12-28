package net.minecraft.client.gui;

import net.minecraft.util.FormattedCharSequence;

public class Font {
    public native int width(String line);

    public native int width(FormattedCharSequence line);
}
