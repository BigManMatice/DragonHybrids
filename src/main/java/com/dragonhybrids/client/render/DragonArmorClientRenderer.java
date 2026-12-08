package com.dragonhybrids.client.render;

import com.dragonhybrids.DragonHybridsMod;
import com.dragonhybrids.data.DragonArmorData;
import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.magister.liberanimalium.anim.core.rig.Bone;
import net.magister.liberanimalium.anim.core.rig.Skeleton;
import net.magister.liberanimalium.render.RenderContext;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class DragonArmorClientRenderer {

    private static final ResourceLocation ARMOR_PLATE_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(DragonHybridsMod.MOD_ID, "textures/entity/armor/dragon_scale_armor.png");

    private DragonArmorClientRenderer() {}

    public static void renderEquippedArmor(RenderContext<?> context, DragonBase dragon) {
        if (context.renderer() == null || context.skeleton() == null) return;
        DragonArmorData armor = dragon.getData(HybridAttachments.DRAGON_ARMOR);
        if (armor == null || armor.isEmpty()) return;

        HybridData hybrid = dragon.getData(HybridAttachments.HYBRID_DATA);
        String bodySpecies = hybrid.isHybrid()
                ? DragonArmorData.normalizeSpecies(hybrid.resolvedSpecies())
                : DragonArmorData.normalizeSpecies(dragon.speciesId());

        RenderType type = RenderType.entityCutoutNoCull(ARMOR_PLATE_TEXTURE);
        VertexConsumer buffer = context.multiBufferSource().getBuffer(type);
        int light = context.packedLight();
        int overlay = OverlayTexture.NO_OVERLAY;

        Skeleton skeleton = context.skeleton();

        if (armor.hasHead()) {
            renderHeadArmor(context, skeleton, bodySpecies, armor.headSpecies(), buffer, light, overlay);
        }
        if (armor.hasChest()) {
            renderChestArmor(context, skeleton, bodySpecies, armor.chestSpecies(), buffer, light, overlay);
        }
        if (armor.hasTail()) {
            renderTailArmor(context, skeleton, bodySpecies, armor.tailSpecies(), buffer, light, overlay);
        }
    }

    private static PoseStack createBoneSpaceStack(RenderContext<?> context, Bone targetBone) {
        PoseStack stack = new PoseStack();
        stack.last().pose().set(context.renderer().modelRenderTranslations());
        stack.last().normal().set(context.renderer().modelRenderNormal());
        if (targetBone == null) return stack;

        List<Bone> chain = new ArrayList<>();
        for (Bone cur = targetBone; cur != null; cur = cur.getParent()) {
            chain.add(cur);
        }
        for (int i = chain.size() - 1; i >= 0; i--) {
            Bone b = chain.get(i);
            stack.translate(-b.getPosX() / 16.0f, b.getPosY() / 16.0f, b.getPosZ() / 16.0f);
            stack.translate(b.getPivotX() / 16.0f, b.getPivotY() / 16.0f, b.getPivotZ() / 16.0f);
            if (b.getRotZ() != 0.0f) {
                stack.mulPose(new Quaternionf().rotationXYZ(0.0f, 0.0f, b.getRotZ()));
            }
            if (b.getRotY() != 0.0f) {
                stack.mulPose(new Quaternionf().rotationXYZ(0.0f, b.getRotY(), 0.0f));
            }
            if (b.getRotX() != 0.0f) {
                stack.mulPose(new Quaternionf().rotationXYZ(b.getRotX(), 0.0f, 0.0f));
            }
            float sx = b.getScaleX() > 0.0f ? b.getScaleX() : 1.0f;
            float sy = b.getScaleY() > 0.0f ? b.getScaleY() : 1.0f;
            float sz = b.getScaleZ() > 0.0f ? b.getScaleZ() : 1.0f;
            stack.scale(sx, sy, sz);
            stack.translate(-b.getPivotX() / 16.0f, -b.getPivotY() / 16.0f, -b.getPivotZ() / 16.0f);
        }
        return stack;
    }

    private static Bone findFirstBone(Skeleton skeleton, String... candidates) {
        for (String name : candidates) {
            Bone b = skeleton.getBoneOrNull(name);
            if (b != null) return b;
        }
        for (Bone candidate : skeleton.getBonesByName().values()) {
            if (candidate == null || candidate.getName() == null) continue;
            String lower = candidate.getName().toLowerCase(Locale.ROOT);
            for (String prefix : candidates) {
                if (lower.contains(prefix)) return candidate;
            }
        }
        return null;
    }

    private static float speciesScaleFactor(String bodySpecies) {
        return switch (bodySpecies) {
            case "gronckle" -> 1.24f;
            case "monstrousnightmare" -> 1.18f;
            case "hideouszippleback" -> 1.06f;
            case "whisperingdeath" -> 1.12f;
            case "terribleterror", "hobgobbler" -> 0.56f;
            case "speedstinger" -> 0.78f;
            default -> 1.0f;
        };
    }

    private static void renderHeadArmor(
            RenderContext<?> context,
            Skeleton skeleton,
            String bodySpecies,
            String attunedSpecies,
            VertexConsumer buf,
            int light,
            int overlay
    ) {
        Bone head = findFirstBone(skeleton, "head0", "head", "skull");
        if (head == null) return;

        PoseStack stack = createBoneSpaceStack(context, head);
        stack.translate(head.getPivotX() / 16.0f, head.getPivotY() / 16.0f, head.getPivotZ() / 16.0f);

        float s = speciesScaleFactor(bodySpecies);
        int rgb = DragonArmorData.speciesArmorRgb(attunedSpecies);
        float r = ((rgb >> 16) & 0xFF) / 255.0f;
        float g = ((rgb >> 8) & 0xFF) / 255.0f;
        float b = (rgb & 0xFF) / 255.0f;

        PoseStack.Pose pose = stack.last();

        // Brow & Cranial Armor Plate
        drawBox(buf, pose,
                -0.24f * s, 0.08f * s, -0.34f * s,
                 0.24f * s, 0.24f * s,  0.22f * s,
                r, g, b, 1.0f, light, overlay);

        // Snout Nose-Bridge Guard
        drawBox(buf, pose,
                -0.15f * s, 0.04f * s, -0.58f * s,
                 0.15f * s, 0.16f * s, -0.30f * s,
                r * 0.90f, g * 0.90f, b * 0.90f, 1.0f, light, overlay);

        // Cheek Plates
        drawBox(buf, pose,
                -0.29f * s, -0.05f * s, -0.26f * s,
                -0.21f * s,  0.12f * s,  0.14f * s,
                r * 0.85f, g * 0.85f, b * 0.85f, 1.0f, light, overlay);
        drawBox(buf, pose,
                 0.21f * s, -0.05f * s, -0.26f * s,
                 0.29f * s,  0.12f * s,  0.14f * s,
                r * 0.85f, g * 0.85f, b * 0.85f, 1.0f, light, overlay);

        // Species-Themed 3D Helm Crest
        String theme = attunedSpecies.isEmpty() ? bodySpecies : attunedSpecies;
        switch (theme) {
            case "monstrousnightmare" -> {
                // Swept Curved Viking Horns
                drawBox(buf, pose, -0.33f * s, 0.20f * s, 0.04f * s, -0.23f * s, 0.46f * s, 0.24f * s, 0.92f, 0.78f, 0.45f, 1.0f, light, overlay);
                drawBox(buf, pose,  0.23f * s, 0.20f * s, 0.04f * s,  0.33f * s, 0.46f * s, 0.24f * s, 0.92f, 0.78f, 0.45f, 1.0f, light, overlay);
            }
            case "deadlynadder" -> {
                // Crown Spike Fan
                for (int i = -2; i <= 2; i++) {
                    float cx = i * 0.10f * s;
                    drawBox(buf, pose, cx - 0.03f * s, 0.22f * s, 0.10f * s, cx + 0.03f * s, 0.44f * s, 0.24f * s, 0.95f, 0.82f, 0.35f, 1.0f, light, overlay);
                }
            }
            case "skrill" -> {
                // Jagged Lightning Ridge Fin
                drawBox(buf, pose, -0.04f * s, 0.22f * s, -0.22f * s, 0.04f * s, 0.44f * s, 0.28f * s, 0.65f, 0.85f, 1.0f, 1.0f, light, overlay);
            }
            case "gronckle" -> {
                // Heavy Boulder Brow Ram
                drawBox(buf, pose, -0.28f * s, 0.08f * s, -0.44f * s, 0.28f * s, 0.30f * s, -0.22f * s, r * 0.75f, g * 0.75f, b * 0.75f, 1.0f, light, overlay);
            }
            default -> {
                // Night Fury / Strike Ear-Fin Sleeves
                drawBox(buf, pose, -0.34f * s, 0.18f * s, 0.06f * s, -0.18f * s, 0.32f * s, 0.36f * s, r * 1.12f, g * 1.12f, b * 1.12f, 1.0f, light, overlay);
                drawBox(buf, pose,  0.18f * s, 0.18f * s, 0.06f * s,  0.34f * s, 0.32f * s, 0.36f * s, r * 1.12f, g * 1.12f, b * 1.12f, 1.0f, light, overlay);
            }
        }
    }

    private static void renderChestArmor(
            RenderContext<?> context,
            Skeleton skeleton,
            String bodySpecies,
            String attunedSpecies,
            VertexConsumer buf,
            int light,
            int overlay
    ) {
        Bone torso = findFirstBone(skeleton, "upper_body", "upper_torso", "chest", "body", "torso");
        if (torso == null) return;

        PoseStack stack = createBoneSpaceStack(context, torso);
        stack.translate(torso.getPivotX() / 16.0f, torso.getPivotY() / 16.0f, torso.getPivotZ() / 16.0f);

        float s = speciesScaleFactor(bodySpecies);
        int rgb = DragonArmorData.speciesArmorRgb(attunedSpecies);
        float r = ((rgb >> 16) & 0xFF) / 255.0f;
        float g = ((rgb >> 8) & 0xFF) / 255.0f;
        float b = (rgb & 0xFF) / 255.0f;

        PoseStack.Pose pose = stack.last();

        // Dorsal Back Armor Carapace
        drawBox(buf, pose,
                -0.44f * s, 0.24f * s, -0.58f * s,
                 0.44f * s, 0.42f * s,  0.58f * s,
                r, g, b, 1.0f, light, overlay);

        // Pectoral Chest Breastplate
        drawBox(buf, pose,
                -0.40f * s, -0.44f * s, -0.62f * s,
                 0.40f * s, -0.24f * s,  0.32f * s,
                r * 0.88f, g * 0.88f, b * 0.88f, 1.0f, light, overlay);

        // Left & Right Shoulder Pauldrons (positioned clear of wing roots)
        drawBox(buf, pose,
                -0.56f * s, -0.14f * s, -0.56f * s,
                -0.38f * s,  0.22f * s, -0.14f * s,
                r * 1.08f, g * 1.08f, b * 1.08f, 1.0f, light, overlay);
        drawBox(buf, pose,
                 0.38f * s, -0.14f * s, -0.56f * s,
                 0.56f * s,  0.22f * s, -0.14f * s,
                r * 1.08f, g * 1.08f, b * 1.08f, 1.0f, light, overlay);

        // Dorsal Spine Ridge Plates
        String theme = attunedSpecies.isEmpty() ? bodySpecies : attunedSpecies;
        float ridgeHeight = (theme.equals("skrill") || theme.equals("deadlynadder")) ? 0.58f * s : 0.49f * s;
        for (int i = 0; i < 3; i++) {
            float z0 = (-0.44f + i * 0.34f) * s;
            float z1 = z0 + 0.22f * s;
            drawBox(buf, pose,
                    -0.06f * s, 0.40f * s, z0,
                     0.06f * s, ridgeHeight, z1,
                    r * 1.15f, g * 1.15f, b * 1.15f, 1.0f, light, overlay);
        }
    }

    private static void renderTailArmor(
            RenderContext<?> context,
            Skeleton skeleton,
            String bodySpecies,
            String attunedSpecies,
            VertexConsumer buf,
            int light,
            int overlay
    ) {
        List<Bone> tailBones = new ArrayList<>();
        for (Bone candidate : skeleton.getBonesByName().values()) {
            if (candidate == null || candidate.getName() == null) continue;
            if (candidate.getName().toLowerCase(Locale.ROOT).contains("tail")) {
                tailBones.add(candidate);
            }
        }
        if (tailBones.isEmpty()) return;

        float s = speciesScaleFactor(bodySpecies);
        int rgb = DragonArmorData.speciesArmorRgb(attunedSpecies);
        float r = ((rgb >> 16) & 0xFF) / 255.0f;
        float g = ((rgb >> 8) & 0xFF) / 255.0f;
        float b = (rgb & 0xFF) / 255.0f;

        int maxSegments = Math.min(4, tailBones.size());
        for (int i = 0; i < maxSegments; i++) {
            Bone seg = tailBones.get(i);
            PoseStack stack = createBoneSpaceStack(context, seg);
            stack.translate(seg.getPivotX() / 16.0f, seg.getPivotY() / 16.0f, seg.getPivotZ() / 16.0f);

            float taper = Math.max(0.42f, 1.0f - i * 0.16f) * s;
            PoseStack.Pose pose = stack.last();

            drawBox(buf, pose,
                    -0.20f * taper, -0.16f * taper, -0.04f * taper,
                     0.20f * taper,  0.18f * taper,  0.34f * taper,
                    r, g, b, 1.0f, light, overlay);

            // Dorsal tail-plate fin
            drawBox(buf, pose,
                    -0.04f * taper, 0.16f * taper, 0.02f * taper,
                     0.04f * taper, 0.28f * taper, 0.28f * taper,
                    r * 1.15f, g * 1.15f, b * 1.15f, 1.0f, light, overlay);
        }
    }

    private static void drawBox(
            VertexConsumer buf, PoseStack.Pose pose,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float r, float g, float b, float a, int light, int overlay
    ) {
        // Top (+Y)
        quad(buf, pose, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0, 1, 0, r, g, b, a, light, overlay);
        // Bottom (-Y)
        quad(buf, pose, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, 0, -1, 0, r * 0.80f, g * 0.80f, b * 0.80f, a, light, overlay);
        // North (-Z)
        quad(buf, pose, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0, 0, 0, -1, r * 0.90f, g * 0.90f, b * 0.90f, a, light, overlay);
        // South (+Z)
        quad(buf, pose, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1, 0, 0, 1, r * 0.90f, g * 0.90f, b * 0.90f, a, light, overlay);
        // West (-X)
        quad(buf, pose, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1, -1, 0, 0, r * 0.86f, g * 0.86f, b * 0.86f, a, light, overlay);
        // East (+X)
        quad(buf, pose, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0, 1, 0, 0, r * 0.86f, g * 0.86f, b * 0.86f, a, light, overlay);
    }

    private static void quad(
            VertexConsumer buf, PoseStack.Pose pose,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float nx, float ny, float nz,
            float r, float g, float b, float a, int light, int overlay
    ) {
        buf.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setUv(0.0f, 0.0f).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        buf.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(0.0f, 1.0f).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        buf.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(1.0f, 1.0f).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        buf.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(1.0f, 0.0f).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
    }
}