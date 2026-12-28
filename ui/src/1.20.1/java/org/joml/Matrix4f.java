package org.joml;

public class Matrix4f {
    public native Vector3f transformPosition(Vector3f place);

    public native Vector3f transformPosition(float x, float y, float z, Vector3f to);

    public native Vector3f transformProject(Vector3f place);
}
