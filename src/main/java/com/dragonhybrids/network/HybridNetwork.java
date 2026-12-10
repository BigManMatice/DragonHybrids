package com.dragonhybrids.network;

import com.dragonhybrids.client.ClientHybridCache;
import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import com.dragonhybrids.data.HybridNameRegistry;
import com.dragonhybrids.util.CaveCompanionHandler;
import com.dragonhybrids.util.HybridHelper;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.Map;
import java.util.UUID;

public final class HybridNetwork {
    private HybridNetwork() {}

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(
                OpenDragonGeneticsScreenPayload.TYPE,
                OpenDragonGeneticsScreenPayload.STREAM_CODEC,
                OpenDragonGeneticsScreenPayload::handleClient
        );
        registrar.playToClient(
                SyncDragonArmorPayload.TYPE,
                SyncDragonArmorPayload.STREAM_CODEC,
                SyncDragonArmorPayload::handleClient
        );
        registrar.playToClient(NightFuryEchoPulsePayload.TYPE, NightFuryEchoPulsePayload.STREAM_CODEC, NightFuryEchoPulsePayload::handleClient);
        registrar.playToClient(
                NadderScentTrailPayload.TYPE,
                NadderScentTrailPayload.STREAM_CODEC,
                NadderScentTrailPayload::handleClient
        );
        registrar.playToClient(
                WhisperingDeathSonarPayload.TYPE,
                WhisperingDeathSonarPayload.STREAM_CODEC,
                WhisperingDeathSonarPayload::handleClient
        );
        registrar.playToClient(
                SyncHybridPayload.TYPE,
                SyncHybridPayload.STREAM_CODEC,
                HybridNetwork::handleSyncOnClient
        );
        registrar.playToClient(
                SyncHybridNamesPayload.TYPE,
                SyncHybridNamesPayload.STREAM_CODEC,
                HybridNetwork::handleSyncNamesOnClient
        );
        registrar.playToServer(
                ToggleCaveLanternPayload.TYPE,
                ToggleCaveLanternPayload.STREAM_CODEC,
                HybridNetwork::handleToggleCaveLanternOnServer
        );
        registrar.playToServer(ToggleGronckleBorePayload.TYPE, ToggleGronckleBorePayload.STREAM_CODEC, (payload, ctx) -> ctx.enqueueWork(() -> { if (ctx.player() instanceof ServerPlayer sp) com.dragonhybrids.util.GronckleUtilityHandler.handleBoreKeyToggle(sp, payload.targetEntityId()); }));
        registrar.playToServer(DismountShoulderDragonPayload.TYPE, DismountShoulderDragonPayload.STREAM_CODEC, (payload, ctx) -> ctx.enqueueWork(() -> { if (ctx.player() instanceof ServerPlayer sp) com.dragonhybrids.util.CaveCompanionHandler.dismountShoulderDragonToWorld(sp); }));
    }

    private static void handleToggleCaveLanternOnServer(ToggleCaveLanternPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer serverPlayer) {
                CaveCompanionHandler.handleToggleRequest(serverPlayer, payload.targetEntityId(), payload.shoulderPerchRequest());
            }
        });
    }

    private static void handleSyncOnClient(SyncHybridPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() != null && context.player().level() != null) {
                Entity entity = context.player().level().getEntity(payload.entityId());
                if (entity != null) {
                    entity.setData(HybridAttachments.HYBRID_DATA, payload.data());
                    if (payload.data().isHybrid()) {
                        ClientHybridCache.put(
                                entity.getUUID(),
                                payload.data().hybridSpeciesName(),
                                payload.data().blendTintRgb()
                        );
                        if (entity instanceof DragonBase dragon) {
                            HybridHelper.applyInheritedBreathAndAbility(dragon, payload.data());
                        }
                    }
                }
            }
        });
    }

    private static void handleSyncNamesOnClient(SyncHybridNamesPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ClientHybridCache.putAll(payload.entries()));
    }

    public static void syncToTracking(Entity entity, HybridData data) {
        if (!entity.level().isClientSide) {
            PacketDistributor.sendToPlayersTrackingEntity(entity, new SyncHybridPayload(entity.getId(), data));
        }
    }

    public static void syncToPlayer(ServerPlayer player, Entity entity, HybridData data) {
        PacketDistributor.sendToPlayer(player, new SyncHybridPayload(entity.getId(), data));
    }

    public static void syncHybridNamesToAll(MinecraftServer server, Map<UUID, HybridNameRegistry.Entry> entries) {
        if (server == null || entries == null || entries.isEmpty()) return;
        SyncHybridNamesPayload packet = new SyncHybridNamesPayload(entries);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            PacketDistributor.sendToPlayer(player, packet);
        }
    }

    public static void syncHybridNamesToPlayer(ServerPlayer player, Map<UUID, HybridNameRegistry.Entry> entries) {
        if (player == null || entries == null || entries.isEmpty()) return;
        PacketDistributor.sendToPlayer(player, new SyncHybridNamesPayload(entries));
    }

    public static void syncArmorToTracking(Entity entity, com.dragonhybrids.data.DragonArmorData armor) {
        if (!entity.level().isClientSide) {
            PacketDistributor.sendToPlayersTrackingEntity(entity, new SyncDragonArmorPayload(entity.getId(), armor));
        }
    }

    public static void syncArmorToPlayer(ServerPlayer player, Entity entity, com.dragonhybrids.data.DragonArmorData armor) {
        PacketDistributor.sendToPlayer(player, new SyncDragonArmorPayload(entity.getId(), armor));
    }
}