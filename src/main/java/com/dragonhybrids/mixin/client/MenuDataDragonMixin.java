package com.dragonhybrids.mixin.client;

import com.dragonhybrids.client.ClientHybridCache;
import net.dragonbond.network.MenuData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

@Mixin(value = MenuData.Dragon.class, remap = false)
public abstract class MenuDataDragonMixin {

    @Shadow @Final private UUID id;
    @Shadow @Final private String species;

    @Inject(method = "name", at = @At("RETURN"), cancellable = true)
    private void dragonhybrids$useHybridDefaultName(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(ClientHybridCache.resolveJournalDisplayName(this.id, cir.getReturnValue(), this.species));
    }
}