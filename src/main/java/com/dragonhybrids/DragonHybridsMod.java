package com.dragonhybrids;

import com.dragonhybrids.command.DragonHybridsCommand;
import com.dragonhybrids.config.ModConfig;
import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.event.HybridLifecycleEvents;
import com.dragonhybrids.item.GeneticLensItem;
import com.dragonhybrids.network.HybridNetwork;
import com.dragonhybrids.registry.DragonFeederRegistry;
import com.dragonhybrids.util.GeneticsCombatHandler;
import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig.Type;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@Mod(DragonHybridsMod.MOD_ID)
public class DragonHybridsMod {
    public static final String MOD_ID = "dragonhybrids";
    public static final Logger LOGGER = LogUtils.getLogger();

    public DragonHybridsMod(IEventBus modEventBus, ModContainer modContainer) {
        DragonFeederRegistry.register(modEventBus);
        modContainer.registerConfig(Type.COMMON, ModConfig.SPEC);
        modEventBus.addListener((net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent event) -> {
            var registrar = event.registrar("1");
            registrar.playToClient(
                    com.dragonhybrids.network.DragonStageSyncPayload.TYPE,
                    com.dragonhybrids.network.DragonStageSyncPayload.STREAM_CODEC,
                    com.dragonhybrids.network.DragonStageSyncPayload::handleClient
            );
        });

        HybridAttachments.ATTACHMENT_TYPES.register(modEventBus);
        com.dragonhybrids.item.ModItems.register(modEventBus);
        com.dragonhybrids.item.ScaleArmorAttuneRecipe.register(modEventBus);
        modEventBus.addListener(HybridNetwork::registerPayloads);

        NeoForge.EVENT_BUS.register(new HybridLifecycleEvents());
        NeoForge.EVENT_BUS.addListener(DragonHybridsCommand::register);
        NeoForge.EVENT_BUS.addListener(com.dragonhybrids.util.DragonReputationHandler::onLivingDamagePost);
        NeoForge.EVENT_BUS.addListener(com.dragonhybrids.util.DragonReputationHandler::onLivingDeath);
        NeoForge.EVENT_BUS.addListener(com.dragonhybrids.util.DragonReputationHandler::onPlayerTickPost);
        NeoForge.EVENT_BUS.addListener(com.dragonhybrids.util.DragonReputationHandler::onLivingChangeTarget);
        NeoForge.EVENT_BUS.addListener(com.dragonhybrids.util.DragonStageScalingHandler::onEntityJoinLevel);
        NeoForge.EVENT_BUS.addListener(com.dragonhybrids.util.DragonStageScalingHandler::onLivingIncomingDamage);
        NeoForge.EVENT_BUS.addListener(com.dragonhybrids.util.DragonStageScalingHandler::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, GeneticLensItem::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(GeneticsCombatHandler::onIncomingDamage);
        NeoForge.EVENT_BUS.addListener(com.dragonhybrids.util.ApexDragonHandler::onEntityJoinLevel);
        NeoForge.EVENT_BUS.addListener(com.dragonhybrids.util.ApexDragonHandler::onIncomingDamage);
        NeoForge.EVENT_BUS.addListener(com.dragonhybrids.util.ApexDragonHandler::onLivingChangeTarget);
        NeoForge.EVENT_BUS.addListener(com.dragonhybrids.util.GronckleUtilityHandler::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(com.dragonhybrids.util.GronckleUtilityHandler::onEntityLeaveLevel);
        NeoForge.EVENT_BUS.addListener(com.dragonhybrids.util.NightmareUtilityHandler::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(com.dragonhybrids.util.NightmareUtilityHandler::onEntityLeaveLevel);
        NeoForge.EVENT_BUS.addListener(com.dragonhybrids.util.ZipplebackUtilityHandler::onEntityLeaveLevel);
        NeoForge.EVENT_BUS.addListener(com.dragonhybrids.util.NightFuryUtilityHandler::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(com.dragonhybrids.util.DragonArmorHandler::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(com.dragonhybrids.util.DragonArmorHandler::onIncomingDamage);
        NeoForge.EVENT_BUS.addListener(com.dragonhybrids.util.DragonArmorHandler::onPostDamage);
        NeoForge.EVENT_BUS.addListener(com.dragonhybrids.util.DragonArmorHandler::onLivingDeath);
        NeoForge.EVENT_BUS.addListener(com.dragonhybrids.util.CaveCompanionHandler::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(com.dragonhybrids.util.ZipplebackUtilityHandler::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(com.dragonhybrids.util.CaveCompanionHandler::onLevelTickPost);
        NeoForge.EVENT_BUS.addListener(com.dragonhybrids.util.CaveCompanionHandler::onEntityLeaveLevel);
        NeoForge.EVENT_BUS.addListener(com.dragonhybrids.util.CaveCompanionHandler::onLivingDeath);
        NeoForge.EVENT_BUS.addListener(com.dragonhybrids.util.CaveCompanionHandler::onPlayerLoggedOut);

        LOGGER.info("DragonHybrids initialized for NeoForge 1.21.1 (DragonBond + Book of Dragons)");
    }
}