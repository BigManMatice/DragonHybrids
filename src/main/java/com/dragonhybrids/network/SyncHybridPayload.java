package com.dragonhybrids.network;

import com.dragonhybrids.DragonHybridsMod;
import com.dragonhybrids.data.HybridData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record SyncHybridPayload(int entityId, HybridData data) implements CustomPacketPayload {
    public static final Type<SyncHybridPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(DragonHybridsMod.MOD_ID, "sync_hybrid"));

    public static final StreamCodec<FriendlyByteBuf, SyncHybridPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SyncHybridPayload::entityId,
            HybridData.STREAM_CODEC, SyncHybridPayload::data,
            SyncHybridPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
