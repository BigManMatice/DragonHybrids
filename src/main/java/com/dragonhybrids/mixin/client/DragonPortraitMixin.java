package com.dragonhybrids.mixin.client;

import com.dragonhybrids.client.ClientHybridCache;
import net.magister.bookofdragons.client.gui.book.DragonPortrait;
import net.magister.bookofdragons.entity.data.DragonType;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

@Mixin(value = DragonPortrait.class, remap = false)
public abstract class DragonPortraitMixin {

    @Inject(method = "draw", at = @At("HEAD"))
    private static void dragonhybrids$applyPortraitTint(
            GuiGraphics graphics, UUID uuid, DragonType type, CompoundTag tag,
            int x, int y, int width, int height, CallbackInfo ci
    ) {
        ClientHybridCache.applyPortraitTint(uuid);
    }

    @Inject(method = "draw", at = @At("RETURN"))
    private static void dragonhybrids$resetPortraitTint(
            GuiGraphics graphics, UUID uuid, DragonType type, CompoundTag tag,
            int x, int y, int width, int height, CallbackInfo ci
    ) {
        ClientHybridCache.resetPortraitTint();
    }
}