package com.dragonhybrids.mixin.client;



import com.dragonhybrids.client.NadderScentClientRenderer;
import net.magister.liberanimalium.anim.core.rig.Bone;
import com.dragonhybrids.client.render.BonePoseSnapshot;
import com.dragonhybrids.client.render.DragonArmorVisuals;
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
            if (DragonArmorVisuals.hasVisibleArmor(dragon)) {
                cir.setReturnValue(GpuSkin.Decline.RE_RENDER);
                return;
            }
            if (NadderScentClientRenderer.getSniffAnimProgress(dragon.getId(), dragon.level().getGameTime(), context.partialTick()) >= 0.0f) {
                cir.setReturnValue(GpuSkin.Decline.RE_RENDER);
                return;
}
}
}
}
