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
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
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
    private final Map<Rig, Skeleton> dragonhybrids$coatSkeletons = new WeakHashMap<>();

    @Inject(method = "wantsGpu", at = @At("HEAD"), cancellable = true)
    private void dragonhybrids$disableGpuForHybrids(
            RenderContext<T> context,
            boolean reRender,
            CallbackInfoReturnable<GpuSkin.Decline> cir
    ) {
        if (context.animatable() instanceof DragonBase dragon) {
            HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
            if (data.isHybrid() && (ModConfig.ENABLE_TINT_BLENDING.get() || data.activeVisualState() != HybridData.VISUAL_NONE)) {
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
        if (!ModConfig.ENABLE_TINT_BLENDING.get()) return;

        HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
        if (!data.isHybrid()) return;

        int baseRgb = data.blendTintRgb();
        int secondaryRgb = HybridHelper.speciesColor(
                data.resolvedSpecies().equals(data.motherSpecies()) ? data.fatherSpecies() : data.motherSpecies()
        );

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

    @Inject(
            method = "applyLayers(Lnet/magister/liberanimalium/render/RenderContext;)V",
            at = @At("TAIL")
    )
    private void dragonhybrids$renderHybridImmolationLayer(RenderContext<T> context, CallbackInfo ci) {
        if (!(context.animatable() instanceof DragonBase dragon)) return;
        if (dragon instanceof MonstrousnightmareEntity) return;

        HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
        if (!data.isHybrid() || data.activeVisualState() != HybridData.VISUAL_IMMOLATION) {
            DRAGONHYBRIDS_LAST_FLAME_TICK.remove(dragon.getId());
            return;
        }

        RenderType fireLayerType = RenderType.entityTranslucentEmissive(DRAGONHYBRIDS_COAT_TEXTURE);
        VertexConsumer fireBuffer = context.multiBufferSource().getBuffer(fireLayerType);
        int fullBright = 15728880;
        int overlay = context.packedOverlay();

        // 1. Render glowing emissive fire-coat overlay across the dragon's wing membranes
        WornMembranes.draw(context, DRAGONHYBRIDS_WINGS, 0.0625f, fireBuffer, fullBright, overlay);

        // 2. If this species has a worn coat model, render it too; otherwise emit flames directly from body & wings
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

        // 3. Emit rising NIGHTMARE_JACKET_FLAME particles across the hybrid's wing membranes & body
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
                // Spawn jacket flames across body bounding box for non-Nightmare skeletons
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