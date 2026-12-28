package org.lwjgl.glfw;

public class GLFW {
    public static native GLFWCursorPosCallback glfwSetCursorPosCallback(long window, GLFWCursorPosCallbackI callback);

    /** Since 3.4.1, which is the one of 26.1. */
    public static native GLFWPreeditCallback glfwSetPreeditCallback(long window, GLFWPreeditCallbackI callback);

    public static native GLFWScrollCallback glfwSetScrollCallback(long window, GLFWScrollCallbackI callback);
}
