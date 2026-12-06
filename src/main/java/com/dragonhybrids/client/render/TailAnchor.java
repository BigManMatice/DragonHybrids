package com.dragonhybrids.client.render;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

public record TailAnchor(
        Matrix4f pose,
        Matrix3f normal,
        float hostPivotX,
        float hostPivotY,
        float hostPivotZ
) {}