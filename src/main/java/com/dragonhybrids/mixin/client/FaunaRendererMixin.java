package com.dragonhybrids.mixin.client;

import com.dragonhybrids.config.ModConfig;
import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import com.dragonhybrids.util.HybridHelper;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.magister.bookofdragons.entity.custom.dragon.MonstrousnightmareEntity;
import net.magister.bookofdragons.particle.ModParticles;
import net.magister.liberanimalium.anim.core.model.Model;
import net.magister.liberanimalium.anim.core.model.membrane.MembranePanel;
import net.magister.liberanimalium.anim.core.rig.Bone;
import net.magister.liberanimalium.anim.core.rig.Rig;
import net.magister.liberanimalium.anim.core.rig.Skeleton;
import net.magister.liberanimalium.chassis.FaunaBase;
import net.magister.liberanimalium.render.CompiledBodies;
import net.magister.liberanimalium.render.FaunaRenderer;
import net.magister.liberanimalium.render.ModelAssets;
import net.magister.liberanimalium.render.RenderContext;
import net.magister.liberanimalium.render.WornModels;
import net.magister.liberanimalium.render.gpu.GpuSkin;
import net.magister.liberanimalium.render.gpu.ModelSkin;
import net.magister.liberanimalium.render.layer.WornMembranes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Predicate;

@Mixin(value = FaunaRenderer.class, remap = false)
public abstract class FaunaRendererMixin<T extends FaunaBase> {

    @Unique
    private static final ResourceLocation DRAGONHYBRIDS_COAT_TEXTURE =
            ResourceLocation.fromNamespaceAndPath("bookofdragons", "textures/entity/dragon/vfx/nightmare_coat.png");

    @Unique
    private static final Predicate<MembranePanel> DRAGONHYBRIDS_WINGS =
            panel -> panel.corner()[0].toLowerCase(Locale.ROOT).contains("wing");

    @Unique
    private static final Map<Integer, Integer> DRAGONHYBRIDS_LAST_FLAME_TICK = new HashMap<>();

    @Unique
    private static final Map<Integer, TailAnchor> DRAGONHYBRIDS_TAIL_ANCHORS = new HashMap<>();

    @Unique
    private final Map<Rig, Skeleton> dragonhybrids$coatSkeletons = new WeakHashMap<>();

    @Unique
    private record TailAnchor(Matrix4f pose, Matrix3f normal) {}

    @Inject(method = "wantsGpu", at = @At("HEAD"), cancellable = true)
    private void dragonhybrids$disableGpuForHybrids(
            RenderContext<T> context,
            boolean reRender,
            CallbackInfoReturnable<GpuSkin.Decline> cir
    ) {
        if (context.animatable() instanceof DragonBase dragon) {
            HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
            if (data.isHybrid() && (ModConfig.ENABLE_TINT_BLENDING.get()
                    || ModConfig.ENABLE_TAIL_GRAFTING.get()
                    || data.activeVisualState() != HybridData.VISUAL_NONE)) {
                cir.setReturnValue(GpuSkin.Decline.RE_RENDER);
            }
        }
    }

    @Inject(
            method = "preRender(Lnet/magister/liberanimalium/render/RenderContext;Z)V",
            at = @At("TAIL")
    )
    private void dragonhybrids$applyHybridTint(RenderContext<T> context, boolean reRender, CallbackInfo ci) {
        if (!(context.animatable() instanceof DragonBase dragon)) return;
        HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
        if (!data.isHybrid()) return;

        DRAGONHYBRIDS_TAIL_ANCHORS.remove(dragon.getId());

        if (!ModConfig.ENABLE_TINT_BLENDING.get()) return;

        int baseRgb = data.blendTintRgb();
        int secondaryRgb = HybridHelper.speciesColor(data.secondarySpecies());

        float time = (dragon.tickCount + context.partialTick()) * 0.05f;
        float pulse = 0.25f + 0.25f * Mth.sin(time);

        float r1 = ((baseRgb >> 16) & 0xFF) / 255.0f;
        float g1 = ((baseRgb >> 8) & 0xFF) / 255.0f;
        float b1 = (baseRgb & 0xFF) / 255.0f;

        float r2 = ((secondaryRgb >> 16) & 0xFF) / 255.0f;
        float g2 = ((secondaryRgb >> 8) & 0xFF) / 255.0f;
        float b2 = (secondaryRgb & 0xFF) / 255.0f;

        float r = Mth.lerp(pulse, r1, r2);
        float g = Mth.lerp(pulse, g1, g2);
        float b = Mth.lerp(pulse, b1, b2);

        context.setColor(r, g, b, context.alpha());
    }

