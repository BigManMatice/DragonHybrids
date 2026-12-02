package com.dragonhybrids.mixin.client;

import com.dragonhybrids.client.ClientHybridCache;
import net.magister.bookofdragons.network.message.SyncTamedDragonsMessage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

@Mixin(value = SyncTamedDragonsMessage.TamedDragonRecord.class, remap = false)
public abstract class TamedDragonRecordMixin {

    @Shadow @Final private UUID uuid;
    @Shadow @Final private String type;

    @Inject(method = "displayName", at = @At("RETURN"), cancellable = true)
    private void dragonhybrids$useHybridDefaultAlbumName(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(ClientHybridCache.resolveJournalDisplayName(this.uuid, cir.getReturnValue(), this.type));
    }
}