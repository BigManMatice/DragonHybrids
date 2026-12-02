package com.dragonhybrids.mixin.client;

import com.dragonhybrids.client.ClientHybridCache;
import net.dragonbond.client.BondScreen;
import net.dragonbond.network.MenuData;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

@Mixin(value = BondScreen.class, remap = false)
public abstract class BondScreenMixin {

    @Inject(method = "renderLeft", at = @At("RETURN"), require = 0)
    private void dragonhybrids$clearLeftDragonContext(GuiGraphics graphics, int mouseX, int mouseY, CallbackInfo ci) {
        ClientHybridCache.setContextDragon(null);
    }

    @Redirect(
            method = "renderLeft",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/dragonbond/network/MenuData$Dragon;id()Ljava/util/UUID;"
            ),
            require = 0
    )
    private UUID dragonhybrids$captureLeftListDragon(MenuData.Dragon dragon) {
        UUID id = dragon.id();
        ClientHybridCache.setContextDragon(id);
        return id;
    }

    @Redirect(
            method = "renderLeft",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;blit(Lnet/minecraft/resources/ResourceLocation;IIIIFFIIII)V"
            ),
            require = 0
    )
    private void dragonhybrids$tintLeftListHeadIcon(
            GuiGraphics graphics, ResourceLocation texture,
            int x, int y, int width, int height,
            float uOffset, float vOffset, int uWidth, int vHeight, int textureWidth, int textureHeight
    ) {
        ClientHybridCache.applyPortraitTint(ClientHybridCache.getContextDragon());
        graphics.blit(texture, x, y, width, height, uOffset, vOffset, uWidth, vHeight, textureWidth, textureHeight);
        ClientHybridCache.resetPortraitTint();
    }

    @Inject(method = "renderDragon", at = @At("HEAD"))
    private void dragonhybrids$pushDragonContext(GuiGraphics graphics, MenuData.Dragon dragon, int mouseX, int mouseY, CallbackInfo ci) {
        ClientHybridCache.setContextDragon(dragon != null ? dragon.id() : null);
    }

    @Inject(method = "renderDragon", at = @At("RETURN"))
    private void dragonhybrids$popDragonContext(GuiGraphics graphics, MenuData.Dragon dragon, int mouseX, int mouseY, CallbackInfo ci) {
        ClientHybridCache.setContextDragon(null);
    }

    @Redirect(
            method = "renderDragon",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;blit(Lnet/minecraft/resources/ResourceLocation;IIIIFFIIII)V"
            )
    )
    private void dragonhybrids$tintSelectedHeadIcon(
            GuiGraphics graphics, ResourceLocation texture,
            int x, int y, int width, int height,
            float uOffset, float vOffset, int uWidth, int vHeight, int textureWidth, int textureHeight
    ) {
        ClientHybridCache.applyPortraitTint(ClientHybridCache.getContextDragon());
        graphics.blit(texture, x, y, width, height, uOffset, vOffset, uWidth, vHeight, textureWidth, textureHeight);
        ClientHybridCache.resetPortraitTint();
    }

    @Inject(method = "speciesName", at = @At("HEAD"), cancellable = true)
    private static void dragonhybrids$overrideHybridSpeciesName(String species, CallbackInfoReturnable<Component> cir) {
        String hybridName = ClientHybridCache.get(ClientHybridCache.getContextDragon());
        if (hybridName != null) {
            cir.setReturnValue(Component.literal(hybridName));
        }
    }
}