    /**
     * Captures the live animated tail-root bone matrix and hides the host dragon's native tail bones
     * when tail grafting is enabled for a cross-species hybrid.
     */
    @Inject(
            method = "renderRecursively(Lnet/magister/liberanimalium/render/RenderContext;Lnet/magister/liberanimalium/anim/core/rig/Bone;Z)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void dragonhybrids$captureAndReplaceTailBones(
            RenderContext<T> context,
            Bone bone,
            boolean isReRender,
            CallbackInfo ci
    ) {
        if (isReRender || !ModConfig.ENABLE_TAIL_GRAFTING.get()) return;
        if (!(context.animatable() instanceof DragonBase dragon)) return;

        HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
        if (!data.isHybrid()) return;

        String resolvedNorm = HybridData.rawPath(data.resolvedSpecies()).replace("_", "");
        String secondaryNorm = HybridData.rawPath(data.secondarySpecies()).replace("_", "");
        if (secondaryNorm.isEmpty() || secondaryNorm.equals(resolvedNorm)) return;

        String boneName = bone.getName() != null ? bone.getName().toLowerCase(Locale.ROOT) : "";
        if (!boneName.contains("tail")) return;

        Bone parent = bone.getParent();
        String parentName = (parent != null && parent.getName() != null)
                ? parent.getName().toLowerCase(Locale.ROOT)
                : "";

        if (!parentName.contains("tail") && !DRAGONHYBRIDS_TAIL_ANCHORS.containsKey(dragon.getId())) {
            PoseStack.Pose last = context.poseStack().last();
            DRAGONHYBRIDS_TAIL_ANCHORS.put(
                    dragon.getId(),
                    new TailAnchor(new Matrix4f(last.pose()), new Matrix3f(last.normal()))
            );
        }

        // Skip rendering the host dragon's own tail bones so the grafted secondary tail replaces them cleanly
        ci.cancel();
    }

        @Unique
    private static final ThreadLocal<Float> DRAGONHYBRIDS_SAVED_JAW_ROTX = new ThreadLocal<>();

    @Inject(
            method = "renderRecursively(Lnet/magister/liberanimalium/render/RenderContext;Lnet/magister/liberanimalium/anim/core/rig/Bone;Z)V",
            at = @At("HEAD")
    )
    private void dragonhybrids$openJawForCaveLantern(
            RenderContext<T> context,
            Bone bone,
            boolean isReRender,
            CallbackInfo ci
    ) {
        if (isReRender || !(context.animatable() instanceof DragonBase dragon)) return;
        HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
        if (data == null || !data.caveLantern()) return;

        String boneName = bone.getName() != null ? bone.getName().toLowerCase(Locale.ROOT) : "";
        if (boneName.contains("jaw")) {
            DRAGONHYBRIDS_SAVED_JAW_ROTX.set(bone.getRotX());
            float subtleFlicker = 0.035f * Mth.sin((dragon.tickCount + context.partialTick()) * 0.25f);
            bone.setRotX(bone.getRotX() + 0.42f + subtleFlicker);
        }
    }

    @Inject(
            method = "renderRecursively(Lnet/magister/liberanimalium/render/RenderContext;Lnet/magister/liberanimalium/anim/core/rig/Bone;Z)V",
            at = @At("RETURN")
    )
    private void dragonhybrids$restoreJawAfterCaveLantern(
            RenderContext<T> context,
            Bone bone,
            boolean isReRender,
            CallbackInfo ci
    ) {
        Float saved = DRAGONHYBRIDS_SAVED_JAW_ROTX.get();
        if (saved != null) {
            DRAGONHYBRIDS_SAVED_JAW_ROTX.remove();
            bone.setRotX(saved);
        }
    }

