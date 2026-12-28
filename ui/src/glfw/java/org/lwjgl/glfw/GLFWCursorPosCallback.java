package org.lwjgl.glfw;

public abstract class GLFWCursorPosCallback extends org.lwjgl.system.Callback implements GLFWCursorPosCallbackI {
    public static native GLFWCursorPosCallback create(GLFWCursorPosCallbackI callback);
}
