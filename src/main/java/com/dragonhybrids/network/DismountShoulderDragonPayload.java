package com.dragonhybrids.network;

import com.dragonhybrids.DragonHybridsMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record DismountShoulderDragonPayload() implements CustomPacketPayload {
    public static final Type<DismountShoulderDragonPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(DragonHybridsMod.MOD_ID, "dismount_shoulder_dragon"));

    public static final StreamCodec<FriendlyByteBuf, DismountShoulderDragonPayload> STREAM_CODEC =
            StreamCodec.unit(new DismountShoulderDragonPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}