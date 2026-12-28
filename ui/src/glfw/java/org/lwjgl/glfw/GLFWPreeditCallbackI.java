package org.lwjgl.glfw;

public interface GLFWPreeditCallbackI {
    void invoke(long window, int count, long text, int blocks, long sizes, int focused, int caret);
}
