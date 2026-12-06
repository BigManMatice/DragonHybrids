package com.dragonhybrids.network;

import com.dragonhybrids.DragonHybridsMod;
import com.dragonhybrids.client.CaveEchoClientRenderer;
import com.dragonhybrids.util.NightFuryUtilityHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record NightFuryEchoPulsePayload(
        int entityId,
        double originX,
        double originY,
        double originZ,
        long gameTime,
        int durationTicks
) implements CustomPacketPayload {
    public static final Type<NightFuryEchoPulsePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(DragonHybridsMod.MOD_ID, "nightfury_echo_pulse"));

    public static final StreamCodec<FriendlyByteBuf, NightFuryEchoPulsePayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeVarInt(payload.entityId());
                buf.writeDouble(payload.originX());
                buf.writeDouble(payload.originY());
                buf.writeDouble(payload.originZ());
                buf.writeLong(payload.gameTime());
                buf.writeVarInt(payload.durationTicks());
            },
            buf -> new NightFuryEchoPulsePayload(
                    buf.readVarInt(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readLong(),
                    buf.readVarInt()
            )
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(NightFuryEchoPulsePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            NightFuryUtilityHandler.notifyEchoPulseClient(payload.entityId(), payload.gameTime());
            CaveEchoClientRenderer.onEchoPulse(
                    payload.entityId(),
                    payload.originX(),
                    payload.originY(),
                    payload.originZ(),
                    payload.gameTime(),
                    payload.durationTicks()
            );
        });
    }
}