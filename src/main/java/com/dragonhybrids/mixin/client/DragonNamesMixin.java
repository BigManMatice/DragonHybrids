package com.dragonhybrids.mixin.client;

import com.dragonhybrids.client.ClientHybridCache;
import net.magister.bookofdragons.entity.data.DragonNames;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

@Mixin(value = DragonNames.class, remap = false)
public abstract class DragonNamesMixin {

    @Inject(method = "shown", at = @At("HEAD"), cancellable = true)
    private static void dragonhybrids$overrideShownHybridName(String rawName, CallbackInfoReturnable<Component> cir) {
        UUID uuid = ClientHybridCache.getContextDragon();
        if (uuid != null && ClientHybridCache.get(uuid) != null) {
            String resolved = ClientHybridCache.resolveJournalDisplayName(uuid, rawName, null);
            if (resolved != null && !resolved.equals(rawName)) {
                cir.setReturnValue(Component.literal(resolved));
            }
        }
    }
}