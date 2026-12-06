package com.dragonhybrids.mixin.client;



import com.dragonhybrids.client.NadderScentClientRenderer;
import net.magister.liberanimalium.anim.core.rig.Bone;
import com.dragonhybrids.client.render.BonePoseSnapshot;
import com.dragonhybrids.client.render.HeadAnchor;
import com.dragonhybrids.client.render.TailAnchor;
import com.dragonhybrids.config.ModConfig;
import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import com.dragonhybrids.util.HybridHelper;
import com.dragonhybrids.util.NightFuryUtilityHandler;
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
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Predicate;

@Mixin(value = FaunaRenderer.class, remap = false)
public abstract class FaunaRendererMixin<T extends FaunaBase> {

    @Shadow
    protected abstract void renderRecursively(RenderContext<T> context, Bone bone, boolean isReRender);

    @Unique
    private static final ResourceLocation DRAGONHYBRIDS_COAT_TEXTURE =
            ResourceLocation.fromNamespaceAndPath("bookofdragons", "textures/entity/dragon/vfx/nightmare_coat.png");

    @Unique
    private static final ResourceLocation DRAGONHYBRIDS_NADDER_HORN_TEXTURE =
            ResourceLocation.fromNamespaceAndPath("bookofdragons", "textures/entity/dragon/deadlynadder/deadlynadder.png");

    @Unique
    private static final ResourceLocation DRAGONHYBRIDS_ECHO_RING_TEXTURE =
            ResourceLocation.fromNamespaceAndPath("bookofdragons", "textures/entity/dragon/vfx/nightmare_coat.png");

    @Unique
    private static final Predicate<MembranePanel> DRAGONHYBRIDS_WINGS =
            panel -> panel.corner()[0].toLowerCase(Locale.ROOT).contains("wing");
    @Unique
    private static final Map<Integer, List<BonePoseSnapshot>> DRAGONHYBRIDS_ECHO_BONE_SNAPSHOTS = new HashMap<>();

    @Unique
    private static final Map<Integer, Integer> DRAGONHYBRIDS_LAST_FLAME_TICK = new HashMap<>();

    @Unique
    private static final Map<Integer, TailAnchor> DRAGONHYBRIDS_TAIL_ANCHORS = new HashMap<>();

    @Unique
    private static final Set<Integer> DRAGONHYBRIDS_HORNS_RENDERED = new HashSet<>();

    @Unique
    private static final Map<String, Skeleton> DRAGONHYBRIDS_DONOR_SKELETONS = new HashMap<>();

    @Unique
    private static final ThreadLocal<Boolean> DRAGONHYBRIDS_RENDERING_GRAFT = ThreadLocal.withInitial(() -> false);

    @Unique
    private final Map<Rig, Skeleton> dragonhybrids$coatSkeletons = new WeakHashMap<>();

    @Inject(method = "wantsGpu", at = @At("HEAD"), cancellable = true)
    private void dragonhybrids$disableGpuForHybrids(
            RenderContext<T> context,
            boolean reRender,
            CallbackInfoReturnable<GpuSkin.Decline> cir
    ) {
        if (context.animatable() instanceof DragonBase dragon) {
            if (NadderScentClientRenderer.getSniffAnimProgress(dragon.getId(), dragon.level().getGameTime(), context.partialTick()) >= 0.0f) {
                cir.setReturnValue(GpuSkin.Decline.RE_RENDER);
                return;
            }
            HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
            long gameTime = dragon.level().getGameTime();
            boolean echoActive = NightFuryUtilityHandler.isEchoAnimating(dragon.getId(), gameTime);
            if (echoActive || (data.isHybrid() && (ModConfig.ENABLE_TINT_BLENDING.get()
                    || ModConfig.ENABLE_TAIL_GRAFTING.get()
                    || data.activeVisualState() != HybridData.VISUAL_NONE))) {
                cir.setReturnValue(GpuSkin.Decline.RE_RENDER);
            }
        }
    }