    @Inject(
            method = "applyLayers(Lnet/magister/liberanimalium/render/RenderContext;)V",
            at = @At("TAIL")
    )
    private void dragonhybrids$renderHybridLayers(RenderContext<T> context, CallbackInfo ci) {
        if (!(context.animatable() instanceof DragonBase dragon)) return;

        HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
        if (!data.isHybrid()) {
            DRAGONHYBRIDS_LAST_FLAME_TICK.remove(dragon.getId());
            DRAGONHYBRIDS_TAIL_ANCHORS.remove(dragon.getId());
            return;
        }

        // 1. Render grafted secondary-parent tail at the live animated tail root
        if (ModConfig.ENABLE_TAIL_GRAFTING.get()) {
            TailAnchor anchor = DRAGONHYBRIDS_TAIL_ANCHORS.get(dragon.getId());
            if (anchor != null) {
                dragonhybrids$renderGraftedTail(context, dragon, data, anchor);
            }
        }

        // 2. Render Self-Immolation fire coat on non-Nightmare hybrids when active
        if (dragon instanceof MonstrousnightmareEntity) return;
        if (data.activeVisualState() != HybridData.VISUAL_IMMOLATION) {
            DRAGONHYBRIDS_LAST_FLAME_TICK.remove(dragon.getId());
            return;
        }

        RenderType fireLayerType = RenderType.entityTranslucentEmissive(DRAGONHYBRIDS_COAT_TEXTURE);
        VertexConsumer fireBuffer = context.multiBufferSource().getBuffer(fireLayerType);
        int fullBright = 15728880;
        int overlay = context.packedOverlay();

        WornMembranes.draw(context, DRAGONHYBRIDS_WINGS, 0.0625f, fireBuffer, fullBright, overlay);

        CompiledBodies.Body body = CompiledBodies.of(dragon.getId(), dragon.speciesId());
        Skeleton coatSkel = null;
        if (body != null) {
            coatSkel = dragonhybrids$coatSkeletons.computeIfAbsent(body.rig(), rig -> {
                Model coatModel = CompiledBodies.worn(body, "monstrous_nightmare_coat");
                return coatModel == null ? null : new Skeleton(ModelAssets.drawn(coatModel, rig));
            });
        }

        PoseStack poseStack = new PoseStack();
        poseStack.last().pose().set(context.renderer().modelRenderTranslations());
        poseStack.last().normal().set(context.renderer().modelRenderNormal());

        if (coatSkel != null && body != null) {
            Model coatModel = CompiledBodies.worn(body, "monstrous_nightmare_coat");
            if (coatModel == null || !ModelSkin.draw(
                    dragon,
                    context.partialTick(),
                    coatModel,
                    List.of(),
                    context.skeleton().rig(),
                    fireLayerType,
                    poseStack,
                    fullBright,
                    overlay,
                    1.0f, 1.0f, 1.0f, 0.95f,
                    -1
            )) {
                WornModels.drawCpu(
                        dragon.getId(),
                        coatSkel,
                        poseStack.last(),
                        fireBuffer,
                        fullBright,
                        overlay,
                        1.0f, 1.0f, 1.0f, 0.95f
                );
            }
        }

        Integer prevTick = DRAGONHYBRIDS_LAST_FLAME_TICK.put(dragon.getId(), dragon.tickCount);
        int steps = prevTick == null ? 1 : Math.min(3, Math.max(0, dragon.tickCount - prevTick));
        Vec3 pos = dragon.getPosition(context.partialTick());
        RandomSource rand = dragon.level().getRandom();
        ParticleOptions flameParticle = (ParticleOptions) ModParticles.NIGHTMARE_JACKET_FLAME.get();

        for (int s = 0; s < steps; s++) {
            if (coatSkel != null) {
                WornModels.upwardPoints(
                        dragon.getId(),
                        context.skeleton(),
                        coatSkel,
                        0.45f, 6.0f, 0.12f,
                        pos,
                        rand,
                        pt -> dragon.level().addParticle(flameParticle, pt.x, pt.y, pt.z, 0.0D, 0.0D, 0.0D)
                );
            } else {
                double hw = dragon.getBbWidth() * 0.45D;
                double h = dragon.getBbHeight() * 0.85D;
                for (int i = 0; i < 6; i++) {
                    double px = pos.x + (rand.nextDouble() * 2.0D - 1.0D) * hw;
                    double py = pos.y + rand.nextDouble() * h;
                    double pz = pos.z + (rand.nextDouble() * 2.0D - 1.0D) * hw;
                    dragon.level().addParticle(flameParticle, px, py, pz, 0.0D, 0.03D, 0.0D);
                }
            }

            WornMembranes.upwardPoints(
                    dragon,
                    context.partialTick(),
                    DRAGONHYBRIDS_WINGS,
                    0.0625f, 0.45f, 0.6f,
                    pos,
                    rand,
                    pt -> dragon.level().addParticle(flameParticle, pt.x, pt.y, pt.z, 0.0D, 0.0D, 0.0D)
            );
        }
    }

