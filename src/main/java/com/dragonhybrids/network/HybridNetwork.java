package com.dragonhybrids.network;

import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import com.dragonhybrids.util.HybridHelper;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.magister.liberanimalium.chassis.ability.FaunaAbility;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class HybridNetwork {
    private HybridNetwork() {}

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(
                SyncHybridPayload.TYPE,
                SyncHybridPayload.STREAM_CODEC,
                HybridNetwork::handleSyncOnClient
        );
    }

    private static void handleSyncOnClient(SyncHybridPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() != null && context.player().level() != null) {
                Entity entity = context.player().level().getEntity(payload.entityId());
                if (entity != null) {
                    entity.setData(HybridAttachments.HYBRID_DATA, payload.data());
                    if (entity instanceof DragonBase dragon && payload.data().isHybrid()) {
                        HybridHelper.applyInheritedBreathAndAbility(dragon, payload.data());
                        if (payload.data().activeVisualState() == HybridData.VISUAL_NONE) {
                            FaunaAbility ability = dragon.getSecondaryAbility();
                            if (ability != null && ability.isActive()) {
                                ability.onDeactivate(dragon);
                            }
                        }
                    }
                }
            }
        });
    }

    public static void syncToTracking(Entity entity, HybridData data) {
        if (!entity.level().isClientSide) {
            PacketDistributor.sendToPlayersTrackingEntity(entity, new SyncHybridPayload(entity.getId(), data));
        }
    }

    public static void syncToPlayer(ServerPlayer player, Entity entity, HybridData data) {
        PacketDistributor.sendToPlayer(player, new SyncHybridPayload(entity.getId(), data));
    }
}