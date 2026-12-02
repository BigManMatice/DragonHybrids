package com.dragonhybrids.mixin.client;

import com.dragonhybrids.client.ClientHybridCache;
import net.dragonbond.client.BondScreen;
import net.dragonbond.network.MenuData;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = BondScreen.class, remap = false)
public abstract class BondScreenMixin {

    @Inject(method = "renderDragon", at = @At("HEAD"))
    private void dragonhybrids$pushDragonContext(GuiGraphics graphics, MenuData.Dragon dragon, int mouseX, int mouseY, CallbackInfo ci) {
        ClientHybridCache.setContextDragon(dragon != null ? dragon.id() : null);
    }

    @Inject(method = "renderDragon", at = @At("RETURN"))
    private void dragonhybrids$popDragonContext(GuiGraphics graphics, MenuData.Dragon dragon, int mouseX, int mouseY, CallbackInfo ci) {
        ClientHybridCache.setContextDragon(null);
    }

    @Inject(method = "speciesName", at = @At("HEAD"), cancellable = true)
    private static void dragonhybrids$overrideHybridSpeciesName(String species, CallbackInfoReturnable<Component> cir) {
        String hybridName = ClientHybridCache.get(ClientHybridCache.getContextDragon());
        if (hybridName != null) {
            cir.setReturnValue(Component.literal(hybridName));
        }
    }
}