package com.dragonhybrids.network;

import com.dragonhybrids.DragonHybridsMod;
import com.dragonhybrids.data.DragonArmorData;
import com.dragonhybrids.data.HybridAttachments;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record SyncDragonArmorPayload(int entityId, DragonArmorData armor) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<SyncDragonArmorPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(DragonHybridsMod.MOD_ID, "sync_dragon_armor"));

    public static final StreamCodec<FriendlyByteBuf, SyncDragonArmorPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public SyncDragonArmorPayload decode(FriendlyByteBuf buf) {
            return new SyncDragonArmorPayload(buf.readVarInt(), DragonArmorData.STREAM_CODEC.decode(buf));
        }

        @Override
        public void encode(FriendlyByteBuf buf, SyncDragonArmorPayload value) {
            buf.writeVarInt(value.entityId());
            DragonArmorData.STREAM_CODEC.encode(buf, value.armor());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(SyncDragonArmorPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() != null && context.player().level() != null) {
                Entity entity = context.player().level().getEntity(payload.entityId());
                if (entity != null) {
                    entity.setData(HybridAttachments.DRAGON_ARMOR, payload.armor());
                }
            }
        });
    }
}