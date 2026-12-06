package com.dragonhybrids.client.render;

import net.magister.liberanimalium.anim.core.rig.Bone;

public record BonePoseSnapshot(
        Bone bone,
        float rotX,
        float rotY,
        float rotZ,
        float scaleX,
        float scaleY,
        float scaleZ
) {}