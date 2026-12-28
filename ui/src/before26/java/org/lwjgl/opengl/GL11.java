package org.lwjgl.opengl;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;

public class GL11 {
    public static final int GL_LINEAR = 9729;
    public static final int GL_ONE = 1;
    public static final int GL_ONE_MINUS_SRC_ALPHA = 771;
    public static final int GL_PACK_ALIGNMENT = 3333;
    public static final int GL_PACK_ROW_LENGTH = 3330;
    public static final int GL_PACK_SKIP_PIXELS = 3332;
    public static final int GL_PACK_SKIP_ROWS = 3331;
    public static final int GL_QUADS = 7;
    public static final int GL_RGBA8 = 32856;
    public static final int GL_SCISSOR_TEST = 3089;
    public static final int GL_SRC_ALPHA = 770;
    public static final int GL_TEXTURE_2D = 3553;
    public static final int GL_TEXTURE_MAG_FILTER = 10240;
    public static final int GL_TEXTURE_MIN_FILTER = 10241;
    public static final int GL_ZERO = 0;

    public static void glEnable(int cap) {}

    public static void glDisable(int cap) {}

    public static void glGetIntegerv(int name, int[] values) {}

    public static void glGetFloatv(int name, float[] values) {}

    /** With LWJGL 2, as the next one. */
    public static void glGetFloat(int name, FloatBuffer values) {}

    public static void glGetInteger(int name, IntBuffer values) {}

    public static boolean glIsEnabled(int name) { return false; }

    public static void glPixelStorei(int name, int value) {}

    public static void glReadPixels(int x, int y, int width, int height, int format, int type, IntBuffer pixels) {}

    public static void glScissor(int x, int y, int width, int height) {}
}
