package org.joml;

public class Matrix3x2fStack extends Matrix3x2f {
    public native Matrix3x2fStack pushMatrix();

    public native Matrix3x2fStack popMatrix();
}