    @Unique
    private void dragonhybrids$renderGraftedTail(
            RenderContext<T> context,
            DragonBase dragon,
            HybridData data,
            TailAnchor anchor
    ) {
        String secondaryNorm = HybridData.rawPath(data.secondarySpecies()).replace("_", "");
        int rgb = HybridHelper.speciesColor(data.secondarySpecies());
        float r = ((rgb >> 16) & 0xFF) / 255.0f;
        float g = ((rgb >> 8) & 0xFF) / 255.0f;
        float b = (rgb & 0xFF) / 255.0f;

        ResourceLocation tex = ResourceLocation.fromNamespaceAndPath(
                "bookofdragons",
                "textures/entity/dragon/" + secondaryNorm + "/" + secondaryNorm + ".png"
        );
        VertexConsumer buffer = context.multiBufferSource().getBuffer(RenderType.entityCutoutNoCull(tex));
        int light = context.packedLight();
        int overlay = OverlayTexture.NO_OVERLAY;

        PoseStack poseStack = new PoseStack();
        poseStack.last().pose().set(anchor.pose());
        poseStack.last().normal().set(anchor.normal());

        float time = (dragon.tickCount + context.partialTick()) * 0.14f;
        float sway = Mth.sin(time) * 0.06f;
        float lift = Mth.cos(time * 0.85f) * 0.03f;

        int segments = switch (secondaryNorm) {
            case "gronckle", "hobgobbler" -> 4;
            case "whisperingdeath", "hideouszippleback" -> 7;
            default -> 5;
        };
        float baseWidth = switch (secondaryNorm) {
            case "gronckle" -> 0.34f;
            case "terribleterror", "hobgobbler" -> 0.16f;
            default -> 0.24f;
        };
        float segLen = switch (secondaryNorm) {
            case "gronckle", "hobgobbler" -> 0.36f;
            case "whisperingdeath", "hideouszippleback" -> 0.48f;
            default -> 0.44f;
        };

        float curZ = 0.0f;
        float curX = 0.0f;
        float curY = 0.0f;

        for (int i = 0; i < segments; i++) {
            float t = (float) i / (float) segments;
            float nextT = (float) (i + 1) / (float) segments;
            float w0 = baseWidth * (1.0f - t * 0.68f);
            float w1 = baseWidth * (1.0f - nextT * 0.68f);

            float nextX = curX + sway * (i + 1) * 0.35f;
            float nextY = curY + lift * (i + 1) * 0.25f;
            float nextZ = curZ + segLen;

            dragonhybrids$drawTaperedBox(
                    buffer, poseStack.last(),
                    curX, curY, curZ, w0, w0 * 0.85f,
                    nextX, nextY, nextZ, w1, w1 * 0.85f,
                    r, g, b, 1.0f, light, overlay
            );

            // Signature secondary-species tail attachments
            if (secondaryNorm.equals("deadlynadder") && i >= segments - 2) {
                float spikeSpread = w0 * 2.4f;
                dragonhybrids$drawFinQuad(buffer, poseStack.last(), curX - spikeSpread, curY, curZ, nextX - spikeSpread * 1.35f, nextY + 0.05f, nextZ + 0.18f, 0.04f, r, g, b, light, overlay);
                dragonhybrids$drawFinQuad(buffer, poseStack.last(), curX + spikeSpread, curY, curZ, nextX + spikeSpread * 1.35f, nextY + 0.05f, nextZ + 0.18f, 0.04f, r, g, b, light, overlay);
            } else if ((secondaryNorm.equals("nightfury") || secondaryNorm.equals("skrill") || secondaryNorm.equals("monstrousnightmare")) && i == segments - 1) {
                dragonhybrids$drawFinQuad(buffer, poseStack.last(), curX, curY, curZ, nextX - 0.42f, nextY, nextZ + 0.25f, 0.03f, r * 0.85f, g * 0.85f, b * 0.85f, light, overlay);
                dragonhybrids$drawFinQuad(buffer, poseStack.last(), curX, curY, curZ, nextX + 0.42f, nextY, nextZ + 0.25f, 0.03f, r * 0.85f, g * 0.85f, b * 0.85f, light, overlay);
            } else if (secondaryNorm.equals("gronckle") && i == segments - 1) {
                dragonhybrids$drawTaperedBox(
                        buffer, poseStack.last(),
                        nextX, nextY, nextZ - 0.05f, w0 * 1.65f, w0 * 1.45f,
                        nextX, nextY, nextZ + 0.34f, w0 * 1.15f, w0 * 1.05f,
                        r * 0.78f, g * 0.78f, b * 0.78f, 1.0f, light, overlay
                );
            } else if (secondaryNorm.equals("hideouszippleback") && i == segments - 1) {
                dragonhybrids$drawTaperedBox(buffer, poseStack.last(), curX, curY, curZ, w0 * 0.7f, w0 * 0.6f, nextX - 0.26f, nextY, nextZ + 0.35f, 0.05f, 0.05f, r, g, b, 1.0f, light, overlay);
                dragonhybrids$drawTaperedBox(buffer, poseStack.last(), curX, curY, curZ, w0 * 0.7f, w0 * 0.6f, nextX + 0.26f, nextY, nextZ + 0.35f, 0.05f, 0.05f, r, g, b, 1.0f, light, overlay);
            } else if (secondaryNorm.equals("speedstinger") && i == segments - 1) {
                dragonhybrids$drawTaperedBox(buffer, poseStack.last(), nextX, nextY, nextZ, w1, w1, nextX, nextY + 0.14f, nextZ + 0.42f, 0.02f, 0.02f, r * 1.1f, g * 0.9f, b * 0.7f, 1.0f, light, overlay);
            }

            curX = nextX;
            curY = nextY;
            curZ = nextZ;
        }
    }

