package com.mojang.math;

public class Vector4f {
    public native float x();

    public native float y();

    public native float z();

    public native float w();

    public native void set(float x, float y, float z, float w);

    public native void transform(Matrix4f by);
}
