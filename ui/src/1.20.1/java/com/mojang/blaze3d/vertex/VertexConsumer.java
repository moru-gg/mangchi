package com.mojang.blaze3d.vertex;

import org.joml.Matrix4f;

public interface VertexConsumer {
    VertexConsumer vertex(Matrix4f pose, float x, float y, float z);

    VertexConsumer uv(float u, float v);

    VertexConsumer color(int argb);

    void endVertex();
}
