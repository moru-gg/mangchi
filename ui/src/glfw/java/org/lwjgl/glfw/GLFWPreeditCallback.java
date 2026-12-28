package org.lwjgl.glfw;

public abstract class GLFWPreeditCallback extends org.lwjgl.system.Callback implements GLFWPreeditCallbackI {
    public static native GLFWPreeditCallback create(GLFWPreeditCallbackI callback);
}
