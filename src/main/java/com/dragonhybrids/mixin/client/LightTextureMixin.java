package com.dragonhybrids.mixin.client;

import com.dragonhybrids.client.CaveEchoClientRenderer;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightTexture.class)
public abstract class LightTextureMixin {

    @Shadow
    @Final
    private NativeImage lightPixels;

    @Inject(
            method = "updateLightTexture",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/texture/DynamicTexture;upload()V"
            )
    )
    private void dragonhybrids$applyReverseBlindnessEchoLightmap(float partialTicks, CallbackInfo ci) {
        float strength = CaveEchoClientRenderer.getReverseBlindnessStrength(partialTicks);
        if (strength <= 0.01f || this.lightPixels == null) {
            return;
        }

        // Lift dark lightmap pixels into crisp purple/cyan visibility so every dark cave block and hole is readable
        for (int sky = 0; sky < 16; sky++) {
            for (int block = 0; block < 16; block++) {
                int abgr = this.lightPixels.getPixelRGBA(block, sky);
                int a = FastColor.ABGR32.alpha(abgr);
                int r = FastColor.ABGR32.red(abgr);
                int g = FastColor.ABGR32.green(abgr);
                int b = FastColor.ABGR32.blue(abgr);

                float darkness = 1.0f - (Math.max(block, sky) / 15.0f);
                float boost = strength * (0.55f + 0.45f * darkness);

                // Blend purple (#A855F7) and cyan (#00F5FF) across light levels
                float cyanFactor = (block + sky) / 30.0f;
                int targetR = (int) Mth.lerp(cyanFactor, 175.0f, 95.0f);
                int targetG = (int) Mth.lerp(cyanFactor, 120.0f, 235.0f);
                int targetB = (int) Mth.lerp(cyanFactor, 250.0f, 255.0f);

                int outR = Mth.clamp((int) Mth.lerp(boost, r, Math.max(r, targetR)), 0, 255);
                int outG = Mth.clamp((int) Mth.lerp(boost, g, Math.max(g, targetG)), 0, 255);
                int outB = Mth.clamp((int) Mth.lerp(boost, b, Math.max(b, targetB)), 0, 255);

                this.lightPixels.setPixelRGBA(block, sky, FastColor.ABGR32.color(a, outB, outG, outR));
            }
        }
    }
}