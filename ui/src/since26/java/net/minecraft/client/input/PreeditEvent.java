package net.minecraft.client.input;

public final class PreeditEvent {
    private PreeditEvent() {}

    /** Until 26.2, by what GLFW says. */
    public static native PreeditEvent createFromCallback(int count, long text, int blocks, long sizes, int focused, int caret);

    public native String fullText();
}
