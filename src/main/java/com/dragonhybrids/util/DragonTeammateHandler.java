package com.dragonhybrids.util;

import com.dragonhybrids.DragonHybridsMod;
import com.dragonhybrids.data.PlayerTeammatesSavedData;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.util.UUID;

@EventBusSubscriber(modid = DragonHybridsMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class DragonTeammateHandler {
    private DragonTeammateHandler() {}

    public static boolean isProtectedTeammate(Entity attackerOrDragon, Entity target) {
        if (!(target instanceof Player targetPlayer)) return false;

        DragonBase dragon = resolveDragon(attackerOrDragon);
        if (dragon == null || !dragon.isTame()) return false;

        UUID ownerUuid = dragon.getOwnerUUID();
        if (ownerUuid == null) return false;
        if (ownerUuid.equals(targetPlayer.getUUID())) return true;

        MinecraftServer server = dragon.getServer();
        if (server == null) return false;

        return PlayerTeammatesSavedData.get(server).isTeammate(ownerUuid, targetPlayer.getUUID());
    }

    private static DragonBase resolveDragon(Entity entity) {
        if (entity instanceof DragonBase dragon) {
            return dragon;
        }
        if (entity instanceof Projectile projectile && projectile.getOwner() instanceof DragonBase dragon) {
            return dragon;
        }
        return null;
    }

    public static void clearAggroAgainstTeammate(MinecraftServer server, UUID ownerUuid, UUID teammateUuid) {
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (entity instanceof DragonBase dragon
                        && dragon.isTame()
                        && ownerUuid.equals(dragon.getOwnerUUID())) {
                    LivingEntity currentTarget = dragon.getTarget();
                    if (currentTarget instanceof Player p && p.getUUID().equals(teammateUuid)) {
                        dragon.setTarget(null);
                    }
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDragonChangeTarget(LivingChangeTargetEvent event) {
        if (event.getEntity() instanceof DragonBase dragon && isProtectedTeammate(dragon, event.getNewAboutToBeSetTarget())) {
            event.setNewAboutToBeSetTarget(null);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDragonDamageTeammate(LivingIncomingDamageEvent event) {
        Entity attacker = event.getSource().getEntity();
        Entity direct = event.getSource().getDirectEntity();
        if (isProtectedTeammate(attacker, event.getEntity()) || isProtectedTeammate(direct, event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onDragonTick(EntityTickEvent.Post event) {
        if (event.getEntity() instanceof DragonBase dragon && !dragon.level().isClientSide()) {
            LivingEntity target = dragon.getTarget();
            if (target != null && isProtectedTeammate(dragon, target)) {
                dragon.setTarget(null);
            }
        }
    }
}