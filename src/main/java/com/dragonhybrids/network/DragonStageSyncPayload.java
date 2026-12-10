package com.dragonhybrids.network;

import com.dragonhybrids.client.ClientDragonStageCache;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record DragonStageSyncPayload(int entityId, int stage, int growthXp) implements CustomPacketPayload {

    public static final Type<DragonStageSyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("dragonhybrids", "dragon_stage_sync"));

    public static final StreamCodec<ByteBuf, DragonStageSyncPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, DragonStageSyncPayload::entityId,
            ByteBufCodecs.VAR_INT, DragonStageSyncPayload::stage,
            ByteBufCodecs.VAR_INT, DragonStageSyncPayload::growthXp,
            DragonStageSyncPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(DragonStageSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ClientDragonStageCache.update(payload.entityId(), payload.stage(), payload.growthXp()));
    }
}