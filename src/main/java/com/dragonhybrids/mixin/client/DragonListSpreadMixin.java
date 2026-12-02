package com.dragonhybrids.mixin.client;

import com.dragonhybrids.client.ClientHybridCache;
import net.magister.bookofdragons.client.gui.book.spread.DragonListSpread;
import net.magister.bookofdragons.network.message.SyncTamedDragonsMessage;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(value = DragonListSpread.class, remap = false)
public abstract class DragonListSpreadMixin {

    @Inject(method = "page", at = @At("RETURN"))
    private void dragonhybrids$clearPageContext(
            GuiGraphics graphics, net.minecraft.client.gui.Font font, String key,
            List<SyncTamedDragonsMessage.TamedDragonRecord> list,
            int offset, int left, int top, int mouseX, int mouseY, CallbackInfo ci
    ) {
        ClientHybridCache.setContextDragon(null);
    }

    @Redirect(
            method = "page",
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/util/List;get(I)Ljava/lang/Object;"
            )
    )
    private Object dragonhybrids$captureRowDragon(List<?> list, int index) {
        Object item = list.get(index);
        if (item instanceof SyncTamedDragonsMessage.TamedDragonRecord record) {
            ClientHybridCache.setContextDragon(record.uuid());
        }
        return item;
    }

    @Redirect(
            method = "page",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;blit(Lnet/minecraft/resources/ResourceLocation;IIIIFFIIII)V"
            )
    )
    private void dragonhybrids$tintAlbumHeadIcon(
            GuiGraphics graphics, ResourceLocation texture,
            int x, int y, int width, int height,
            float uOffset, float vOffset, int uWidth, int vHeight, int textureWidth, int textureHeight
    ) {
        ClientHybridCache.applyPortraitTint(ClientHybridCache.getContextDragon());
        graphics.blit(texture, x, y, width, height, uOffset, vOffset, uWidth, vHeight, textureWidth, textureHeight);
        ClientHybridCache.resetPortraitTint();
    }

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