package com.dragonhybrids.network;

import com.dragonhybrids.DragonHybridsMod;
import com.dragonhybrids.client.NadderScentClientRenderer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record NadderScentTrailPayload(
        int dragonId,
        int targetEntityId,
        double targetX,
        double targetY,
        double targetZ,
        String category,
        int durationTicks,
        boolean active
) implements CustomPacketPayload {

    public static final Type<NadderScentTrailPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(DragonHybridsMod.MOD_ID, "nadder_scent_trail"));

    public static final StreamCodec<FriendlyByteBuf, NadderScentTrailPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeVarInt(payload.dragonId());
                buf.writeVarInt(payload.targetEntityId());
                buf.writeDouble(payload.targetX());
                buf.writeDouble(payload.targetY());
                buf.writeDouble(payload.targetZ());
                buf.writeUtf(payload.category() == null ? "item" : payload.category(), 32);
                buf.writeVarInt(payload.durationTicks());
                buf.writeBoolean(payload.active());
            },
            buf -> new NadderScentTrailPayload(
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readUtf(32),
                    buf.readVarInt(),
                    buf.readBoolean()
            )
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(NadderScentTrailPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!payload.active()) {
                NadderScentClientRenderer.clearTrail(payload.dragonId());
            } else {
                NadderScentClientRenderer.onScentTrailUpdate(
                        payload.dragonId(),
                        payload.targetEntityId(),
                        payload.targetX(),
                        payload.targetY(),
                        payload.targetZ(),
                        payload.category(),
                        payload.durationTicks()
                );
            }
        });
    }
}