    @Unique
    private static void dragonhybrids$drawTaperedBox(
            VertexConsumer buf, PoseStack.Pose pose,
            float x0, float y0, float z0, float hw0, float hh0,
            float x1, float y1, float z1, float hw1, float hh1,
            float r, float g, float b, float a, int light, int overlay
    ) {
        // Top face
        dragonhybrids$quad(buf, pose,
                x0 - hw0, y0 + hh0, z0,
                x0 + hw0, y0 + hh0, z0,
                x1 + hw1, y1 + hh1, z1,
                x1 - hw1, y1 + hh1, z1,
                0.0f, 1.0f, 0.0f, r, g, b, a, light, overlay);
        // Bottom face
        dragonhybrids$quad(buf, pose,
                x0 - hw0, y0 - hh0, z0,
                x1 - hw1, y1 - hh1, z1,
                x1 + hw1, y1 - hh1, z1,
                x0 + hw0, y0 - hh0, z0,
                0.0f, -1.0f, 0.0f, r * 0.85f, g * 0.85f, b * 0.85f, a, light, overlay);
        // Left face
        dragonhybrids$quad(buf, pose,
                x0 - hw0, y0 - hh0, z0,
                x0 - hw0, y0 + hh0, z0,
                x1 - hw1, y1 + hh1, z1,
                x1 - hw1, y1 - hh1, z1,
                -1.0f, 0.0f, 0.0f, r * 0.92f, g * 0.92f, b * 0.92f, a, light, overlay);
        // Right face
        dragonhybrids$quad(buf, pose,
                x0 + hw0, y0 - hh0, z0,
                x1 + hw1, y1 - hh1, z1,
                x1 + hw1, y1 + hh1, z1,
                x0 + hw0, y0 + hh0, z0,
                1.0f, 0.0f, 0.0f, r * 0.92f, g * 0.92f, b * 0.92f, a, light, overlay);
    }

    @Unique
    private static void dragonhybrids$drawFinQuad(
            VertexConsumer buf, PoseStack.Pose pose,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float thickness,
            float r, float g, float b, int light, int overlay
    ) {
        dragonhybrids$quad(buf, pose,
                x0, y0 + thickness, z0,
                x1, y1 + thickness, z1,
                x1, y1 - thickness, z1 + 0.14f,
                x0, y0 - thickness, z0 + 0.14f,
                0.0f, 1.0f, 0.0f, r, g, b, 1.0f, light, overlay);
    }

    @Unique
    private static void dragonhybrids$quad(
            VertexConsumer buf, PoseStack.Pose pose,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float nx, float ny, float nz,
            float r, float g, float b, float a, int light, int overlay
    ) {
        buf.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setUv(0.0f, 0.0f).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        buf.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(1.0f, 0.0f).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        buf.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(1.0f, 1.0f).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        buf.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(0.0f, 1.0f).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
    }

    @Inject(
            method = "postRender(Lnet/magister/liberanimalium/render/RenderContext;Z)V",
            at = @At("HEAD")
    )
    private void dragonhybrids$resetHybridTint(RenderContext<T> context, boolean reRender, CallbackInfo ci) {
        if (context.animatable() instanceof DragonBase dragon) {
            HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
            if (data.isHybrid()) {
                context.setColor(1.0f, 1.0f, 1.0f, 1.0f);
            }
        }
    }
}
