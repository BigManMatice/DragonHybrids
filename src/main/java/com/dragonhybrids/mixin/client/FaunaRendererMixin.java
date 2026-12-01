package com.dragonhybrids.mixin.client;

import com.dragonhybrids.config.ModConfig;
import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import com.dragonhybrids.util.HybridHelper;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.magister.liberanimalium.chassis.FaunaBase;
import net.magister.liberanimalium.render.FaunaRenderer;
import net.magister.liberanimalium.render.RenderContext;
import net.magister.liberanimalium.render.gpu.GpuSkin;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = FaunaRenderer.class, remap = false)
public abstract class FaunaRendererMixin<T extends FaunaBase> {

    /**
     * Forces CPU skeleton rendering for hybrid dragons so RenderContext RGB tinting
     * (and future per-bone wing/tail swapping) is applied instead of bypassed by GPU skinning.
     */
    @Inject(method = "wantsGpu", at = @At("HEAD"), cancellable = true)
    private void dragonhybrids$disableGpuForHybrids(
            RenderContext<T> context,
            boolean reRender,
            CallbackInfoReturnable<GpuSkin.Decline> cir
    ) {
        if (context.animatable() instanceof DragonBase dragon) {
            HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
            if (data.isHybrid() && ModConfig.ENABLE_TINT_BLENDING.get()) {
                cir.setReturnValue(GpuSkin.Decline.RE_RENDER);
            }
        }
    }

    /**
     * Applies a vivid blended tint + subtle two-parent iridescent shimmer so hybrids
     * are immediately distinguishable from purebreds.
     */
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
        float pulse = 0.25f + 0.25f * Mth.sin(time); // 0.0 to 0.5 iridescent shift toward second parent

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