package com.dragonhybrids.network;

import com.dragonhybrids.DragonHybridsMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ToggleGronckleBorePayload(int targetEntityId) implements CustomPacketPayload {
    public static final Type<ToggleGronckleBorePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(DragonHybridsMod.MOD_ID, "toggle_gronckle_bore"));

    public static final StreamCodec<FriendlyByteBuf, ToggleGronckleBorePayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> buf.writeVarInt(payload.targetEntityId()),
            buf -> new ToggleGronckleBorePayload(buf.readVarInt())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}