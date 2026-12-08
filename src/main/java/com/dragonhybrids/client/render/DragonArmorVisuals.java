package com.dragonhybrids.client.render;

import com.dragonhybrids.data.DragonArmorData;
import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.magister.liberanimalium.anim.core.rig.Bone;
import net.magister.liberanimalium.anim.core.rig.RigCube;
import net.magister.liberanimalium.render.RenderContext;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class DragonArmorVisuals {
    public record CapturedBone(Bone bone, Matrix4f pose, Matrix3f normal) {}

    private static final Map<Integer, Map<String, CapturedBone>> FRAME_BONES = new HashMap<>();

    private static final ResourceLocation TEX_IRON = ResourceLocation.withDefaultNamespace("textures/block/iron_block.png");
    private static final ResourceLocation TEX_NETHERITE = ResourceLocation.withDefaultNamespace("textures/block/netherite_block.png");
    private static final ResourceLocation TEX_GOLD = ResourceLocation.withDefaultNamespace("textures/block/gold_block.png");
    private static final ResourceLocation TEX_COPPER = ResourceLocation.withDefaultNamespace("textures/block/oxidized_copper.png");
    private static final ResourceLocation TEX_AMETHYST = ResourceLocation.withDefaultNamespace("textures/block/amethyst_block.png");

    private DragonArmorVisuals() {}

    public static boolean hasVisibleArmor(DragonBase dragon) {
        if (dragon == null) return false;
        DragonArmorData armor = dragon.getData(HybridAttachments.DRAGON_ARMOR);
        return armor != null && !armor.isEmpty();
    }

    public static void clearFrame(int entityId) {
        FRAME_BONES.remove(entityId);
    }

    /**
     * Captures the live PoseStack transformed by FAUNA Engine's SkeletonRenderer for each bone.
     */
    public static void captureBone(DragonBase dragon, Bone bone, PoseStack poseStack) {
        if (dragon == null || bone == null || bone.getName() == null || poseStack == null) return;
        if (!hasVisibleArmor(dragon)) return;

        String lower = bone.getName().toLowerCase(Locale.ROOT);
        if (!isArmorRelevantBone(lower)) return;

        PoseStack.Pose last = poseStack.last();
        FRAME_BONES.computeIfAbsent(dragon.getId(), id -> new HashMap<>())
                .put(lower, new CapturedBone(bone, new Matrix4f(last.pose()), new Matrix3f(last.normal())));
    }

    private static boolean isArmorRelevantBone(String lower) {
        return lower.equals("head0") || lower.equals("left_head0") || lower.equals("right_head0")
                || lower.equals("head") || lower.equals("skull")
                || lower.equals("neck1") || lower.equals("neck2")
                || lower.equals("left_neck1") || lower.equals("right_neck1") || lower.equals("neck")
                || lower.equals("upper_torso") || lower.equals("upper_body")
                || lower.equals("chest") || lower.equals("body") || lower.equals("torso")
                || lower.equals("l_wing_humerus") || lower.equals("r_wing_humerus")
                || lower.equals("left_wing") || lower.equals("right_wing")
                || lower.contains("tail");
    }

    public static void renderArmor(RenderContext<?> context, DragonBase dragon) {
        if (!hasVisibleArmor(dragon)) return;
        Map<String, CapturedBone> captured = FRAME_BONES.get(dragon.getId());
        if (captured == null || captured.isEmpty()) return;

        DragonArmorData armor = dragon.getData(HybridAttachments.DRAGON_ARMOR);
        if (armor == null || armor.isEmpty()) return;

        HybridData hybrid = dragon.getData(HybridAttachments.HYBRID_DATA);
        String bodySpecies = (hybrid != null && hybrid.isHybrid())
                ? DragonArmorData.normalizeSpecies(hybrid.resolvedSpecies())
                : DragonArmorData.normalizeSpecies(dragon.speciesId());

        int light = context.packedLight();
        int overlay = OverlayTexture.NO_OVERLAY;

        if (armor.hasHead()) {
            renderHeadArmor(context, captured, DragonArmorData.normalizeSpecies(armor.headSpecies()), light, overlay);
        }
        if (armor.hasChest()) {
            renderChestArmor(context, captured, bodySpecies, DragonArmorData.normalizeSpecies(armor.chestSpecies()), light, overlay);
        }
        if (armor.hasTail()) {
            renderTailArmor(context, captured, bodySpecies, DragonArmorData.normalizeSpecies(armor.tailSpecies()), light, overlay);
        }
    }

    // =========================================================================
    // FAUNA MODEL-SPACE RIG-CUBE MEASUREMENT (NO PIVOT DOUBLE-SHIFT)
    // =========================================================================

    /**
     * Measures the bone's primary structural RigCube(s) in FAUNA's active bone-pose space
     * (1/16th block units, X-mirrored, with cube-local rotations, WITHOUT subtracting bone pivot
     * because FAUNA's SkeletonRenderer already un-translates -pivot).
     * Filters out thin appendage sub-cubes (< 30% of max cube volume) so ear fins or spikes do not
     * bloat the base armor shell.
     */
    private static float[] measurePrimaryBoneBounds(Bone bone, float clearanceBlocks) {
        if (bone == null) return null;
        List<RigCube> cubes = collectCubes(bone);
        if (cubes.isEmpty()) return null;

        float maxVol = 0.0f;
        for (RigCube c : cubes) {
            float vol = Math.max(0.01f, c.sizeX()) * Math.max(0.01f, c.sizeY()) * Math.max(0.01f, c.sizeZ());
            if (vol > maxVol) maxVol = vol;
        }
        float minKeepVol = maxVol * 0.28f;

        float[] accum = new float[]{
                Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY,
                Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY,
                Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY
        };

        Vector3f corner = new Vector3f();
        Quaternionf rot = new Quaternionf();

        for (RigCube c : cubes) {
            float vol = Math.max(0.01f, c.sizeX()) * Math.max(0.01f, c.sizeY()) * Math.max(0.01f, c.sizeZ());
            if (vol < minKeepVol) continue;

            float inf = c.inflate();
            float ox0 = c.originX() - inf;
            float oy0 = c.originY() - inf;
            float oz0 = c.originZ() - inf;
            float ox1 = c.originX() + c.sizeX() + inf;
            float oy1 = c.originY() + c.sizeY() + inf;
            float oz1 = c.originZ() + c.sizeZ() + inf;

            boolean hasRot = (c.rotX() != 0.0f || c.rotY() != 0.0f || c.rotZ() != 0.0f);
            if (hasRot) {
                rot.identity().rotateZ(c.rotZ()).rotateY(c.rotY()).rotateX(c.rotX());
            }

            for (int ix = 0; ix < 2; ix++) {
                float mx = (ix == 0) ? ox0 : ox1;
                for (int iy = 0; iy < 2; iy++) {
                    float my = (iy == 0) ? oy0 : oy1;
                    for (int iz = 0; iz < 2; iz++) {
                        float mz = (iz == 0) ? oz0 : oz1;
                        corner.set(mx, my, mz);
                        if (hasRot) {
                            corner.sub(c.pivotX(), c.pivotY(), c.pivotZ());
                            rot.transform(corner);
                            corner.add(c.pivotX(), c.pivotY(), c.pivotZ());
                        }
                        float bx = -corner.x / 16.0f;
                        float by =  corner.y / 16.0f;
                        float bz =  corner.z / 16.0f;

                        if (bx < accum[0]) accum[0] = bx;
                        if (bx > accum[1]) accum[1] = bx;
                        if (by < accum[2]) accum[2] = by;
                        if (by > accum[3]) accum[3] = by;
                        if (bz < accum[4]) accum[4] = bz;
                        if (bz > accum[5]) accum[5] = bz;
                    }
                }
            }
        }

        if (accum[0] > accum[1]) return null;

        return new float[]{
                accum[0] - clearanceBlocks, accum[1] + clearanceBlocks,
                accum[2] - clearanceBlocks, accum[3] + clearanceBlocks,
                accum[4] - clearanceBlocks, accum[5] + clearanceBlocks
        };
    }

    private static List<RigCube> collectCubes(Bone bone) {
        List<RigCube> out = new ArrayList<>();
        if (bone.getCubes() != null) {
            out.addAll(bone.getCubes());
        }
        if (out.isEmpty() && bone.getChildBones() != null) {
            for (Bone child : bone.getChildBones()) {
                if (child != null && child.getCubes() != null) {
                    out.addAll(child.getCubes());
                }
            }
        }
        return out;
    }

    private static PoseStack toStack(CapturedBone cb) {
        PoseStack stack = new PoseStack();
        stack.last().pose().set(cb.pose());
        stack.last().normal().set(cb.normal());
        return stack;
    }

    // =========================================================================
    // 1. HEAD ARMOR (CONNECTED TO LIVE FAUNA HEAD BONE(S))
    // =========================================================================
    private static void renderHeadArmor(
            RenderContext<?> context, Map<String, CapturedBone> captured, String style, int light, int overlay
    ) {
        int rgb = DragonArmorData.speciesArmorRgb(style);
        float r = ((rgb >> 16) & 0xFF) / 255.0f;
        float g = ((rgb >> 8) & 0xFF) / 255.0f;
        float b = (rgb & 0xFF) / 255.0f;
        VertexConsumer vc = context.multiBufferSource().getBuffer(RenderType.entityCutoutNoCull(resolveTexture(style)));

        List<CapturedBone> heads = findMatchingCaptured(captured, "head0", "left_head0", "right_head0", "head", "skull");
        for (CapturedBone cb : heads) {
            float[] hb = measurePrimaryBoneBounds(cb.bone(), 0.016f);
            if (hb == null) {
                hb = new float[]{-0.22f, 0.22f, -0.14f, 0.22f, -0.44f, 0.20f};
            }

            float minX = hb[0], maxX = hb[1];
            float minY = hb[2], maxY = hb[3];
            float minZ = hb[4], maxZ = hb[5];
            float w = maxX - minX;
            float h = maxY - minY;
            float d = maxZ - minZ;
            float cx = (minX + maxX) * 0.5f;

            float craniumZ0 = minZ + d * 0.40f;
            float craniumZ1 = maxZ;
            float snoutZ0 = minZ + d * 0.04f;
            float snoutZ1 = minZ + d * 0.46f;
            float crownBaseY = minY + h * 0.62f;
            float crownTopY = maxY + Math.min(0.055f, h * 0.14f);
            float snoutTopY = minY + h * 0.78f;
            float snoutBotY = minY + h * 0.44f;
            float snoutHalfW = w * 0.30f;
            float bevel = Math.min(w, d) * 0.08f;

            PoseStack stack = toStack(cb);
            PoseStack.Pose p = stack.last();

            switch (style) {
                case "nightfury" -> {
                    drawBeveledPlate(p, vc, light, overlay,
                            minX, crownBaseY, craniumZ0,
                            maxX, crownTopY,  craniumZ1,
                            bevel, r, g, b);
                    drawBeveledPlate(p, vc, light, overlay,
                            cx - snoutHalfW, snoutBotY, snoutZ0,
                            cx + snoutHalfW, snoutTopY, snoutZ1,
                            bevel * 0.7f, r * 1.10f, g * 1.10f, b * 1.10f);
                    // Compact swept ear-stabilizer fins
                    float finZ = craniumZ0 + (craniumZ1 - craniumZ0) * 0.50f;
                    drawSlantedBlade(p, vc, light, overlay,
                            minX + w * 0.14f, maxY - h * 0.04f, finZ, Math.min(0.032f, w * 0.07f),
                            minX - w * 0.16f, maxY + Math.min(0.14f, h * 0.34f), maxZ + d * 0.18f, 0.012f,
                            r * 1.18f, g * 1.18f, b * 1.25f);
                    drawSlantedBlade(p, vc, light, overlay,
                            maxX - w * 0.14f, maxY - h * 0.04f, finZ, Math.min(0.032f, w * 0.07f),
                            maxX + w * 0.16f, maxY + Math.min(0.14f, h * 0.34f), maxZ + d * 0.18f, 0.012f,
                            r * 1.18f, g * 1.18f, b * 1.25f);
                }
                case "monstrousnightmare" -> {
                    drawBeveledPlate(p, vc, light, overlay,
                            minX - w * 0.02f, crownBaseY, craniumZ0,
                            maxX + w * 0.02f, crownTopY + 0.015f, craniumZ1,
                            bevel, r, g, b);
                    drawBeveledPlate(p, vc, light, overlay,
                            cx - snoutHalfW * 1.05f, snoutBotY, snoutZ0,
                            cx + snoutHalfW * 1.05f, snoutTopY + 0.01f, snoutZ1,
                            bevel * 0.7f, r * 1.05f, g * 1.05f, b * 1.05f);
                    drawSlantedBlade(p, vc, light, overlay,
                            cx, snoutTopY, snoutZ0 + (snoutZ1 - snoutZ0) * 0.35f, Math.min(0.028f, w * 0.06f),
                            cx, snoutTopY + Math.min(0.11f, h * 0.30f), snoutZ0 - d * 0.05f, 0.010f,
                            Math.min(1.0f, r * 1.28f), Math.min(1.0f, g * 1.18f), b);
                    drawSlantedBlade(p, vc, light, overlay,
                            minX + w * 0.14f, maxY, craniumZ0 + d * 0.22f, Math.min(0.038f, w * 0.08f),
                            minX - w * 0.18f, maxY + Math.min(0.18f, h * 0.48f), maxZ + d * 0.20f, 0.014f,
                            Math.min(1.0f, r * 1.22f), g * 1.12f, b * 1.08f);
                    drawSlantedBlade(p, vc, light, overlay,
                            maxX - w * 0.14f, maxY, craniumZ0 + d * 0.22f, Math.min(0.038f, w * 0.08f),
                            maxX + w * 0.18f, maxY + Math.min(0.18f, h * 0.48f), maxZ + d * 0.20f, 0.014f,
                            Math.min(1.0f, r * 1.22f), g * 1.12f, b * 1.08f);
                }
                case "deadlynadder" -> {
                    drawBeveledPlate(p, vc, light, overlay,
                            minX, crownBaseY, craniumZ0,
                            maxX, crownTopY,  craniumZ1,
                            bevel, r, g, b);
                    drawBeveledPlate(p, vc, light, overlay,
                            cx - snoutHalfW * 0.88f, snoutBotY, snoutZ0,
                            cx + snoutHalfW * 0.88f, snoutTopY, snoutZ1,
                            bevel * 0.65f, r * 1.12f, g * 1.12f, b * 1.12f);
                    float[] angles = {-0.45f, -0.22f, 0.0f, 0.22f, 0.45f};
                    for (float ang : angles) {
                        float rootX = cx + (float) Math.sin(ang) * (w * 0.30f);
                        float tipX = cx + (float) Math.sin(ang) * (w * 0.56f);
                        float tipY = maxY + Math.min(0.17f, (0.20f + (float) Math.cos(ang) * 0.32f) * h);
                        drawSlantedBlade(p, vc, light, overlay,
                                rootX, maxY - h * 0.02f, craniumZ0 + d * 0.32f, Math.min(0.026f, w * 0.055f),
                                tipX,  tipY,             maxZ + d * 0.16f,      0.010f,
                                Math.min(1.0f, r * 1.24f), Math.min(1.0f, g * 1.22f), Math.min(1.0f, b * 1.18f));
                    }
                }
                case "gronckle" -> {
                    drawBeveledPlate(p, vc, light, overlay,
                            minX - w * 0.03f, crownBaseY - h * 0.04f, craniumZ0 - d * 0.03f,
                            maxX + w * 0.03f, crownTopY + 0.02f,      craniumZ1 + d * 0.02f,
                            bevel * 1.2f, r, g, b);
                    drawBeveledPlate(p, vc, light, overlay,
                            cx - snoutHalfW * 1.15f, snoutBotY - h * 0.03f, snoutZ0,
                            cx + snoutHalfW * 1.15f, snoutTopY + 0.015f,    snoutZ1,
                            bevel * 0.9f, r * 0.94f, g * 0.94f, b * 0.94f);
                }
                case "skrill" -> {
                    drawBeveledPlate(p, vc, light, overlay,
                            minX, crownBaseY, craniumZ0,
                            maxX, crownTopY,  craniumZ1,
                            bevel * 0.85f, r, g, b);
                    drawBeveledPlate(p, vc, light, overlay,
                            cx - snoutHalfW * 0.90f, snoutBotY, snoutZ0,
                            cx + snoutHalfW * 0.90f, snoutTopY, snoutZ1,
                            bevel * 0.6f, r * 1.12f, g * 1.12f, b * 1.18f);
                    drawSlantedBlade(p, vc, light, overlay,
                            cx, maxY, craniumZ0 + d * 0.24f, Math.min(0.030f, w * 0.065f),
                            cx, maxY + Math.min(0.19f, h * 0.50f), maxZ + d * 0.12f, 0.010f,
                            Math.min(1.0f, r * 1.30f), Math.min(1.0f, g * 1.26f), Math.min(1.0f, b * 1.32f));
                    drawSlantedBlade(p, vc, light, overlay,
                            minX + w * 0.14f, maxY - h * 0.04f, craniumZ0 + d * 0.30f, Math.min(0.026f, w * 0.06f),
                            minX - w * 0.12f, maxY + Math.min(0.14f, h * 0.38f), maxZ + d * 0.14f, 0.010f,
                            Math.min(1.0f, r * 1.20f), Math.min(1.0f, g * 1.20f), Math.min(1.0f, b * 1.26f));
                    drawSlantedBlade(p, vc, light, overlay,
                            maxX - w * 0.14f, maxY - h * 0.04f, craniumZ0 + d * 0.30f, Math.min(0.026f, w * 0.06f),
                            maxX + w * 0.12f, maxY + Math.min(0.14f, h * 0.38f), maxZ + d * 0.14f, 0.010f,
                            Math.min(1.0f, r * 1.20f), Math.min(1.0f, g * 1.20f), Math.min(1.0f, b * 1.26f));
                }
                default -> {
                    drawBeveledPlate(p, vc, light, overlay,
                            minX, crownBaseY, craniumZ0,
                            maxX, crownTopY,  craniumZ1,
                            bevel, r, g, b);
                    drawBeveledPlate(p, vc, light, overlay,
                            cx - snoutHalfW, snoutBotY, snoutZ0,
                            cx + snoutHalfW, snoutTopY, snoutZ1,
                            bevel * 0.7f, r * 1.08f, g * 1.08f, b * 1.08f);
                }
            }

            // Cheek guards hugging the skull sides
            drawBox(p, vc, light, overlay,
                    minX - Math.min(0.024f, w * 0.05f), minY + h * 0.28f, craniumZ0 + d * 0.06f,
                    minX + 0.008f, crownBaseY + 0.01f, craniumZ1 - d * 0.06f,
                    r * 0.88f, g * 0.88f, b * 0.88f);
            drawBox(p, vc, light, overlay,
                    maxX - 0.008f, minY + h * 0.28f, craniumZ0 + d * 0.06f,
                    maxX + Math.min(0.024f, w * 0.05f), crownBaseY + 0.01f, craniumZ1 - d * 0.06f,
                    r * 0.88f, g * 0.88f, b * 0.88f);
        }
    }

    // =========================================================================
    // 2. CHEST ARMOR (CONNECTED TO LIVE FAUNA NECK, TORSO & WING BONES)
    // =========================================================================
    private static void renderChestArmor(
            RenderContext<?> context, Map<String, CapturedBone> captured, String bodySpecies, String style, int light, int overlay
    ) {
        int rgb = DragonArmorData.speciesArmorRgb(style);
        float r = ((rgb >> 16) & 0xFF) / 255.0f;
        float g = ((rgb >> 8) & 0xFF) / 255.0f;
        float b = (rgb & 0xFF) / 255.0f;
        VertexConsumer vc = context.multiBufferSource().getBuffer(RenderType.entityCutoutNoCull(resolveTexture(style)));

        // A. Neck gorget plates
        List<CapturedBone> necks = findMatchingCaptured(captured, "neck1", "neck2", "left_neck1", "right_neck1", "neck");
        for (CapturedBone cb : necks) {
            float[] nb = measurePrimaryBoneBounds(cb.bone(), 0.014f);
            if (nb == null) continue;
            float nw = nb[1] - nb[0];
            float nh = nb[3] - nb[2];
            float nd = nb[5] - nb[4];
            float nBevel = Math.min(nw, nd) * 0.08f;

            PoseStack stack = toStack(cb);
            PoseStack.Pose p = stack.last();
            drawBeveledPlate(p, vc, light, overlay,
                    nb[0] + nw * 0.06f, nb[2] + nh * 0.68f, nb[4] + nd * 0.10f,
                    nb[1] - nw * 0.06f, nb[3] + Math.min(0.045f, nh * 0.12f), nb[5] - nd * 0.10f,
                    nBevel, r * 0.96f, g * 0.96f, b * 0.96f);
        }

        // B. Torso cuirass
        CapturedBone torsoCb = findFirstCaptured(captured, "upper_torso", "upper_body", "chest", "body", "torso");
        if (torsoCb != null) {
            float[] tb = measurePrimaryBoneBounds(torsoCb.bone(), 0.020f);
            if (tb == null) {
                tb = new float[]{-0.38f, 0.38f, -0.32f, 0.32f, -0.44f, 0.38f};
            }

            float minX = tb[0], maxX = tb[1];
            float minY = tb[2], maxY = tb[3];
            float minZ = tb[4], maxZ = tb[5];
            float w = maxX - minX;
            float h = maxY - minY;
            float d = maxZ - minZ;
            float cx = (minX + maxX) * 0.5f;
            float bevel = Math.min(w, d) * 0.07f;

            PoseStack stack = toStack(torsoCb);
            PoseStack.Pose p = stack.last();

            int plateCount = switch (style) {
                case "gronckle", "hobgobbler" -> 2;
                case "skrill", "deadlynadder", "monstrousnightmare" -> 4;
                default -> 3;
            };
            float spanZ = d * 0.90f;
            float stepZ = spanZ / plateCount;
            float dorsalBotY = minY + h * 0.74f;
            float dorsalTopY = maxY + Math.min(0.055f, h * 0.11f);

            for (int i = 0; i < plateCount; i++) {
                float z0 = minZ + d * 0.05f + i * stepZ;
                float z1 = z0 + stepZ * 0.90f;
                float lift = (plateCount - 1 - i) * Math.min(0.015f, h * 0.025f);

                drawBeveledPlate(p, vc, light, overlay,
                        minX + w * 0.06f, dorsalBotY + lift, z0,
                        maxX - w * 0.06f, dorsalTopY + lift, z1,
                        bevel, r, g, b);

                if (style.equals("monstrousnightmare") || style.equals("skrill")) {
                    drawSlantedBlade(p, vc, light, overlay,
                            cx, dorsalTopY + lift, z0 + stepZ * 0.25f, Math.min(0.032f, w * 0.05f),
                            cx, dorsalTopY + lift + Math.min(0.12f, h * 0.24f), z1 + d * 0.04f, 0.010f,
                            Math.min(1.0f, r * 1.24f), Math.min(1.0f, g * 1.20f), Math.min(1.0f, b * 1.24f));
                } else if (style.equals("deadlynadder") || style.equals("speedstinger")) {
                    drawSlantedBlade(p, vc, light, overlay,
                            cx - w * 0.15f, dorsalTopY + lift, z0 + stepZ * 0.3f, Math.min(0.024f, w * 0.038f),
                            cx - w * 0.22f, dorsalTopY + lift + Math.min(0.09f, h * 0.18f), z1 + d * 0.03f, 0.009f,
                            Math.min(1.0f, r * 1.20f), Math.min(1.0f, g * 1.20f), Math.min(1.0f, b * 1.16f));
                    drawSlantedBlade(p, vc, light, overlay,
                            cx + w * 0.15f, dorsalTopY + lift, z0 + stepZ * 0.3f, Math.min(0.024f, w * 0.038f),
                            cx + w * 0.22f, dorsalTopY + lift + Math.min(0.09f, h * 0.18f), z1 + d * 0.03f, 0.009f,
                            Math.min(1.0f, r * 1.20f), Math.min(1.0f, g * 1.20f), Math.min(1.0f, b * 1.16f));
                }
            }

            // Flank shields
            float flankT = Math.min(0.055f, Math.max(0.028f, w * 0.09f));
            drawBeveledPlate(p, vc, light, overlay,
                    minX - flankT * 0.6f, minY + h * 0.26f, minZ + d * 0.14f,
                    minX + flankT * 0.4f, minY + h * 0.74f, maxZ - d * 0.14f,
                    bevel * 0.7f, r * 0.92f, g * 0.92f, b * 0.92f);
            drawBeveledPlate(p, vc, light, overlay,
                    maxX - flankT * 0.4f, minY + h * 0.26f, minZ + d * 0.14f,
                    maxX + flankT * 0.6f, minY + h * 0.74f, maxZ - d * 0.14f,
                    bevel * 0.7f, r * 0.92f, g * 0.92f, b * 0.92f);

            // Pectoral keel
            float keelT = Math.min(0.055f, Math.max(0.028f, h * 0.12f));
            drawBeveledPlate(p, vc, light, overlay,
                    minX + w * 0.16f, minY - keelT * 0.5f, minZ + d * 0.10f,
                    maxX - w * 0.16f, minY + keelT * 0.5f, maxZ - d * 0.18f,
                    bevel * 0.8f, r * 0.85f, g * 0.85f, b * 0.85f);
        }

        // C. Wing-shoulder pauldrons
        boolean wingless = bodySpecies.equals("whisperingdeath") || bodySpecies.equals("speedstinger");
        if (!wingless) {
            for (int side = 0; side < 2; side++) {
                String[] candidates = (side == 0)
                        ? new String[]{"l_wing_humerus", "left_wing"}
                        : new String[]{"r_wing_humerus", "right_wing"};
                CapturedBone wingCb = findFirstCaptured(captured, candidates);
                if (wingCb == null) continue;
                float[] wb = measurePrimaryBoneBounds(wingCb.bone(), 0.015f);
                if (wb == null) continue;

                float ww = wb[1] - wb[0];
                float wh = wb[3] - wb[2];
                float wd = wb[5] - wb[4];

                PoseStack stack = toStack(wingCb);
                PoseStack.Pose p = stack.last();
                float shoulderX0 = (side == 0) ? wb[0] : Math.max(wb[0], wb[1] - Math.min(ww, 0.34f));
                float shoulderX1 = (side == 0) ? Math.min(wb[1], wb[0] + Math.min(ww, 0.34f)) : wb[1];

                drawBeveledPlate(p, vc, light, overlay,
                        shoulderX0, wb[2] + wh * 0.55f, wb[4],
                        shoulderX1, wb[3] + Math.min(0.045f, wh * 0.16f), wb[5],
                        Math.min(shoulderX1 - shoulderX0, wd) * 0.10f, r * 1.05f, g * 1.05f, b * 1.05f);
            }
        }
    }

    // =========================================================================
    // 3. TAIL ARMOR (CONNECTED TO LIVE FAUNA TAIL BONES)
    // =========================================================================
    private static void renderTailArmor(
            RenderContext<?> context, Map<String, CapturedBone> captured, String bodySpecies, String style, int light, int overlay
    ) {
        int rgb = DragonArmorData.speciesArmorRgb(style);
        float r = ((rgb >> 16) & 0xFF) / 255.0f;
        float g = ((rgb >> 8) & 0xFF) / 255.0f;
        float b = (rgb & 0xFF) / 255.0f;
        VertexConsumer vc = context.multiBufferSource().getBuffer(RenderType.entityCutoutNoCull(resolveTexture(style)));

        List<CapturedBone> centerTail = new ArrayList<>();
        List<CapturedBone> leftTail = new ArrayList<>();
        List<CapturedBone> rightTail = new ArrayList<>();

        for (Map.Entry<String, CapturedBone> entry : captured.entrySet()) {
            String lower = entry.getKey();
            if (!lower.contains("tail")) continue;
            if (lower.startsWith("left_")) leftTail.add(entry.getValue());
            else if (lower.startsWith("right_")) rightTail.add(entry.getValue());
            else centerTail.add(entry.getValue());
        }

        Comparator<CapturedBone> byIndex = Comparator.comparingInt(cb -> extractTrailingNumber(cb.bone().getName()));
        centerTail.sort(byIndex);
        leftTail.sort(byIndex);
        rightTail.sort(byIndex);

        int maxCenter = bodySpecies.equals("whisperingdeath") ? 6 : (bodySpecies.equals("hobgobbler") ? 2 : 4);
        renderTailChain(centerTail, style, r, g, b, vc, light, overlay, maxCenter);
        if (!leftTail.isEmpty()) renderTailChain(leftTail, style, r, g, b, vc, light, overlay, 3);
        if (!rightTail.isEmpty()) renderTailChain(rightTail, style, r, g, b, vc, light, overlay, 3);
    }

    private static void renderTailChain(
            List<CapturedBone> chain, String style,
            float r, float g, float b, VertexConsumer vc, int light, int overlay, int maxCount
    ) {
        int limit = Math.min(maxCount, chain.size());
        for (int i = 0; i < limit; i++) {
            CapturedBone cb = chain.get(i);
            float[] sb = measurePrimaryBoneBounds(cb.bone(), 0.012f);
            if (sb == null) continue;

            float minX = sb[0], maxX = sb[1];
            float minY = sb[2], maxY = sb[3];
            float minZ = sb[4], maxZ = sb[5];
            float w = maxX - minX;
            float h = maxY - minY;
            float d = maxZ - minZ;
            float cx = (minX + maxX) * 0.5f;
            float cy = (minY + maxY) * 0.5f;
            boolean isTip = (i == limit - 1);

            float cuffZ0 = minZ + d * 0.16f;
            float cuffZ1 = maxZ - d * 0.16f;
            if (cuffZ1 <= cuffZ0) {
                cuffZ0 = minZ;
                cuffZ1 = maxZ;
            }
            float wall = Math.min(0.032f, Math.max(0.016f, Math.min(w, h) * 0.15f));
            float bevel = Math.min(w, cuffZ1 - cuffZ0) * 0.08f;

            PoseStack stack = toStack(cb);
            PoseStack.Pose p = stack.last();

            drawBeveledPlate(p, vc, light, overlay,
                    minX, maxY - wall * 0.4f, cuffZ0,
                    maxX, maxY + wall * 0.6f, cuffZ1,
                    bevel, r, g, b);
            drawBox(p, vc, light, overlay,
                    minX + w * 0.08f, minY - wall * 0.5f, cuffZ0,
                    maxX - w * 0.08f, minY + wall * 0.4f, cuffZ1,
                    r * 0.84f, g * 0.84f, b * 0.84f);
            drawBox(p, vc, light, overlay,
                    minX - wall * 0.5f, minY + h * 0.20f, cuffZ0,
                    minX + wall * 0.4f, maxY - h * 0.20f, cuffZ1,
                    r * 0.90f, g * 0.90f, b * 0.90f);
            drawBox(p, vc, light, overlay,
                    maxX - wall * 0.4f, minY + h * 0.20f, cuffZ0,
                    maxX + wall * 0.5f, maxY - h * 0.20f, cuffZ1,
                    r * 0.90f, g * 0.90f, b * 0.90f);

            if (style.equals("nightfury")) {
                float finReach = Math.min(0.18f, isTip ? w * 0.85f : w * 0.48f);
                drawBeveledPlate(p, vc, light, overlay,
                        minX - finReach, cy - wall * 0.35f, cuffZ0,
                        maxX + finReach, cy + wall * 0.35f, maxZ,
                        bevel * 0.7f, r * 1.15f, g * 1.15f, b * 1.24f);
            } else if (style.equals("gronckle") && (isTip || i >= limit - 2)) {
                drawBeveledPlate(p, vc, light, overlay,
                        minX - w * 0.28f, minY - h * 0.24f, cuffZ0,
                        maxX + w * 0.28f, maxY + h * 0.28f, maxZ + d * 0.08f,
                        bevel * 1.3f, r * 1.12f, g * 1.12f, b * 1.12f);
            } else {
                drawSlantedBlade(p, vc, light, overlay,
                        cx, maxY, cuffZ0 + d * 0.12f, Math.min(0.024f, w * 0.08f),
                        cx, maxY + Math.min(0.10f, h * 0.45f), maxZ, 0.009f,
                        Math.min(1.0f, r * 1.20f), Math.min(1.0f, g * 1.20f), Math.min(1.0f, b * 1.20f));
            }
        }
    }

    private static CapturedBone findFirstCaptured(Map<String, CapturedBone> captured, String... candidates) {
        for (String name : candidates) {
            CapturedBone cb = captured.get(name);
            if (cb != null) return cb;
        }
        for (Map.Entry<String, CapturedBone> entry : captured.entrySet()) {
            for (String name : candidates) {
                if (entry.getKey().contains(name)) return entry.getValue();
            }
        }
        return null;
    }

    private static List<CapturedBone> findMatchingCaptured(Map<String, CapturedBone> captured, String... candidates) {
        List<CapturedBone> result = new ArrayList<>();
        for (String name : candidates) {
            CapturedBone cb = captured.get(name);
            if (cb != null && !result.contains(cb)) result.add(cb);
        }
        if (result.isEmpty()) {
            for (Map.Entry<String, CapturedBone> entry : captured.entrySet()) {
                for (String name : candidates) {
                    if (entry.getKey().contains(name) && !result.contains(entry.getValue())) {
                        result.add(entry.getValue());
                        break;
                    }
                }
            }
        }
        return result;
    }

    private static int extractTrailingNumber(String name) {
        if (name == null || name.isEmpty()) return 0;
        int idx = name.length() - 1;
        while (idx >= 0 && Character.isDigit(name.charAt(idx))) idx--;
        if (idx == name.length() - 1) return 0;
        try {
            return Integer.parseInt(name.substring(idx + 1));
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private static ResourceLocation resolveTexture(String speciesNorm) {
        return switch (DragonArmorData.normalizeSpecies(speciesNorm)) {
            case "nightfury", "whisperingdeath" -> TEX_NETHERITE;
            case "deadlynadder", "terribleterror" -> TEX_GOLD;
            case "speedstinger", "hideouszippleback" -> TEX_COPPER;
            case "skrill", "hobgobbler" -> TEX_AMETHYST;
            default -> TEX_IRON;
        };
    }

    private static void drawBeveledPlate(
            PoseStack.Pose pose, VertexConsumer vc, int light, int overlay,
            float x1, float y1, float z1, float x2, float y2, float z2,
            float bevel, float r, float g, float b
    ) {
        float bx1 = Math.min((x1 + x2) * 0.5f, x1 + bevel);
        float bx2 = Math.max((x1 + x2) * 0.5f, x2 - bevel);
        float bz1 = Math.min((z1 + z2) * 0.5f, z1 + bevel);
        float bz2 = Math.max((z1 + z2) * 0.5f, z2 - bevel);

        quad(pose, vc, light, overlay, bx1, y2, bz2, bx2, y2, bz2, bx2, y2, bz1, bx1, y2, bz1, 0, 1, 0, r * 1.06f, g * 1.06f, b * 1.06f);
        quad(pose, vc, light, overlay, x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2, 0, -1, 0, r * 0.72f, g * 0.72f, b * 0.72f);
        quad(pose, vc, light, overlay, x1, y1, z2, x2, y1, z2, bx2, y2, bz2, bx1, y2, bz2, 0, 0.35f, 0.94f, r * 0.95f, g * 0.95f, b * 0.95f);
        quad(pose, vc, light, overlay, x2, y1, z1, x1, y1, z1, bx1, y2, bz1, bx2, y2, bz1, 0, 0.35f, -0.94f, r * 0.86f, g * 0.86f, b * 0.86f);
        quad(pose, vc, light, overlay, x1, y1, z1, x1, y1, z2, bx1, y2, bz2, bx1, y2, bz1, -0.94f, 0.35f, 0, r * 0.91f, g * 0.91f, b * 0.91f);
        quad(pose, vc, light, overlay, x2, y1, z2, x2, y1, z1, bx2, y2, bz1, bx2, y2, bz2, 0.94f, 0.35f, 0, r * 0.91f, g * 0.91f, b * 0.91f);
    }

    private static void drawSlantedBlade(
            PoseStack.Pose pose, VertexConsumer vc, int light, int overlay,
            float x0, float y0, float z0, float hw0,
            float x1, float y1, float z1, float hw1,
            float r, float g, float b
    ) {
        float hh0 = hw0 * 1.25f;
        float hh1 = hw1 * 1.25f;
        quad(pose, vc, light, overlay, x0 - hw0, y0 + hh0, z0, x0 + hw0, y0 + hh0, z0, x1 + hw1, y1 + hh1, z1, x1 - hw1, y1 + hh1, z1, 0, 1, 0, r * 1.06f, g * 1.06f, b * 1.06f);
        quad(pose, vc, light, overlay, x0 - hw0, y0 - hh0, z0, x1 - hw1, y1 - hh1, z1, x1 + hw1, y1 - hh1, z1, x0 + hw0, y0 - hh0, z0, 0, -1, 0, r * 0.78f, g * 0.78f, b * 0.78f);
        quad(pose, vc, light, overlay, x0 - hw0, y0 - hh0, z0, x0 - hw0, y0 + hh0, z0, x1 - hw1, y1 + hh1, z1, x1 - hw1, y1 - hh1, z1, -1, 0, 0, r * 0.92f, g * 0.92f, b * 0.92f);
        quad(pose, vc, light, overlay, x0 + hw0, y0 - hh0, z0, x1 + hw1, y1 - hh1, z1, x1 + hw1, y1 + hh1, z1, x0 + hw0, y0 + hh0, z0, 1, 0, 0, r * 0.92f, g * 0.92f, b * 0.92f);
        quad(pose, vc, light, overlay, x1 - hw1, y1 - hh1, z1, x1 + hw1, y1 - hh1, z1, x1 + hw1, y1 + hh1, z1, x1 - hw1, y1 + hh1, z1, 0, 0, 1, r, g, b);
    }

    private static void drawBox(
            PoseStack.Pose pose, VertexConsumer vc, int light, int overlay,
            float x1, float y1, float z1, float x2, float y2, float z2,
            float r, float g, float b
    ) {
        quad(pose, vc, light, overlay, x1, y2, z2, x2, y2, z2, x2, y2, z1, x1, y2, z1, 0, 1, 0, r, g, b);
        quad(pose, vc, light, overlay, x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2, 0, -1, 0, r * 0.75f, g * 0.75f, b * 0.75f);
        quad(pose, vc, light, overlay, x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2, 0, 0, 1, r * 0.92f, g * 0.92f, b * 0.92f);
        quad(pose, vc, light, overlay, x2, y1, z1, x1, y1, z1, x1, y2, z1, x2, y2, z1, 0, 0, -1, r * 0.88f, g * 0.88f, b * 0.88f);
        quad(pose, vc, light, overlay, x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1, -1, 0, 0, r * 0.90f, g * 0.90f, b * 0.90f);
        quad(pose, vc, light, overlay, x2, y1, z2, x2, y1, z1, x2, y2, z1, x2, y2, z2, 1, 0, 0, r * 0.90f, g * 0.90f, b * 0.90f);
    }

    private static void quad(
            PoseStack.Pose pose, VertexConsumer vc, int light, int overlay,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float x4, float y4, float z4,
            float nx, float ny, float nz,
            float r, float g, float b
    ) {
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, 1.0f).setUv(0.15f, 0.15f).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, 1.0f).setUv(0.85f, 0.15f).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, 1.0f).setUv(0.85f, 0.85f).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x4, y4, z4).setColor(r, g, b, 1.0f).setUv(0.15f, 0.85f).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
    }
}