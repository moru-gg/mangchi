package org.lwjgl.glfw;

public abstract class GLFWScrollCallback extends org.lwjgl.system.Callback implements GLFWScrollCallbackI {
    public static native GLFWScrollCallback create(GLFWScrollCallbackI callback);
}
