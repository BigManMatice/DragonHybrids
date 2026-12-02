package com.dragonhybrids.mixin.client;

import com.dragonhybrids.client.ClientHybridCache;
import net.magister.bookofdragons.network.message.DragonPageMessage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

@Mixin(value = DragonPageMessage.Page.class, remap = false)
public abstract class DragonPageMessageMixin {

    @Shadow @Final private UUID uuid;
    @Shadow @Final private String type;

    @Inject(method = "name", at = @At("RETURN"), cancellable = true)
    private void dragonhybrids$useHybridDefaultPageName(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(ClientHybridCache.resolveJournalDisplayName(this.uuid, cir.getReturnValue(), this.type));
    }
}