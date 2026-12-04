package com.dragonhybrids.network;

import com.dragonhybrids.DragonHybridsMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ToggleCaveLanternPayload(int targetEntityId, boolean shoulderPerchRequest) implements CustomPacketPayload {
    public static final Type<ToggleCaveLanternPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(DragonHybridsMod.MOD_ID, "toggle_cave_lantern"));

    public static final StreamCodec<FriendlyByteBuf, ToggleCaveLanternPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeVarInt(payload.targetEntityId());
                buf.writeBoolean(payload.shoulderPerchRequest());
            },
            buf -> new ToggleCaveLanternPayload(buf.readVarInt(), buf.readBoolean())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
