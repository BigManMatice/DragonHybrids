package com.dragonhybrids.mixin.client;

import com.dragonhybrids.client.ClientHybridCache;
import net.magister.bookofdragons.client.gui.book.spread.DragonPageSpread;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.UUID;

@Mixin(value = DragonPageSpread.class, remap = false)
public abstract class DragonPageSpreadMixin {

    @Shadow
    @Final
    private UUID dragon;

    @Redirect(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/network/chat/Component;translatable(Ljava/lang/String;)Lnet/minecraft/network/chat/MutableComponent;"
            )
    )
    private MutableComponent dragonhybrids$replacePageSpeciesLabel(String key) {
        if (key != null && key.startsWith("entity.")) {
            String hybridName = ClientHybridCache.get(this.dragon);
            if (hybridName != null) {
                return Component.literal(hybridName);
            }
        }
        return Component.translatable(key);
    }
}