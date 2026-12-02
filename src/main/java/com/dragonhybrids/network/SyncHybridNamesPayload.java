package com.dragonhybrids.network;

import com.dragonhybrids.data.HybridNameRegistry;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public record SyncHybridNamesPayload(Map<UUID, HybridNameRegistry.Entry> entries) implements CustomPacketPayload {
    public static final Type<SyncHybridNamesPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("dragonhybrids", "sync_hybrid_names"));

    private static final StreamCodec<ByteBuf, HybridNameRegistry.Entry> ENTRY_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, HybridNameRegistry.Entry::speciesName,
            ByteBufCodecs.INT, HybridNameRegistry.Entry::tintRgb,
            HybridNameRegistry.Entry::new
    );

    public static final StreamCodec<ByteBuf, SyncHybridNamesPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.map(HashMap::new, UUIDUtil.STREAM_CODEC, ENTRY_CODEC),
            SyncHybridNamesPayload::entries,
            SyncHybridNamesPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}