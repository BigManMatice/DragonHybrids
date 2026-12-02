package com.dragonhybrids.mixin.client;

import com.dragonhybrids.client.ClientHybridCache;
import net.magister.bookofdragons.client.gui.book.spread.DragonListSpread;
import net.magister.bookofdragons.network.message.SyncTamedDragonsMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = DragonListSpread.class, remap = false)
public abstract class DragonListSpreadMixin {

    @Redirect(
            method = "card",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/network/chat/Component;translatable(Ljava/lang/String;)Lnet/minecraft/network/chat/MutableComponent;"
            )
    )
    private static MutableComponent dragonhybrids$replaceCardSpeciesLabel(
            String key,
            SyncTamedDragonsMessage.TamedDragonRecord record
    ) {
        if (key != null && key.startsWith("entity.") && record != null) {
            String hybridName = ClientHybridCache.get(record.uuid());
            if (hybridName != null) {
                return Component.literal(hybridName);
            }
        }
        return Component.translatable(key);
    }
}