package com.dragonhybrids.network;

import com.dragonhybrids.DragonHybridsMod;
import com.dragonhybrids.client.WhisperingDeathSonarRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;

public record WhisperingDeathSonarPayload(
        int dragonId,
        String modeKey,
        int durationTicks,
        List<SonarNode> nodes
) implements CustomPacketPayload {

    public record SonarNode(BlockPos pos, int colorRgb, int sizeHint, String label) {}

    public static final Type<WhisperingDeathSonarPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(DragonHybridsMod.MOD_ID, "whispering_death_sonar"));

    public static final StreamCodec<FriendlyByteBuf, WhisperingDeathSonarPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeVarInt(payload.dragonId());
                buf.writeUtf(payload.modeKey() == null ? "ores" : payload.modeKey(), 24);
                buf.writeVarInt(payload.durationTicks());
                List<SonarNode> list = payload.nodes() == null ? List.of() : payload.nodes();
                buf.writeVarInt(list.size());
                for (SonarNode node : list) {
                    buf.writeBlockPos(node.pos());
                    buf.writeInt(node.colorRgb());
                    buf.writeVarInt(node.sizeHint());
                    buf.writeUtf(node.label() == null ? "" : node.label(), 48);
                }
            },
            buf -> {
                int dragonId = buf.readVarInt();
                String modeKey = buf.readUtf(24);
                int durationTicks = buf.readVarInt();
                int count = Math.min(32, Math.max(0, buf.readVarInt()));
                List<SonarNode> nodes = new ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    BlockPos pos = buf.readBlockPos();
                    int colorRgb = buf.readInt();
                    int sizeHint = buf.readVarInt();
                    String label = buf.readUtf(48);
                    nodes.add(new SonarNode(pos, colorRgb, sizeHint, label));
                }
                return new WhisperingDeathSonarPayload(dragonId, modeKey, durationTicks, nodes);
            }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(WhisperingDeathSonarPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> WhisperingDeathSonarRenderer.onSonarPulse(
                payload.dragonId(),
                payload.modeKey(),
                payload.durationTicks(),
                payload.nodes()
        ));
    }
}