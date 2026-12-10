package com.dragonhybrids.util;

import com.dragonhybrids.data.DragonReputationSavedData;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class DragonReputationHandler {
    private static final double HARMONY_SCAN_RADIUS = 16.0D;
    private static final double FLEE_TRIGGER_RADIUS = 18.0D;
    private static final Map<UUID, Long> LAST_FLEE_TICK = new ConcurrentHashMap<>();

    private DragonReputationHandler() {}

    public static void onLivingDamagePost(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof DragonBase dragon)) return;
        if (!(dragon.level() instanceof ServerLevel level)) return;

        Entity attacker = event.getSource().getEntity();
        if (!(attacker instanceof ServerPlayer player)) return;

        DragonReputationSavedData data = DragonReputationSavedData.get(level.getServer());
        if (!dragon.isTame()) {
            float gain = Math.min(8.0f, Math.max(1.5f, event.getNewDamage() * 0.25f));
            data.adjustFear(player.getUUID(), gain);
        } else if (player.getUUID().equals(dragon.getOwnerUUID())) {
            data.adjustHarmony(player.getUUID(), -4.0f);
        }
    }

    public static void onLivingDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof DragonBase dragon)) return;
        if (!(dragon.level() instanceof ServerLevel level)) return;

        Entity killer = event.getSource().getEntity();
        if (!(killer instanceof ServerPlayer player)) return;

        DragonReputationSavedData data = DragonReputationSavedData.get(level.getServer());
        if (!dragon.isTame()) {
            data.adjustFear(player.getUUID(), 14.0f);
            data.adjustHarmony(player.getUUID(), -3.0f);
        } else if (player.getUUID().equals(dragon.getOwnerUUID())) {
            data.adjustHarmony(player.getUUID(), -12.0f);
        }
    }

    public static void onPlayerTickPost(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!(player.level() instanceof ServerLevel level)) return;
        if (player.tickCount % 100 != 0) return;

        boolean nearTamedDragon = !level.getEntitiesOfClass(
                DragonBase.class,
                player.getBoundingBox().inflate(HARMONY_SCAN_RADIUS),
                d -> d.isAlive() && d.isTame() && player.getUUID().equals(d.getOwnerUUID())
        ).isEmpty();

        boolean nearDragonRoost = isNearDragonRoost(level, player.blockPosition(), 12);

        DragonReputationSavedData data = DragonReputationSavedData.get(level.getServer());
        if (nearTamedDragon || nearDragonRoost) {
            float gain = (nearTamedDragon && nearDragonRoost) ? 1.5f : 0.75f;
            data.adjustHarmony(player.getUUID(), gain);
        }

        DragonReputationSavedData.PlayerReputation rep = data.getOrCreate(player.getUUID());
        if (rep.fear() >= 45.0f) {
            applyWildDragonFlee(level, player, rep.fear());
        }
    }

    public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        if (!(event.getEntity() instanceof DragonBase dragon)) return;
        if (dragon.level().isClientSide()) return;
        if (dragon.isTame()) return;

        if (!(event.getNewAboutToBeSetTarget() instanceof ServerPlayer player)) return;
        if (!(dragon.level() instanceof ServerLevel level)) return;

        DragonReputationSavedData data = DragonReputationSavedData.get(level.getServer());
        DragonReputationSavedData.PlayerReputation rep = data.getOrCreate(player.getUUID());

        if (rep.fear() >= 50.0f) {
            event.setCanceled(true);
            nudgeDragonAwayFromPlayer(dragon, player, 1.35D);
            return;
        }

        if (rep.harmony() >= 30.0f && dragon.getLastHurtByMob() != player) {
            float calmChance = Math.min(0.85f, (rep.harmony() - 20.0f) / 100.0f);
            if (dragon.getRandom().nextFloat() < calmChance) {
                event.setCanceled(true);
            }
        }
    }

    public static void sendTrackerReadout(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) return;
        DragonReputationSavedData data = DragonReputationSavedData.get(level.getServer());
        DragonReputationSavedData.PlayerReputation rep = data.getOrCreate(player.getUUID());
        String standing = data.getStandingLabel(player.getUUID());

        int fearInt = Math.round(rep.fear());
        int harmonyInt = Math.round(rep.harmony());

        player.sendSystemMessage(Component.literal("=== Dragon Fear & Coexistence Tracker ===").withStyle(ChatFormatting.GOLD));
        player.sendSystemMessage(Component.literal("* Fear Meter: " + fearInt + "/100").withStyle(fearInt >= 45 ? ChatFormatting.RED : ChatFormatting.YELLOW));
        player.sendSystemMessage(Component.literal("* Coexistence Meter: " + harmonyInt + "/100").withStyle(harmonyInt >= 45 ? ChatFormatting.GREEN : ChatFormatting.AQUA));
        player.sendSystemMessage(Component.literal("* Standing: " + standing).withStyle(ChatFormatting.WHITE));
    }

    private static void applyWildDragonFlee(ServerLevel level, ServerPlayer player, float fear) {
        List<DragonBase> wildDragons = level.getEntitiesOfClass(
                DragonBase.class,
                player.getBoundingBox().inflate(FLEE_TRIGGER_RADIUS),
                d -> d.isAlive() && !d.isTame() && d.getLastHurtByMob() != player
        );

        double speed = fear >= 75.0f ? 1.45D : 1.25D;
        long now = level.getGameTime();

        for (DragonBase dragon : wildDragons) {
            long last = LAST_FLEE_TICK.getOrDefault(dragon.getUUID(), 0L);
            if (now - last < 20L) continue;
            LAST_FLEE_TICK.put(dragon.getUUID(), now);

            if (dragon instanceof Mob mob && mob.getTarget() == player) {
                mob.setTarget(null);
            }
            nudgeDragonAwayFromPlayer(dragon, player, speed);
        }
    }

    private static void nudgeDragonAwayFromPlayer(DragonBase dragon, Player player, double speed) {
        Vec3 away = dragon.position().subtract(player.position());
        if (away.lengthSqr() < 0.001D) {
            away = new Vec3(1.0D, 0.0D, 0.0D);
        }
        Vec3 fleePos = dragon.position().add(away.normalize().scale(14.0D));
        dragon.getNavigation().moveTo(fleePos.x, fleePos.y, fleePos.z, speed);
    }

    private static boolean isNearDragonRoost(ServerLevel level, BlockPos center, int radius) {
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -4, -radius), center.offset(radius, 4, radius))) {
            BlockState state = level.getBlockState(pos);
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            if (id != null && id.getPath().toLowerCase(Locale.ROOT).contains("roost")) {
                return true;
            }
        }
        return false;
    }
}