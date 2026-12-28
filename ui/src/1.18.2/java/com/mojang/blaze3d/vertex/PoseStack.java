package com.mojang.blaze3d.vertex;

import com.mojang.math.Matrix4f;

public class PoseStack {
    public native void pushPose();

    public native void popPose();

    public native void translate(double x, double y, double z);

    public native void scale(float x, float y, float z);

    public native Pose last();

    public static final class Pose {
        public native Matrix4f pose();
    }
}
