package com.dragonhybrids.network;

import com.dragonhybrids.DragonHybridsMod;
import com.dragonhybrids.client.DragonGeneticsClientOpener;
import com.dragonhybrids.data.DragonGeneticsData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record OpenDragonGeneticsScreenPayload(
        int entityId,
        String displayName,
        String speciesLabel,
        String gender,
        int bondLevel,
        boolean isHybrid,
        String bodySpecies,
        String tailSpecies,
        String breathDesc,
        String abilityDesc,
        String recessiveSpeciesDesc,
        String recessiveBreathDesc,
        String recessiveAbilityDesc,
        float currentHp,
        float maxHp,
        float biteDamage,
        float totalArmor,
        float armorToughness,
        float scale,
        int tintRgb,
        boolean wearingDragonArmor,
        DragonGeneticsData genetics
) implements CustomPacketPayload {

    public static final Type<OpenDragonGeneticsScreenPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(DragonHybridsMod.MOD_ID, "open_dragon_genetics"));

    public static final StreamCodec<FriendlyByteBuf, OpenDragonGeneticsScreenPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.entityId);
                buf.writeUtf(p.displayName);
                buf.writeUtf(p.speciesLabel);
                buf.writeUtf(p.gender);
                buf.writeVarInt(p.bondLevel);
                buf.writeBoolean(p.isHybrid);
                buf.writeUtf(p.bodySpecies);
                buf.writeUtf(p.tailSpecies);
                buf.writeUtf(p.breathDesc);
                buf.writeUtf(p.abilityDesc);
                buf.writeUtf(p.recessiveSpeciesDesc);
                buf.writeUtf(p.recessiveBreathDesc);
                buf.writeUtf(p.recessiveAbilityDesc);
                buf.writeFloat(p.currentHp);
                buf.writeFloat(p.maxHp);
                buf.writeFloat(p.biteDamage);
                buf.writeFloat(p.totalArmor);
                buf.writeFloat(p.armorToughness);
                buf.writeFloat(p.scale);
                buf.writeInt(p.tintRgb);
                buf.writeBoolean(p.wearingDragonArmor);
                DragonGeneticsData.STREAM_CODEC.encode(buf, p.genetics);
            },
            buf -> new OpenDragonGeneticsScreenPayload(
                    buf.readVarInt(),
                    buf.readUtf(),
                    buf.readUtf(),
                    buf.readUtf(),
                    buf.readVarInt(),
                    buf.readBoolean(),
                    buf.readUtf(),
                    buf.readUtf(),
                    buf.readUtf(),
                    buf.readUtf(),
                    buf.readUtf(),
                    buf.readUtf(),
                    buf.readUtf(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readInt(),
                    buf.readBoolean(),
                    DragonGeneticsData.STREAM_CODEC.decode(buf)
            )
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(OpenDragonGeneticsScreenPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> DragonGeneticsClientOpener.open(payload));
    }
}