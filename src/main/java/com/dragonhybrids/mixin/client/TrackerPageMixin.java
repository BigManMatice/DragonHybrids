package com.dragonhybrids.mixin.client;

import com.dragonhybrids.client.ClientHybridCache;
import net.dragonbond.network.TrackerData;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(targets = "net.dragonbond.client.TrackerPage", remap = false)
public abstract class TrackerPageMixin {

    @Inject(method = "renderEntry", at = @At("HEAD"))
    private void dragonhybrids$pushTrackerContext(
            GuiGraphics graphics, Font font, TrackerData.Entry entry,
            int x, int y, int mouseX, int mouseY, float partialTick,
            CallbackInfoReturnable<List<Component>> cir
    ) {
        ClientHybridCache.setContextDragon(entry != null ? entry.id() : null);
    }

    @Inject(method = "renderEntry", at = @At("RETURN"))
    private void dragonhybrids$popTrackerContext(
            GuiGraphics graphics, Font font, TrackerData.Entry entry,
            int x, int y, int mouseX, int mouseY, float partialTick,
            CallbackInfoReturnable<List<Component>> cir
    ) {
        ClientHybridCache.setContextDragon(null);
    }
}