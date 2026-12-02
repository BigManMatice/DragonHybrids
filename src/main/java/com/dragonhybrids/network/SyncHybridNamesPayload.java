package com.dragonhybrids.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public record SyncHybridNamesPayload(Map<UUID, String> entries) implements CustomPacketPayload {
    public static final Type<SyncHybridNamesPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("dragonhybrids", "sync_hybrid_names"));

    public static final StreamCodec<ByteBuf, SyncHybridNamesPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.map(HashMap::new, UUIDUtil.STREAM_CODEC, ByteBufCodecs.STRING_UTF8),
            SyncHybridNamesPayload::entries,
            SyncHybridNamesPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}