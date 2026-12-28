package com.mojang.blaze3d.platform;

public class TextInputManager {
    public native void setTextInputArea(int left, int top, int right, int bottom);

    /** Until 26.2. */
    public native void startTextInput();

    public native void stopTextInput();

    /** Since 26.3, which knows who it is for. */
    public native void startTextInput(Object writer);

    public native void stopTextInput(Object writer);
}
