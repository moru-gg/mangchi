package com.mojang.blaze3d.vertex;

import org.joml.Matrix4f;

public class PoseStack {
    public native void pushPose();

    public native void popPose();

    public native void translate(float x, float y, float z);

    public native void scale(float x, float y, float z);

    public native Pose last();

    public static final class Pose {
        public native Matrix4f pose();
    }
}