    @Inject(
            method = "preRender(Lnet/magister/liberanimalium/render/RenderContext;Z)V",
            at = @At("TAIL")
    )
    private void dragonhybrids$applyHybridTintAndEchoBones(RenderContext<T> context, boolean reRender, CallbackInfo ci) {
        if (!(context.animatable() instanceof DragonBase dragon)) return;

        DRAGONHYBRIDS_TAIL_ANCHORS.remove(dragon.getId());
        DRAGONHYBRIDS_HORNS_RENDERED.remove(dragon.getId());

        dragonhybrids$applyEchoBonePulse(context, dragon);

        HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
        if (!data.isHybrid()) return;
        if (!ModConfig.ENABLE_TINT_BLENDING.get()) return;

        int baseRgb = data.blendTintRgb();
        int secondaryRgb = HybridHelper.speciesColor(data.secondarySpecies());

        float time = (dragon.tickCount + context.partialTick()) * 0.06f;
        float pulse = 0.28f + 0.20f * Mth.sin(time);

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

    @Unique
    private void dragonhybrids$applyEchoBonePulse(RenderContext<T> context, DragonBase dragon) {
        List<BonePoseSnapshot> prev = DRAGONHYBRIDS_ECHO_BONE_SNAPSHOTS.remove(dragon.getId());
        if (prev != null) {
            for (BonePoseSnapshot snap : prev) {
                snap.bone().setRotX(snap.rotX());
                snap.bone().setRotY(snap.rotY());
                snap.bone().setRotZ(snap.rotZ());
                snap.bone().setScaleX(snap.scaleX());
                snap.bone().setScaleY(snap.scaleY());
                snap.bone().setScaleZ(snap.scaleZ());
            }
        }

        float progress = NightFuryUtilityHandler.getEchoProgress(
                dragon.getId(),
                dragon.level().getGameTime(),
                context.partialTick()
        );
        if (progress < 0.0f) return;

        Skeleton skel = context.skeleton();
        if (skel == null || skel.getBonesByName() == null) return;

        float env = Mth.sin(progress * Mth.PI);
        float headPitchLift = -0.22f * env;
        float jawOpenPitch = 0.42f * env;
        float earFlareZ = 0.24f * env;

        List<BonePoseSnapshot> snapshots = new ArrayList<>();
        for (Bone bone : skel.getBonesByName().values()) {
            if (bone == null || bone.getName() == null) continue;
            String name = bone.getName().toLowerCase(Locale.ROOT);

            boolean isHead = name.equals("head0") || name.equals("head") || name.contains("skull");
            boolean isJaw = name.contains("jaw") || name.contains("lower_jaw") || name.contains("mandible");
            boolean isEar = name.contains("ear") || name.contains("crest") || name.contains("fin");

            if (!isHead && !isJaw && !isEar) continue;

            snapshots.add(new BonePoseSnapshot(
                    bone,
                    bone.getRotX(),
                    bone.getRotY(),
                    bone.getRotZ(),
                    bone.getScaleX(),
                    bone.getScaleY(),
                    bone.getScaleZ()
            ));

            if (isHead) {
                bone.setRotX(bone.getRotX() + headPitchLift);
            } else if (isJaw) {
                bone.setRotX(bone.getRotX() + jawOpenPitch);
            } else if (isEar) {
                float side = (name.contains("left") || name.endsWith("_l") || name.endsWith("l")) ? 1.0f : -1.0f;
                bone.setRotZ(bone.getRotZ() + earFlareZ * side);
            }
        }

        if (!snapshots.isEmpty()) {
            DRAGONHYBRIDS_ECHO_BONE_SNAPSHOTS.put(dragon.getId(), snapshots);
        }
    }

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
        if (DRAGONHYBRIDS_RENDERING_GRAFT.get()) return;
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
                    new TailAnchor(
                            new Matrix4f(last.pose()),
                            new Matrix3f(last.normal()),
                            bone.getPivotX(),
                            bone.getPivotY(),
                            bone.getPivotZ()
                    )
            );
        }

        ci.cancel();
    }

    @Unique
    private static final ThreadLocal<Integer> DRAGONHYBRIDS_ECHO_POSE_DEPTH = ThreadLocal.withInitial(() -> 0);

    @Inject(
            method = "renderRecursively(Lnet/magister/liberanimalium/render/RenderContext;Lnet/magister/liberanimalium/anim/core/rig/Bone;Z)V",
            at = @At("HEAD")
    )
    private void dragonhybrids$pushEchoBonePose(RenderContext<T> context, Bone bone, boolean isReRender, CallbackInfo ci) {
        if (isReRender || !(context.animatable() instanceof DragonBase dragon) || context.poseStack() == null) return;
        float progress = NightFuryUtilityHandler.getEchoProgress(dragon.getId(), dragon.level().getGameTime(), context.partialTick());
        if (progress < 0.0f || bone == null || bone.getName() == null) return;

        String name = bone.getName().toLowerCase(Locale.ROOT);
        float env = Mth.sin(progress * Mth.PI);
        if (name.contains("jaw") || name.contains("mandible")) {
            context.poseStack().pushPose();
            context.poseStack().mulPose(com.mojang.math.Axis.XP.rotation(0.38f * env));
            DRAGONHYBRIDS_ECHO_POSE_DEPTH.set(DRAGONHYBRIDS_ECHO_POSE_DEPTH.get() + 1);
        } else if (name.equals("head0") || name.equals("head")) {
            context.poseStack().pushPose();
            context.poseStack().mulPose(com.mojang.math.Axis.XP.rotation(-0.18f * env));
            DRAGONHYBRIDS_ECHO_POSE_DEPTH.set(DRAGONHYBRIDS_ECHO_POSE_DEPTH.get() + 1);
        }
    }

    @Inject(
            method = "renderRecursively(Lnet/magister/liberanimalium/render/RenderContext;Lnet/magister/liberanimalium/anim/core/rig/Bone;Z)V",
            at = @At("RETURN")
    )
    private void dragonhybrids$popEchoBonePose(RenderContext<T> context, Bone bone, boolean isReRender, CallbackInfo ci) {
        int depth = DRAGONHYBRIDS_ECHO_POSE_DEPTH.get();
        if (depth > 0 && !isReRender && context.animatable() instanceof DragonBase dragon && bone != null && bone.getName() != null) {
            float progress = NightFuryUtilityHandler.getEchoProgress(dragon.getId(), dragon.level().getGameTime(), context.partialTick());
            String name = bone.getName().toLowerCase(Locale.ROOT);
            if (progress >= 0.0f && (name.contains("jaw") || name.contains("mandible") || name.equals("head0") || name.equals("head"))) {
                DRAGONHYBRIDS_ECHO_POSE_DEPTH.set(depth - 1);
                if (context.poseStack() != null) {
                    context.poseStack().popPose();
                }
            }
        }
    }
    @Inject(
            method = "applyLayers(Lnet/magister/liberanimalium/render/RenderContext;)V",
            at = @At("TAIL")
    )
    private void dragonhybrids$renderHybridAndEchoLayers(RenderContext<T> context, CallbackInfo ci) {
        if (!(context.animatable() instanceof DragonBase dragon)) return;

        float echoProgress = NightFuryUtilityHandler.getEchoProgress(
                dragon.getId(),
                dragon.level().getGameTime(),
                context.partialTick()
        );
        if (echoProgress >= 0.0f && context.renderer() != null) {
            dragonhybrids$renderEchoWaveRing(context, echoProgress);
        }

        HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
        if (!data.isHybrid()) {
            DRAGONHYBRIDS_LAST_FLAME_TICK.remove(dragon.getId());
            DRAGONHYBRIDS_TAIL_ANCHORS.remove(dragon.getId());
            DRAGONHYBRIDS_HORNS_RENDERED.remove(dragon.getId());
            return;
        }

        HeadAnchor headAnchor = dragonhybrids$resolveHeadAnchor(context, data);
        if (headAnchor != null) {
            dragonhybrids$renderHybridHorns(context, dragon, data, headAnchor);
        }

        if (ModConfig.ENABLE_TAIL_GRAFTING.get()) {
            TailAnchor anchor = DRAGONHYBRIDS_TAIL_ANCHORS.get(dragon.getId());
            if (anchor != null) {
                dragonhybrids$renderGraftedTail(context, dragon, data, anchor);
            }
        }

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
    private void dragonhybrids$renderEchoWaveRing(RenderContext<T> context, float progress) {
        PoseStack stack = new PoseStack();
        stack.last().pose().set(context.renderer().modelRenderTranslations());
        stack.last().normal().set(context.renderer().modelRenderNormal());

        RenderType ringType = RenderType.entityTranslucentEmissive(DRAGONHYBRIDS_ECHO_RING_TEXTURE);
        VertexConsumer buf = context.multiBufferSource().getBuffer(ringType);
        int fullBright = 15728880;
        int overlay = OverlayTexture.NO_OVERLAY;

        float radius = 0.55f + progress * 2.45f;
        float halfBand = 0.14f * (1.0f - progress * 0.45f);
        float alpha = Mth.clamp(1.0f - progress, 0.0f, 0.85f);

        float r = 0.35f;
        float g = 0.88f;
        float b = 1.0f;

        int segments = 24;
        for (int i = 0; i < segments; i++) {
            float a0 = (float) (Math.PI * 2.0 * i / segments);
            float a1 = (float) (Math.PI * 2.0 * (i + 1) / segments);

            float cos0 = Mth.cos(a0);
            float sin0 = Mth.sin(a0);
            float cos1 = Mth.cos(a1);
            float sin1 = Mth.sin(a1);

            float innerR = Math.max(0.1f, radius - halfBand);
            float outerR = radius + halfBand;

            float x00 = cos0 * innerR;
            float z00 = sin0 * innerR;
            float x01 = cos1 * innerR;
            float z01 = sin1 * innerR;
            float x11 = cos1 * outerR;
            float z11 = sin1 * outerR;
            float x10 = cos0 * outerR;
            float z10 = sin0 * outerR;

            float y = 0.95f;
            dragonhybrids$quad(
                    buf, stack.last(),
                    x00, y, z00,
                    x10, y, z10,
                    x11, y, z11,
                    x01, y, z01,
                    0.0f, 1.0f, 0.0f,
                    r, g, b, alpha, fullBright, overlay
            );
        }
    }

    @Unique
    private static String dragonhybrids$hybridNorm(HybridData data) {
        return (
                HybridData.rawPath(data.resolvedSpecies()) + " "
                        + HybridData.rawPath(data.secondarySpecies()) + " "
                        + HybridData.rawPath(data.motherSpecies()) + " "
                        + HybridData.rawPath(data.fatherSpecies())
        ).toLowerCase(Locale.ROOT).replace("_", "");
    }

    @Unique
    private HeadAnchor dragonhybrids$resolveHeadAnchor(RenderContext<T> context, HybridData data) {
        if (context.renderer() == null) return null;

        PoseStack stack = new PoseStack();
        stack.last().pose().set(context.renderer().modelRenderTranslations());
        stack.last().normal().set(context.renderer().modelRenderNormal());

        Skeleton skel = context.skeleton();
        Bone headBone = null;
        if (skel != null) {
            headBone = skel.getBoneOrNull("head0");
            if (headBone == null) headBone = skel.getBoneOrNull("head");
        }

        if (headBone != null) {
            stack.translate(-headBone.getPosX() / 16.0f, headBone.getPosY() / 16.0f, headBone.getPosZ() / 16.0f);
            stack.translate(headBone.getPivotX() / 16.0f, headBone.getPivotY() / 16.0f, headBone.getPivotZ() / 16.0f);
            if (headBone.getRotZ() != 0.0f) {
                stack.mulPose(new Quaternionf().rotationXYZ(0.0f, 0.0f, headBone.getRotZ()));
            }
            if (headBone.getRotY() != 0.0f) {
                stack.mulPose(new Quaternionf().rotationXYZ(0.0f, headBone.getRotY(), 0.0f));
            }
            if (headBone.getRotX() != 0.0f) {
                stack.mulPose(new Quaternionf().rotationXYZ(headBone.getRotX(), 0.0f, 0.0f));
            }
            float sx = headBone.getScaleX() > 0.0f ? headBone.getScaleX() : 1.0f;
            float sy = headBone.getScaleY() > 0.0f ? headBone.getScaleY() : 1.0f;
            float sz = headBone.getScaleZ() > 0.0f ? headBone.getScaleZ() : 1.0f;
            stack.scale(sx, sy, sz);
            stack.translate(-headBone.getPivotX() / 16.0f, -headBone.getPivotY() / 16.0f, -headBone.getPivotZ() / 16.0f);
        }

        String combined = dragonhybrids$hybridNorm(data);
        boolean isNightmareFury = combined.contains("monstrousnightmare") && combined.contains("nightfury");
        boolean isDeadlyFury = combined.contains("deadlynadder") && combined.contains("nightfury");

        float offsetX = isNightmareFury ? -0.10f : 0.0f;
        float offsetY = isNightmareFury ? 0.58f : (isDeadlyFury ? 0.54f : 0.36f);
        float offsetZ = isNightmareFury ? -0.08f : -0.06f;

        stack.translate(offsetX, offsetY, offsetZ);

        PoseStack.Pose last = stack.last();
        return new HeadAnchor(new Matrix4f(last.pose()), new Matrix3f(last.normal()));
    }

    @Unique
    private static boolean dragonhybrids$isNadderBody(DragonBase dragon, HybridData data) {
        String bodySpec = HybridData.rawPath(dragon.speciesId()).toLowerCase(Locale.ROOT).replace("_", "");
        String resolvedSpec = HybridData.rawPath(data.resolvedSpecies()).toLowerCase(Locale.ROOT).replace("_", "");
        return bodySpec.equals("deadlynadder") || resolvedSpec.equals("deadlynadder");
    }

    @Unique
    private static boolean dragonhybrids$hasNightmareInLineage(HybridData data) {
        return dragonhybrids$hybridNorm(data).contains("monstrousnightmare");
    }

    @Unique
    private static ResourceLocation dragonhybrids$resolveHornTexture(HybridData data) {
        if (dragonhybrids$hasNightmareInLineage(data)) {
            ResourceLocation nightmareTex = CompiledBodies.texture(0, "bookofdragons:monstrousnightmare");
            if (nightmareTex != null) return nightmareTex;
            return ResourceLocation.fromNamespaceAndPath(
                    "bookofdragons",
                    "textures/entity/dragon/monstrousnightmare/monstrousnightmare.png"
            );
        }

        String secondary = data.secondarySpecies();
        ResourceLocation donorTex = (secondary != null && !secondary.isEmpty())
                ? CompiledBodies.texture(0, secondary)
                : null;
        if (donorTex != null) return donorTex;

        String norm = HybridData.rawPath(secondary).toLowerCase(Locale.ROOT).replace("_", "");
        if (norm.isEmpty()) norm = "monstrousnightmare";
        return ResourceLocation.fromNamespaceAndPath(
                "bookofdragons",
                "textures/entity/dragon/" + norm + "/" + norm + ".png"
        );
    }

    @Unique
    private void dragonhybrids$renderHybridHorns(
            RenderContext<T> context,
            DragonBase dragon,
            HybridData data,
            HeadAnchor anchor
    ) {
        if (!data.isHybrid()) return;
        if (dragonhybrids$isNadderBody(dragon, data)) return;
        if (!DRAGONHYBRIDS_HORNS_RENDERED.add(dragon.getId())) return;

        PoseStack headStack = new PoseStack();
        headStack.last().pose().set(anchor.pose());
        headStack.last().normal().set(anchor.normal());

        ResourceLocation hornTex = dragonhybrids$resolveHornTexture(data);
        RenderType hornType = RenderType.entityCutoutNoCull(hornTex);
        VertexConsumer buffer = context.multiBufferSource().getBuffer(hornType);
        int light = context.packedLight();
        int overlay = OverlayTexture.NO_OVERLAY;

        String combined = dragonhybrids$hybridNorm(data);
        boolean isNightmareFury = combined.contains("monstrousnightmare") && combined.contains("nightfury");
        boolean isNightmare = dragonhybrids$hasNightmareInLineage(data);

        float scale = isNightmare ? 1.35f : 1.08f;
        float leftShift = isNightmareFury ? -0.08f : 0.0f;
        float tipHeight = isNightmare ? 0.58f * scale : 0.44f * scale;
        float tipBackZ = isNightmare ? -0.26f * scale : -0.16f * scale;

        dragonhybrids$drawTaperedBox(
                buffer, headStack.last(),
                (-0.16f * scale) + leftShift, 0.0f, 0.0f, 0.065f * scale, 0.065f * scale,
                (-0.24f * scale) + leftShift, tipHeight, tipBackZ, 0.02f * scale, 0.02f * scale,
                1.0f, 1.0f, 1.0f, 1.0f, light, overlay
        );
        dragonhybrids$drawTaperedBox(
                buffer, headStack.last(),
                (0.16f * scale) + leftShift, 0.0f, 0.0f, 0.065f * scale, 0.065f * scale,
                (0.24f * scale) + leftShift, tipHeight, tipBackZ, 0.02f * scale, 0.02f * scale,
                1.0f, 1.0f, 1.0f, 1.0f, light, overlay
        );
    }

    @Unique
    private void dragonhybrids$renderGraftedTail(
            RenderContext<T> context,
            DragonBase dragon,
            HybridData data,
            TailAnchor anchor
    ) {
        String secondarySpecies = data.secondarySpecies();
        Skeleton donorSkeleton = dragonhybrids$getDonorSkeleton(secondarySpecies);
        Bone donorTailRoot = dragonhybrids$findTailRoot(donorSkeleton);

        ResourceLocation donorTex = CompiledBodies.texture(0, secondarySpecies);
        if (donorTex == null) {
            String norm = HybridData.rawPath(secondarySpecies).replace("_", "");
            donorTex = ResourceLocation.fromNamespaceAndPath(
                    "bookofdragons",
                    "textures/entity/dragon/" + norm + "/" + norm + ".png"
            );
        }

        RenderType donorRenderType = RenderType.entityCutoutNoCull(donorTex);
        VertexConsumer donorBuffer = context.multiBufferSource().getBuffer(donorRenderType);

        PoseStack poseStack = context.poseStack();
        VertexConsumer prevConsumer = context.vertexConsumer();
        RenderType prevType = context.renderType();

        poseStack.pushPose();
        DRAGONHYBRIDS_RENDERING_GRAFT.set(true);
        try {
            poseStack.last().pose().set(anchor.pose());
            poseStack.last().normal().set(anchor.normal());

            context.setRenderType(donorRenderType);
            context.setVertexConsumer(donorBuffer);

            if (donorTailRoot != null) {
                dragonhybrids$transferTailPose(context.skeleton(), donorTailRoot, dragon, context.partialTick());
                float dx = (anchor.hostPivotX() - donorTailRoot.getPivotX()) / 16.0f;
                float dy = (anchor.hostPivotY() - donorTailRoot.getPivotY()) / 16.0f;
                float dz = (anchor.hostPivotZ() - donorTailRoot.getPivotZ()) / 16.0f;
                poseStack.translate(dx, dy, dz);
                this.renderRecursively(context, donorTailRoot, false);
            } else {
                dragonhybrids$renderFallbackTailAppendage(poseStack.last(), donorBuffer, dragon, data,
                        context.packedLight(), OverlayTexture.NO_OVERLAY);
            }
        } finally {
            DRAGONHYBRIDS_RENDERING_GRAFT.set(false);
            context.setRenderType(prevType);
            context.setVertexConsumer(prevConsumer);
            poseStack.popPose();
        }
    }

    @Unique
    private static void dragonhybrids$renderFallbackTailAppendage(
            PoseStack.Pose pose,
            VertexConsumer buffer,
            DragonBase dragon,
            HybridData data,
            int light,
            int overlay
    ) {
        String secondaryNorm = HybridData.rawPath(data.secondarySpecies()).replace("_", "");
        int rgb = HybridHelper.speciesColor(data.secondarySpecies());
        float r = ((rgb >> 16) & 0xFF) / 255.0f;
        float g = ((rgb >> 8) & 0xFF) / 255.0f;
        float b = (rgb & 0xFF) / 255.0f;

        float time = (dragon.tickCount + 0.5f) * 0.14f;
        float sway = Mth.sin(time) * 0.08f;
        float lift = Mth.cos(time * 0.85f) * 0.04f;

        int segments = switch (secondaryNorm) {
            case "gronckle", "hobgobbler" -> 4;
            case "whisperingdeath", "hideouszippleback" -> 7;
            default -> 5;
        };
        float baseWidth = switch (secondaryNorm) {
            case "gronckle" -> 0.36f;
            case "terribleterror", "hobgobbler" -> 0.18f;
            default -> 0.26f;
        };
        float segLen = switch (secondaryNorm) {
            case "gronckle", "hobgobbler" -> 0.38f;
            case "whisperingdeath", "hideouszippleback" -> 0.50f;
            default -> 0.45f;
        };

        float curZ = 0.0f;
        float curX = 0.0f;
        float curY = 0.0f;

        for (int i = 0; i < segments; i++) {
            float t = (float) i / (float) segments;
            float nextT = (float) (i + 1) / (float) segments;
            float w0 = baseWidth * (1.0f - t * 0.65f);
            float w1 = baseWidth * (1.0f - nextT * 0.65f);

            float nextX = curX + sway * (i + 1) * 0.35f;
            float nextY = curY + lift * (i + 1) * 0.25f;
            float nextZ = curZ + segLen;

            dragonhybrids$drawTaperedBox(
                    buffer, pose,
                    curX, curY, curZ, w0, w0 * 0.85f,
                    nextX, nextY, nextZ, w1, w1 * 0.85f,
                    r, g, b, 1.0f, light, overlay
            );

            if (secondaryNorm.equals("deadlynadder") && i >= segments - 2) {
                float spikeSpread = w0 * 2.5f;
                dragonhybrids$drawFinQuad(buffer, pose, curX - spikeSpread, curY, curZ, nextX - spikeSpread * 1.35f, nextY + 0.05f, nextZ + 0.18f, 0.04f, r, g, b, light, overlay);
                dragonhybrids$drawFinQuad(buffer, pose, curX + spikeSpread, curY, curZ, nextX + spikeSpread * 1.35f, nextY + 0.05f, nextZ + 0.18f, 0.04f, r, g, b, light, overlay);
            } else if ((secondaryNorm.equals("nightfury") || secondaryNorm.equals("skrill") || secondaryNorm.equals("monstrousnightmare")) && i == segments - 1) {
                dragonhybrids$drawFinQuad(buffer, pose, curX, curY, curZ, nextX - 0.45f, nextY, nextZ + 0.26f, 0.03f, r * 0.85f, g * 0.85f, b * 0.85f, light, overlay);
                dragonhybrids$drawFinQuad(buffer, pose, curX, curY, curZ, nextX + 0.45f, nextY, nextZ + 0.26f, 0.03f, r * 0.85f, g * 0.85f, b * 0.85f, light, overlay);
            } else if (secondaryNorm.equals("gronckle") && i == segments - 1) {
                dragonhybrids$drawTaperedBox(
                        buffer, pose,
                        nextX, nextY, nextZ - 0.05f, w0 * 1.7f, w0 * 1.5f,
                        nextX, nextY, nextZ + 0.36f, w0 * 1.2f, w0 * 1.1f,
                        r * 0.78f, g * 0.78f, b * 0.78f, 1.0f, light, overlay
                );
            } else if (secondaryNorm.equals("hideouszippleback") && i == segments - 1) {
                dragonhybrids$drawTaperedBox(buffer, pose, curX, curY, curZ, w0 * 0.7f, w0 * 0.6f, nextX - 0.28f, nextY, nextZ + 0.36f, 0.05f, 0.05f, r, g, b, 1.0f, light, overlay);
                dragonhybrids$drawTaperedBox(buffer, pose, curX, curY, curZ, w0 * 0.7f, w0 * 0.6f, nextX + 0.28f, nextY, nextZ + 0.36f, 0.05f, 0.05f, r, g, b, 1.0f, light, overlay);
            } else if (secondaryNorm.equals("speedstinger") && i == segments - 1) {
                dragonhybrids$drawTaperedBox(buffer, pose, nextX, nextY, nextZ, w1, w1, nextX, nextY + 0.15f, nextZ + 0.44f, 0.02f, 0.02f, r * 1.1f, g * 0.9f, b * 0.7f, 1.0f, light, overlay);
            }

            curX = nextX;
            curY = nextY;
            curZ = nextZ;
        }
    }

    @Unique
    private static Skeleton dragonhybrids$getDonorSkeleton(String speciesId) {
        if (speciesId == null || speciesId.isEmpty()) return null;
        return DRAGONHYBRIDS_DONOR_SKELETONS.computeIfAbsent(speciesId, id -> {
            CompiledBodies.Body body = CompiledBodies.of(id);
            return (body != null && body.rig() != null) ? new Skeleton(body.rig()) : null;
        });
    }

    @Unique
    private static Bone dragonhybrids$findTailRoot(Skeleton skeleton) {
        if (skeleton == null) return null;
        Bone b = skeleton.getBoneOrNull("tail");
        if (b != null) return b;
        b = skeleton.getBoneOrNull("tail1");
        if (b != null) return b;
        for (Bone candidate : skeleton.getBonesByName().values()) {
            String name = candidate.getName() != null ? candidate.getName().toLowerCase(Locale.ROOT) : "";
            if (name.contains("tail")) {
                Bone parent = candidate.getParent();
                String parentName = (parent != null && parent.getName() != null)
                        ? parent.getName().toLowerCase(Locale.ROOT)
                        : "";
                if (!parentName.contains("tail")) {
                    return candidate;
                }
            }
        }
        return null;
    }

    @Unique
    private static void dragonhybrids$transferTailPose(
            Skeleton hostSkeleton,
            Bone donorRoot,
            DragonBase dragon,
            float partialTick
    ) {
        List<Bone> hostChain = dragonhybrids$collectTailChain(dragonhybrids$findTailRoot(hostSkeleton));
        List<Bone> donorChain = dragonhybrids$collectTailChain(donorRoot);

        float time = (dragon.tickCount + partialTick) * 0.14f;
        float idleSway = Mth.sin(time) * 0.05f;
        float idlePitch = Mth.cos(time * 0.85f) * 0.03f;

        for (int i = 0; i < donorChain.size(); i++) {
            Bone donorBone = donorChain.get(i);
            if (!hostChain.isEmpty()) {
                float normIdx = donorChain.size() == 1
                        ? 0.0f
                        : (float) i / (float) (donorChain.size() - 1);
                int hostIdx = Math.min(hostChain.size() - 1, Math.round(normIdx * (hostChain.size() - 1)));
                Bone hostBone = hostChain.get(hostIdx);

                donorBone.setRotX(hostBone.getRotX());
                donorBone.setRotY(hostBone.getRotY());
                donorBone.setRotZ(hostBone.getRotZ());
            } else {
                donorBone.setRotX(idlePitch * (i + 1) * 0.35f);
                donorBone.setRotY(idleSway * (i + 1) * 0.45f);
                donorBone.setRotZ(0.0f);
            }
            donorBone.setPosX(0.0f);
            donorBone.setPosY(0.0f);
            donorBone.setPosZ(0.0f);
            donorBone.setScaleX(1.0f);
            donorBone.setScaleY(1.0f);
            donorBone.setScaleZ(1.0f);
        }
    }

    @Unique
    private static List<Bone> dragonhybrids$collectTailChain(Bone root) {
        List<Bone> chain = new ArrayList<>();
        if (root == null) return chain;
        collectTailRecursive(root, chain);
        return chain;
    }

    @Unique
    private static void collectTailRecursive(Bone current, List<Bone> out) {
        out.add(current);
        for (Bone child : current.getChildBones()) {
            String name = child.getName() != null ? child.getName().toLowerCase(Locale.ROOT) : "";
            if (name.contains("tail")) {
                collectTailRecursive(child, out);
            }
        }
    }

    @Unique
    private static void dragonhybrids$drawTaperedBox(
            VertexConsumer buf, PoseStack.Pose pose,
            float x0, float y0, float z0, float hw0, float hh0,
            float x1, float y1, float z1, float hw1, float hh1,
            float r, float g, float b, float a, int light, int overlay
    ) {
        dragonhybrids$quad(buf, pose,
                x0 - hw0, y0 + hh0, z0,
                x0 + hw0, y0 + hh0, z0,
                x1 + hw1, y1 + hh1, z1,
                x1 - hw1, y1 + hh1, z1,
                0.0f, 1.0f, 0.0f, r, g, b, a, light, overlay);
        dragonhybrids$quad(buf, pose,
                x0 - hw0, y0 - hh0, z0,
                x1 - hw1, y1 - hh1, z1,
                x1 + hw1, y1 - hh1, z1,
                x0 + hw0, y0 - hh0, z0,
                0.0f, -1.0f, 0.0f, r * 0.85f, g * 0.85f, b * 0.85f, a, light, overlay);
        dragonhybrids$quad(buf, pose,
                x0 - hw0, y0 - hh0, z0,
                x0 - hw0, y0 + hh0, z0,
                x1 - hw1, y1 + hh1, z1,
                x1 - hw1, y1 - hh1, z1,
                -1.0f, 0.0f, 0.0f, r * 0.92f, g * 0.92f, b * 0.92f, a, light, overlay);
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
    private void dragonhybrids$resetHybridTintAndEchoBones(RenderContext<T> context, boolean reRender, CallbackInfo ci) {
        if (context.animatable() instanceof DragonBase dragon) {
            List<BonePoseSnapshot> prev = DRAGONHYBRIDS_ECHO_BONE_SNAPSHOTS.remove(dragon.getId());
            if (prev != null) {
                for (BonePoseSnapshot snap : prev) {
                    snap.bone().setRotX(snap.rotX());
                    snap.bone().setRotY(snap.rotY());
                    snap.bone().setRotZ(snap.rotZ());
                    snap.bone().setScaleX(snap.scaleX());
                    snap.bone().setScaleY(snap.scaleY());
                    snap.bone().setScaleZ(snap.scaleZ());
                }
            }

            HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
            if (data.isHybrid()) {
                context.setColor(1.0f, 1.0f, 1.0f, 1.0f);
            }
        }
    }

    @Unique
    private static final ThreadLocal<Integer> DRAGONHYBRIDS_SNIFF_POSE_DEPTH = ThreadLocal.withInitial(() -> 0);

    @Inject(
            method = "renderRecursively(Lnet/magister/liberanimalium/render/RenderContext;Lnet/magister/liberanimalium/anim/core/rig/Bone;Z)V",
            at = @At("HEAD")
    )
    private void dragonhybrids$pushNadderSniffBonePose(RenderContext<T> context, Bone bone, boolean isReRender, CallbackInfo ci) {
        if (isReRender || !(context.animatable() instanceof DragonBase dragon) || context.poseStack() == null) return;
        float progress = NadderScentClientRenderer.getSniffAnimProgress(dragon.getId(), dragon.level().getGameTime(), context.partialTick());
        if (progress < 0.0f || bone == null || bone.getName() == null) return;

        String name = bone.getName().toLowerCase(Locale.ROOT);
        float time = (dragon.tickCount + context.partialTick());
        float activeFade = Mth.clamp(Mth.sin(Math.min(1.0f, progress * 12.0f) * Mth.HALF_PI), 0.0f, 1.0f);

        if (name.equals("head0") || name.equals("head")) {
            // Upward sniffing pitch + rhythmic side-to-side scent-sampling sweep
            float sniffPitch = (-0.22f + 0.07f * Mth.sin(time * 0.55f)) * activeFade;
            float sniffYaw = (0.16f * Mth.sin(time * 0.22f)) * activeFade;
            context.poseStack().pushPose();
            context.poseStack().mulPose(com.mojang.math.Axis.XP.rotation(sniffPitch));
            context.poseStack().mulPose(com.mojang.math.Axis.YP.rotation(sniffYaw));
            DRAGONHYBRIDS_SNIFF_POSE_DEPTH.set(DRAGONHYBRIDS_SNIFF_POSE_DEPTH.get() + 1);
        } else if (name.contains("neck")) {
            float neckReach = (-0.08f + 0.03f * Mth.sin(time * 0.45f)) * activeFade;
            context.poseStack().pushPose();
            context.poseStack().mulPose(com.mojang.math.Axis.XP.rotation(neckReach));
            DRAGONHYBRIDS_SNIFF_POSE_DEPTH.set(DRAGONHYBRIDS_SNIFF_POSE_DEPTH.get() + 1);
        } else if (name.contains("jaw") || name.contains("mandible")) {
            float sniffTwitch = (0.11f * Math.max(0.0f, Mth.sin(time * 0.75f))) * activeFade;
            context.poseStack().pushPose();
            context.poseStack().mulPose(com.mojang.math.Axis.XP.rotation(sniffTwitch));
            DRAGONHYBRIDS_SNIFF_POSE_DEPTH.set(DRAGONHYBRIDS_SNIFF_POSE_DEPTH.get() + 1);
        }
    }

    @Inject(
            method = "renderRecursively(Lnet/magister/liberanimalium/render/RenderContext;Lnet/magister/liberanimalium/anim/core/rig/Bone;Z)V",
            at = @At("RETURN")
    )
    private void dragonhybrids$popNadderSniffBonePose(RenderContext<T> context, Bone bone, boolean isReRender, CallbackInfo ci) {
        int depth = DRAGONHYBRIDS_SNIFF_POSE_DEPTH.get();
        if (depth > 0 && !isReRender && context.animatable() instanceof DragonBase dragon && bone != null && bone.getName() != null) {
            float progress = NadderScentClientRenderer.getSniffAnimProgress(dragon.getId(), dragon.level().getGameTime(), context.partialTick());
            String name = bone.getName().toLowerCase(Locale.ROOT);
            if (progress >= 0.0f && (name.equals("head0") || name.equals("head") || name.contains("neck") || name.contains("jaw") || name.contains("mandible"))) {
                DRAGONHYBRIDS_SNIFF_POSE_DEPTH.set(depth - 1);
                if (context.poseStack() != null) {
                    context.poseStack().popPose();
                }
            }
        }
    }
}
