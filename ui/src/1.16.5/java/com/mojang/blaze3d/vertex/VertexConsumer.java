package com.mojang.blaze3d.vertex;

import com.mojang.math.Matrix4f;

public interface VertexConsumer {
    VertexConsumer vertex(Matrix4f pose, float x, float y, float z);

    VertexConsumer uv(float u, float v);

    VertexConsumer color(int red, int green, int blue, int alpha);

    void endVertex();
}
