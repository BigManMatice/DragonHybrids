package com.dragonhybrids.event;

import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import com.dragonhybrids.data.HybridNameRegistry;
import com.dragonhybrids.network.HybridNetwork;
import com.dragonhybrids.util.ApexDragonHandler;
import com.dragonhybrids.util.HybridHelper;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

public class HybridLifecycleEvents {

    @SubscribeEvent
    public void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        Entity entity = event.getEntity();
        if (entity instanceof DragonBase dragon) {
            HybridHelper.applyGeneticAttributes(dragon);
            HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
            if (data.isHybrid()) {
                HybridHelper.applyHybridTraits(dragon, data);
            }
            com.dragonhybrids.data.DragonArmorData armor = dragon.getData(HybridAttachments.DRAGON_ARMOR);
            if (armor != null && !armor.isEmpty()) {
                com.dragonhybrids.util.DragonArmorHandler.applyArmorAttributes(dragon, armor);
            }
        }
    }

    @SubscribeEvent
    public void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getTarget() instanceof DragonBase dragon) {
            HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
            if (data.isHybrid() || ApexDragonHandler.isApex(dragon)) {
                HybridNetwork.syncToPlayer(player, dragon, data);
            }
            com.dragonhybrids.data.DragonArmorData armor = dragon.getData(HybridAttachments.DRAGON_ARMOR);
            if (armor != null && !armor.isEmpty()) {
                HybridNetwork.syncArmorToPlayer(player, dragon, armor);
            }
        }
    }

    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && player.getServer() != null) {
            HybridNetwork.syncHybridNamesToPlayer(player, HybridNameRegistry.get(player.getServer()).all());
        }
    }
}