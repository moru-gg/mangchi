package com.mojang.blaze3d.vertex;

import org.joml.Matrix4f;

public interface VertexConsumer {
    VertexConsumer addVertex(Matrix4f pose, float x, float y, float z);

    VertexConsumer setUv(float u, float v);

    VertexConsumer setColor(int argb);
}
