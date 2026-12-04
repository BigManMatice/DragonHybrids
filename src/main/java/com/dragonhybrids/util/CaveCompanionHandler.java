package com.dragonhybrids.util;

import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import com.dragonhybrids.data.OreWatchlistData;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import com.dragonhybrids.data.OreWatchlistData;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import com.dragonhybrids.network.HybridNetwork;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.magister.bookofdragons.entity.custom.dragon.HobgobblerEntity;
import net.magister.bookofdragons.entity.custom.dragon.TerribleTerrorEntity;
import net.magister.liberanimalium.attack.data.LightConfig;
import net.magister.liberanimalium.attack.light.LightScribe;
import net.magister.liberanimalium.sound.FaunaSoundHelper;
import net.magister.liberanimalium.sound.SoundEventKey;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.magister.liberanimalium.chassis.FaunaBase;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class CaveCompanionHandler {
    private static final LightConfig MOUTH_LANTERN_LIGHT = new LightConfig(14, true, false, 2, 6, 1.0f, 3);
    private static final Map<UUID, Long> LAST_WARNING_TICK = new ConcurrentHashMap<>();
    private static final java.util.Set<Integer> CLIENT_LANTERN_ANIMATING = java.util.Collections.newSetFromMap(new ConcurrentHashMap<>());

    private CaveCompanionHandler() {}

    public static int mouthLightKey(DragonBase dragon) {
        return ~(dragon.getId() * 31 + 7);
    }

    public static int shoulderLightKey(Player player, boolean leftShoulder) {
        return ~((player.getId() * 67) + (leftShoulder ? 19 : 23));
    }

    public static boolean isLanternActive(DragonBase dragon) {
        if (dragon == null) return false;
        HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
        return data != null && data.caveLantern();
    }

    public static boolean isSmallPerchableDragon(DragonBase dragon) {
        return dragon instanceof TerribleTerrorEntity
                || dragon instanceof HobgobblerEntity
                || dragon.getBbWidth() <= 0.85f;
    }

    public static boolean isShoulderDragonTag(CompoundTag tag) {
        if (tag == null || tag.isEmpty()) return false;
        String id = tag.getString("id");
        return id.equals("bookofdragons:terrible_terror")
                || id.equals("bookofdragons:hobgobbler")
                || tag.getBoolean("DragonHybridsShoulderDragon");
    }

    public static boolean isShoulderTagLanternOn(CompoundTag tag) {
        return isShoulderDragonTag(tag) && tag.getBoolean("DragonHybridsLanternOn");
    }

    public static boolean isInTightCave(DragonBase dragon) {
        Level level = dragon.level();
        BlockPos pos = dragon.blockPosition();
        if (level.canSeeSky(pos)) return false;

        int solidNeighbors = 0;
        for (int dx = -2; dx <= 2; dx += 2) {
            if (!level.getBlockState(pos.offset(dx, 1, 0)).isAir()) solidNeighbors++;
        }
        for (int dz = -2; dz <= 2; dz += 2) {
            if (!level.getBlockState(pos.offset(0, 1, dz)).isAir()) solidNeighbors++;
        }
        boolean lowCeiling = !level.getBlockState(pos.above(3)).isAir() || !level.getBlockState(pos.above(4)).isAir();
        return lowCeiling || solidNeighbors >= 2;
    }

    /**
     * Normal Right-Click (no Shift) with an empty main hand while Following is active (!isOrderedToSit)
     * puts a small dragon onto your shoulder using vanilla parrot shoulder storage (Player#setEntityOnShoulder).
     */
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        Player player = event.getEntity();
        if (player.isShiftKeyDown() || !event.getItemStack().isEmpty()) return;
        if (!(event.getTarget() instanceof DragonBase dragon)) return;
        if (!dragon.isTame() || !player.getUUID().equals(dragon.getOwnerUUID())) return;
        if (!isSmallPerchableDragon(dragon)) return;

        // Only pick up when Following is active (not Sitting/Staying)
        if (dragon.isOrderedToSit()) {
            return;
        }

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);

        if (player.level().isClientSide()) {
            return;
        }

        mountOnVanillaShoulder(dragon, player);
    }

    public static boolean mountOnVanillaShoulder(DragonBase dragon, Player player) {
        if (!isSmallPerchableDragon(dragon)) {
            return false;
        }
        boolean leftOccupied = !player.getShoulderEntityLeft().isEmpty() || isShoulderDragonTag(player.getShoulderEntityLeft());
        boolean rightOccupied = !player.getShoulderEntityRight().isEmpty() || isShoulderDragonTag(player.getShoulderEntityRight());
        if (leftOccupied && rightOccupied) {
            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.displayClientMessage(
                        Component.literal("Both shoulders already have a companion perched!").withStyle(ChatFormatting.YELLOW),
                        true
                );
            }
            return false;
        }

        if (dragon.level() instanceof ServerLevel serverLevel) {
            LightScribe.of(serverLevel).release(serverLevel, mouthLightKey(dragon));
        }

        HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
        dragon.setOrderedToSit(false);
        dragon.setInSittingPose(true);
        dragon.getNavigation().stop();

        CompoundTag tag = new CompoundTag();
        String encodedId = dragon.getEncodeId();
        if (encodedId == null) {
            return false;
        }
        tag.putString("id", encodedId);
        dragon.saveWithoutId(tag);
        tag.putBoolean("DragonHybridsShoulderDragon", true);
        tag.putBoolean("DragonHybridsLanternOn", data != null && data.caveLantern());

        if (player.setEntityOnShoulder(tag)) {
            String dragonName = dragon.getDisplayName().getString();
            dragon.discard();
            player.level().playSound(null, player.blockPosition(), SoundEvents.PARROT_FLY, SoundSource.PLAYERS, 0.65f, 1.1f);
            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.displayClientMessage(
                        Component.literal(dragonName + " perched on your shoulder! (Shift + Right-Click air to dismount)")
                                .withStyle(ChatFormatting.GOLD),
                        true
                );
            }
            return true;
        }
        return false;
    }

    /**
     * Ticks shoulder-perched dragons stored in Player#getShoulderEntityLeft / Right
     * so they still emit dynamic light and play the subtle vanilla fire crackle.
     */
        public static boolean dismountShoulderDragonToWorld(ServerPlayer player) {
        CompoundTag left = player.getShoulderEntityLeft();
        if (isShoulderDragonTag(left)) {
            spawnShoulderTagIntoWorld(player, left);
            ((com.dragonhybrids.mixin.PlayerShoulderAccessor) player).dragonhybrids$setShoulderEntityLeft(new CompoundTag());
            LightScribe.of(player.serverLevel()).release(player.serverLevel(), shoulderLightKey(player, true));
            return true;
        }
        CompoundTag right = player.getShoulderEntityRight();
        if (isShoulderDragonTag(right)) {
            spawnShoulderTagIntoWorld(player, right);
            ((com.dragonhybrids.mixin.PlayerShoulderAccessor) player).dragonhybrids$setShoulderEntityRight(new CompoundTag());
            LightScribe.of(player.serverLevel()).release(player.serverLevel(), shoulderLightKey(player, false));
            return true;
        }
        return false;
    }

    private static void spawnShoulderTagIntoWorld(ServerPlayer player, CompoundTag tag) {
        CompoundTag copy = tag.copy();
        copy.putBoolean("Sitting", false);
        net.minecraft.world.entity.EntityType.create(copy, player.serverLevel()).ifPresent(entity -> {
            Vec3 forward = player.position().add(player.getLookAngle().multiply(1.0D, 0.0D, 1.0D));
            entity.moveTo(forward.x, player.getY() + 0.1D, forward.z, player.getYRot(), 0.0f);
            if (entity instanceof DragonBase dragon) {
                dragon.setOrderedToSit(false);
                dragon.setInSittingPose(false);
                boolean lantern = copy.getBoolean("DragonHybridsLanternOn");
                HybridData hd = dragon.getData(HybridAttachments.HYBRID_DATA).withCaveLantern(lantern);
                dragon.setData(HybridAttachments.HYBRID_DATA, hd);
                HybridNetwork.syncToTracking(dragon, hd);
            }
            player.serverLevel().addFreshEntity(entity);
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.PARROT_FLY, SoundSource.PLAYERS, 0.55f, 0.9f);
            player.displayClientMessage(
                    Component.literal(entity.getDisplayName().getString() + " dismounted from shoulder.")
                            .withStyle(ChatFormatting.YELLOW),
                    true
            );
        });
    }

    public static void tickPlayerShoulderDragons(Player player) {
        if (player.level().isClientSide()) return;
        if (!(player.level() instanceof ServerLevel serverLevel)) return;

        CompoundTag left = player.getShoulderEntityLeft();
        CompoundTag right = player.getShoulderEntityRight();
        boolean leftLantern = isShoulderTagLanternOn(left);
        boolean rightLantern = isShoulderTagLanternOn(right);

        if (leftLantern) {
            if (player.tickCount % MOUTH_LANTERN_LIGHT.everyTicks() == 0) {
                Vec3 pos = player.getEyePosition().add(player.getLookAngle().scale(0.55D));
                int key = shoulderLightKey(player, true);
                LightScribe.of(serverLevel).illuminate(serverLevel, pos, key, key, MOUTH_LANTERN_LIGHT, 1.0f);
            }
        } else {
            LightScribe.of(serverLevel).release(serverLevel, shoulderLightKey(player, true));
        }

        if (rightLantern) {
            if (player.tickCount % MOUTH_LANTERN_LIGHT.everyTicks() == 0) {
                Vec3 pos = player.getEyePosition().add(player.getLookAngle().scale(0.55D));
                int key = shoulderLightKey(player, false);
                LightScribe.of(serverLevel).illuminate(serverLevel, pos, key, key, MOUTH_LANTERN_LIGHT, 1.0f);
            }
        } else {
            LightScribe.of(serverLevel).release(serverLevel, shoulderLightKey(player, false));
        }

        if ((leftLantern || rightLantern) && player.tickCount % 45 == 0) {
            serverLevel.playSound(
                    null,
                    player.blockPosition(),
                    SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 0.85f,
                    1.05f + (player.getRandom().nextFloat() * 0.1f)
            );
        }
    }

    public static void handleToggleRequest(ServerPlayer player, int targetEntityId, boolean shoulderPerchRequest) {
        ServerLevel level = player.serverLevel();
        DragonBase target = null;

        if (targetEntityId >= 0) {
            Entity e = level.getEntity(targetEntityId);
            if (e instanceof DragonBase d && d.isTame() && player.getUUID().equals(d.getOwnerUUID())) {
                target = d;
            }
        }

        if (target == null && player.getVehicle() instanceof DragonBase ridden) {
            target = ridden;
        }

        if (target == null) {
            List<DragonBase> nearby = level.getEntitiesOfClass(
                    DragonBase.class,
                    player.getBoundingBox().inflate(24.0D),
                    d -> d.isTame() && player.getUUID().equals(d.getOwnerUUID())
            );
            target = nearby.stream()
                    .min(Comparator.comparingDouble(d -> d.distanceToSqr(player)))
                    .orElse(null);
        }

        // If no world dragon is nearby, toggle Cave Lantern Mode directly on a shoulder-perched dragon!
        if (target == null) {
            if (toggleShoulderDragonLantern(player)) {
                return;
            }
            player.displayClientMessage(
                    Component.literal("No tamed dragon nearby to toggle Cave Lantern Mode.").withStyle(ChatFormatting.GRAY),
                    true
            );
            return;
        }

        if (shoulderPerchRequest && isSmallPerchableDragon(target) && !target.isOrderedToSit()) {
            mountOnVanillaShoulder(target, player);
            return;
        }

        HybridData current = target.getData(HybridAttachments.HYBRID_DATA);
        boolean nextState = !current.caveLantern();
        HybridData updated = current.withCaveLantern(nextState);
        target.setData(HybridAttachments.HYBRID_DATA, updated);
        HybridNetwork.syncToTracking(target, updated);

        if (nextState) {
            target.setOrderedToSit(false);
            target.setInSittingPose(false);
            // Play the dragon's own native fire/shoot sound ONCE on activation
            FaunaSoundHelper.playSound(target, SoundEventKey.SHOOT);
            Vec3 mouthStart = target.getEyePosition().add(target.getLookAngle().scale(target.getBbWidth() * 0.65D + 0.35D));
            level.sendParticles(ParticleTypes.FLAME, mouthStart.x, mouthStart.y, mouthStart.z, 10, 0.15D, 0.12D, 0.15D, 0.03D);
            player.displayClientMessage(
                    Component.literal("Cave Lantern Mode ON: " + target.getDisplayName().getString())
                            .withStyle(ChatFormatting.GOLD),
                    true
            );
        } else {
            LightScribe.of(level).release(level, mouthLightKey(target));
            player.displayClientMessage(
                    Component.literal("Cave Lantern Mode OFF: " + target.getDisplayName().getString())
                            .withStyle(ChatFormatting.GRAY),
                    true
            );
        }
    }

    private static boolean toggleShoulderDragonLantern(ServerPlayer player) {
        CompoundTag left = player.getShoulderEntityLeft();
        if (isShoulderDragonTag(left)) {
            boolean next = !left.getBoolean("DragonHybridsLanternOn");
            CompoundTag copy = left.copy();
            copy.putBoolean("DragonHybridsLanternOn", next);
            ((com.dragonhybrids.mixin.PlayerShoulderAccessor) player).dragonhybrids$setShoulderEntityLeft(copy);
            if (next) {
                player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.BLAZE_AMBIENT, SoundSource.PLAYERS, 0.45f, 1.35f);
            } else {
                LightScribe.of(player.serverLevel()).release(player.serverLevel(), shoulderLightKey(player, true));
            }
            player.displayClientMessage(
                    Component.literal("Shoulder Dragon Cave Lantern Mode " + (next ? "ON" : "OFF"))
                            .withStyle(next ? ChatFormatting.GOLD : ChatFormatting.GRAY),
                    true
            );
            return true;
        }

        CompoundTag right = player.getShoulderEntityRight();
        if (isShoulderDragonTag(right)) {
            boolean next = !right.getBoolean("DragonHybridsLanternOn");
            CompoundTag copy = right.copy();
            copy.putBoolean("DragonHybridsLanternOn", next);
            ((com.dragonhybrids.mixin.PlayerShoulderAccessor) player).dragonhybrids$setShoulderEntityRight(copy);
            if (next) {
                player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.BLAZE_AMBIENT, SoundSource.PLAYERS, 0.45f, 1.35f);
            } else {
                LightScribe.of(player.serverLevel()).release(player.serverLevel(), shoulderLightKey(player, false));
            }
            player.displayClientMessage(
                    Component.literal("Shoulder Dragon Cave Lantern Mode " + (next ? "ON" : "OFF"))
                            .withStyle(next ? ChatFormatting.GOLD : ChatFormatting.GRAY),
                    true
            );
            return true;
        }

        return false;
    }

    public static void tickServer(DragonBase dragon, HybridData data) {
        if (!(dragon.level() instanceof ServerLevel serverLevel)) return;

        if (dragon.isTame() && isInTightCave(dragon)) {
            dragon.fallDistance = 0.0f;
            if (dragon.isInWall() && dragon.getVehicle() == null) {
                LivingEntity owner = dragon.getOwner();
                if (owner != null && owner.distanceToSqr(dragon) < 256.0D) {
                    Vec3 toOwner = owner.position().subtract(dragon.position());
                    if (toOwner.lengthSqr() > 1.0D) {
                        Vec3 step = toOwner.normalize().scale(0.35D);
                        dragon.setDeltaMovement(step.x, Math.max(0.05D, dragon.getDeltaMovement().y), step.z);
                    }
                }
            }
        }

        if (!data.caveLantern()) {
            return;
        }

        if (!dragon.isAlive() || dragon.isIncapacitated() || dragon.isUnderWater()) {
            HybridData off = data.withCaveLantern(false);
            dragon.setData(HybridAttachments.HYBRID_DATA, off);
            HybridNetwork.syncToTracking(dragon, off);
            LightScribe.of(serverLevel).release(serverLevel, mouthLightKey(dragon));
            return;
        }

        // Play continuous low-key vanilla fire burning sound every 60 ticks (3s) so player knows dragon is nearby
        if (dragon.tickCount % 45 == 0) {
            serverLevel.playSound(
                    null,
                    dragon.blockPosition(),
                    SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 0.85f,
                    1.0f + (dragon.getRandom().nextFloat() * 0.12f)
            );
        }

        // Fast & close follow ONLY while Cave Lantern Mode is active
        LivingEntity owner = dragon.getOwner();
        if (owner != null
                && owner.level() == serverLevel
                && dragon.getVehicle() == null
                && dragon.getControllingPassenger() == null
                && !dragon.isOrderedToSit()) {
            double distSq = dragon.distanceToSqr(owner);

            if (distSq > 16.0D * 16.0D) {
                Vec3 behind = owner.position().subtract(owner.getLookAngle().multiply(2.0D, 0.0D, 2.0D));
                dragon.moveTo(behind.x, owner.getY() + 0.35D, behind.z, owner.getYRot(), dragon.getXRot());
                dragon.getNavigation().stop();
                dragon.setDeltaMovement(owner.getDeltaMovement());
            } else if (distSq > 3.5D * 3.5D) {
                double speedModifier = distSq > 8.0D * 8.0D ? 2.25D : 1.75D;
                dragon.getNavigation().moveTo(owner, speedModifier);

                Vec3 toOwner = owner.position().add(0.0D, 0.45D, 0.0D).subtract(dragon.position());
                double dist = toOwner.length();
                if (dist > 3.5D) {
                    double pull = Math.min(0.52D, 0.16D + (dist * 0.025D));
                    Vec3 boost = toOwner.normalize().scale(pull);
                    dragon.setDeltaMovement(
                            dragon.getDeltaMovement().x * 0.62D + boost.x,
                            dragon.getDeltaMovement().y * 0.72D + boost.y,
                            dragon.getDeltaMovement().z * 0.62D + boost.z
                    );
                    dragon.hurtMarked = true;
                }
            }
        }

        if (dragon.tickCount % MOUTH_LANTERN_LIGHT.everyTicks() == 0) {
            Vec3 look = dragon.getLookAngle();
            Vec3 mouthPos = dragon.getEyePosition().add(look.scale(dragon.getBbWidth() * 0.65D + 0.4D));
            int key = mouthLightKey(dragon);
            LightScribe.of(serverLevel).illuminate(serverLevel, mouthPos, key, key, MOUTH_LANTERN_LIGHT, 1.0f);
        }

        if (dragon.tickCount % 35 == 0 && !serverLevel.canSeeSky(dragon.blockPosition())) {
            scanCaveHazardsAndOres(dragon, serverLevel);
        }
    }

    public static void onLevelTickPost(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel serverLevel) {
            LightScribe.of(serverLevel).tick(serverLevel);
        }
    }

    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel serverLevel && event.getEntity() instanceof DragonBase dragon) {
            LightScribe.of(serverLevel).release(serverLevel, mouthLightKey(dragon));
            LAST_WARNING_TICK.remove(dragon.getUUID());
        } else if (event.getLevel().isClientSide() && event.getEntity() instanceof DragonBase dragon) {
            CLIENT_LANTERN_ANIMATING.remove(dragon.getId());
        }
    }

    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity().level() instanceof ServerLevel serverLevel && event.getEntity() instanceof DragonBase dragon) {
            LightScribe.of(serverLevel).release(serverLevel, mouthLightKey(dragon));
            LAST_WARNING_TICK.remove(dragon.getUUID());
        }
    }

    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ServerLevel serverLevel = player.serverLevel();
            LightScribe.of(serverLevel).release(serverLevel, shoulderLightKey(player, true));
            LightScribe.of(serverLevel).release(serverLevel, shoulderLightKey(player, false));
        }
    }

    public static void tickClient(DragonBase dragon, HybridData data) {
        int id = dragon.getId();
        if (data.caveLantern()) {
            CLIENT_LANTERN_ANIMATING.add(id);
            dragon.getEntityData().set(FaunaBase.BREATH_IS_BREATHING, true);
            dragon.getEntityData().set(FaunaBase.BREATH_WINDUP_TICKS, 2);
            dragon.getEntityData().set(FaunaBase.PROJ_IS_CHARGING, true);

            if (dragon.tickCount % 3 == 0) {
                Vec3 look = dragon.getLookAngle();
                Vec3 mouth = dragon.getEyePosition().add(look.scale(dragon.getBbWidth() * 0.65D + 0.35D));
                dragon.level().addParticle(
                        ParticleTypes.SMALL_FLAME,
                        mouth.x + (dragon.getRandom().nextDouble() - 0.5D) * 0.18D,
                        mouth.y - 0.06D,
                        mouth.z + (dragon.getRandom().nextDouble() - 0.5D) * 0.18D,
                        look.x * 0.03D, 0.015D, look.z * 0.03D
                );
            }
        } else if (CLIENT_LANTERN_ANIMATING.remove(id)) {
            dragon.getEntityData().set(FaunaBase.BREATH_IS_BREATHING, false);
            dragon.getEntityData().set(FaunaBase.BREATH_WINDUP_TICKS, 0);
            dragon.getEntityData().set(FaunaBase.PROJ_IS_CHARGING, false);
        }
    }

    private static void scanCaveHazardsAndOres(DragonBase dragon, ServerLevel level) {
        LivingEntity owner = dragon.getOwner();
        if (!(owner instanceof ServerPlayer player) || player.distanceToSqr(dragon) > 400.0D) return;

        long now = level.getGameTime();
        long last = LAST_WARNING_TICK.getOrDefault(dragon.getUUID(), 0L);
        if (now - last < 120L) return;

        List<LivingEntity> hostiles = level.getEntitiesOfClass(
                LivingEntity.class,
                dragon.getBoundingBox().inflate(12.0D, 6.0D, 12.0D),
                e -> e.isAlive() && e instanceof Enemy && dragon.hasLineOfSight(e)
        );
        if (!hostiles.isEmpty()) {
            LivingEntity threat = hostiles.get(0);
            dragon.getLookControl().setLookAt(threat, 30.0f, 30.0f);
            level.playSound(null, dragon.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.NEUTRAL, 0.35f, 1.4f);
            player.displayClientMessage(
                    Component.literal("⚠ " + dragon.getDisplayName().getString() + " senses danger: " + threat.getDisplayName().getString() + "!").withStyle(ChatFormatting.RED),
                    false
            );
            LAST_WARNING_TICK.put(dragon.getUUID(), now);
            return;
        }

        BlockPos origin = dragon.blockPosition();
        BlockPos foundOre = null;
        BlockState foundOreState = null;
        BlockPos foundLava = null;

        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-8, -4, -8), origin.offset(8, 5, 8))) {
            BlockState state = level.getBlockState(pos);
            if (state.is(Blocks.LAVA) && foundLava == null) {
                foundLava = pos.immutable();
            } else if (isWatchedOre(player, state) && isExposedToAir(level, pos)) {
                foundOre = pos.immutable();
                foundOreState = state;
                break;
            }
        }

        if (foundOre != null && foundOreState != null) {
            dragon.getLookControl().setLookAt(foundOre.getX() + 0.5, foundOre.getY() + 0.5, foundOre.getZ() + 0.5, 30.0f, 30.0f);
            level.playSound(null, dragon.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.7f, 0.85f);
            player.displayClientMessage(
                    Component.literal("✦ " + dragon.getDisplayName().getString() + " spotted " + foundOreState.getBlock().getName().getString() + "!").withStyle(ChatFormatting.AQUA),
                    false
            );
            LAST_WARNING_TICK.put(dragon.getUUID(), now);
        } else if (foundLava != null) {
            dragon.getLookControl().setLookAt(foundLava.getX() + 0.5, foundLava.getY() + 0.5, foundLava.getZ() + 0.5, 30.0f, 30.0f);
            level.playSound(null, dragon.blockPosition(), SoundEvents.CAT_HISS, SoundSource.NEUTRAL, 0.55f, 0.75f);
            player.displayClientMessage(
                    Component.literal("🔥 " + dragon.getDisplayName().getString() + " warns of nearby lava!").withStyle(ChatFormatting.GOLD),
                    false
            );
            LAST_WARNING_TICK.put(dragon.getUUID(), now);
        }
    }

    private static boolean isHighTierOre(BlockState state) {
        return state.is(BlockTags.DIAMOND_ORES)
                || state.is(BlockTags.EMERALD_ORES)
                || state.is(Blocks.ANCIENT_DEBRIS);
    }

    private static boolean isExposedToAir(Level level, BlockPos pos) {
        return level.getBlockState(pos.above()).isAir()
                || level.getBlockState(pos.below()).isAir()
                || level.getBlockState(pos.north()).isAir()
                || level.getBlockState(pos.south()).isAir()
                || level.getBlockState(pos.east()).isAir()
                || level.getBlockState(pos.west()).isAir();
    }

    public static boolean isWatchedOre(ServerPlayer player, BlockState state) {
        OreWatchlistData watchlist = player.getData(HybridAttachments.ORE_WATCHLIST);
        ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (!watchlist.isEmpty()) {
            return watchlist.contains(blockId);
        }
        return state.is(BlockTags.DIAMOND_ORES)
                || state.is(BlockTags.EMERALD_ORES)
                || state.is(Blocks.ANCIENT_DEBRIS);
    }
}