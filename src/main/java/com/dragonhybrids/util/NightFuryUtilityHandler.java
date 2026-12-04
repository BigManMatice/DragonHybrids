package com.dragonhybrids.util;

import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class NightFuryUtilityHandler {

    private static final int CAVE_FOLLOW_COOLDOWN_TICKS = 160; // 8 seconds between cave-follow scans
    private static final int MANUAL_COOLDOWN_TICKS = 40;      // 2 seconds between Rattle-Staff scans
    private static final double CAVE_SCAN_RADIUS = 36.0D;
    private static final int MAX_CAVE_NODES = 320;
    private static final int GLOW_DURATION_TICKS = 200;       // 10 seconds

    private static final Map<UUID, Long> LAST_FOLLOW_PULSE = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_MANUAL_PULSE = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> GLOWING_DROPS_UNTIL = new ConcurrentHashMap<>();

    private record CaveNode(BlockPos pos, int depth) {}

    private NightFuryUtilityHandler() {}
    private static boolean hasRattlestaffInOffhand(Player player) {
        if (player == null) return false;
        ItemStack off = player.getOffhandItem();
        if (off.isEmpty()) return false;
        String clsName = off.getItem().getClass().getName().toLowerCase(Locale.ROOT);
        if (clsName.contains("rattlestaff") || clsName.contains("rattle_staff")) return true;
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(off.getItem());
        return id != null && (id.getPath().contains("rattlestaff") || id.getPath().contains("rattle_staff"));
    }

    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof Entity target)) return;
        InteractionResult result = handleInteract(target, event.getEntity(), event.getHand());
        if (result != null) {
            event.setCanceled(true);
            event.setCancellationResult(result);
        }
    }

    public static void tickServer(Entity entity, HybridData data) {
        if (!(entity instanceof net.magister.bookofdragons.entity.base.dragon.DragonBase dragon)) return;
        if (dragon.level().isClientSide() || !(dragon.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        cleanupExpiredDropGlow(serverLevel);

        if (!dragon.isAlive() || !dragon.isTame()) {
            return;
        }
        if (!isNightFuryOrHybrid(dragon, data)) {
            return;
        }

        boolean inCave = isInCave(dragon, serverLevel);
        if (inCave) {
            preventFleeingInCave(dragon);
        }

        if (isRidingOrRidden(dragon)) {
            return;
        }
        if (!inCave || !isFollowingInCave(dragon, serverLevel)) {
            return;
        }

        long now = serverLevel.getGameTime();
        Long last = LAST_FOLLOW_PULSE.get(dragon.getUUID());
        if (last == null || (now - last) >= CAVE_FOLLOW_COOLDOWN_TICKS) {
            LAST_FOLLOW_PULSE.put(dragon.getUUID(), now);
            triggerSingleCaveEcho(dragon, serverLevel, null, false);
        }
    }

    private static void preventFleeingInCave(net.magister.bookofdragons.entity.base.dragon.DragonBase dragon) {
        dragon.goalSelector.getAvailableGoals().removeIf(NightFuryUtilityHandler::isFleeGoal);
        if (dragon.getTarget() instanceof Enemy) {
            dragon.setTarget(null);
        }
    }

    private static boolean isFleeGoal(WrappedGoal wrapped) {
        if (wrapped == null) return false;
        if (wrapped.getGoal() instanceof AvoidEntityGoal<?>) return true;
        String cls = wrapped.getGoal().getClass().getName().toLowerCase();
        return cls.contains("avoid") || cls.contains("flee") || cls.contains("panic");
    }

            public static InteractionResult handleInteract(Entity target, Player player, InteractionHand hand) {
        if (!(target instanceof net.magister.bookofdragons.entity.base.dragon.DragonBase dragon)) return null;
        if (hand != InteractionHand.MAIN_HAND) return null;
        if (!player.isShiftKeyDown() || !player.getMainHandItem().isEmpty() || !hasRattlestaffInOffhand(player)) return null;
        if (!dragon.isTame() || !player.getUUID().equals(dragon.getOwnerUUID())) return null;        HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
        if (!isNightFuryOrHybrid(dragon, data)) return null;

        ItemStack held = player.getItemInHand(hand);
        if (!isRattleStaff(held)) {
            return null;
        }

        if (player.level().isClientSide() || !(player.level() instanceof ServerLevel serverLevel)) {
            return InteractionResult.SUCCESS;
        }

        if (isRidingOrRidden(dragon)) {
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(
                        Component.literal("Dismount before using cave echolocation.")
                                .withStyle(ChatFormatting.GRAY),
                        true
                );
            }
            return InteractionResult.CONSUME;
        }

        long now = serverLevel.getGameTime();
        Long prev = LAST_MANUAL_PULSE.get(dragon.getUUID());
        if (prev != null && (now - prev) < MANUAL_COOLDOWN_TICKS) {
            return InteractionResult.CONSUME;
        }

        if (!isInCave(dragon, serverLevel)) {
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(
                        Component.literal("Night Fury echolocation only works inside caves!")
                                .withStyle(ChatFormatting.GRAY),
                        true
                );
            }
            return InteractionResult.CONSUME;
        }

        LAST_MANUAL_PULSE.put(dragon.getUUID(), now);
        triggerSingleCaveEcho(dragon, serverLevel, player instanceof ServerPlayer sp ? sp : null, true);
        return InteractionResult.SUCCESS;
    }

    private static void triggerSingleCaveEcho(
            net.magister.bookofdragons.entity.base.dragon.DragonBase dragon,
            ServerLevel serverLevel,
            ServerPlayer notifyPlayer,
            boolean manual
    ) {
        Vec3 origin = dragon.getEyePosition();
        BlockPos startPos = dragon.blockPosition();
        serverLevel.playSound(null, startPos, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.NEUTRAL, 0.35f, 1.45f);
        serverLevel.playSound(null, startPos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.90f, 1.15f);

        // Flood-fill (BFS) through connected cave air/passable space to map twists, shafts, and tunnels
        Queue<CaveNode> queue = new ArrayDeque<>();
        Set<Long> visited = new HashSet<>();
        List<BlockPos> mappedAirBlocks = new java.util.ArrayList<>();

        BlockPos seed = isPassableCaveSpace(serverLevel, startPos) ? startPos : startPos.above();
        queue.add(new CaveNode(seed, 0));
        visited.add(seed.asLong());

        double maxRadiusSq = CAVE_SCAN_RADIUS * CAVE_SCAN_RADIUS;

        while (!queue.isEmpty() && mappedAirBlocks.size() < MAX_CAVE_NODES) {
            CaveNode current = queue.poll();
            BlockPos pos = current.pos;
            mappedAirBlocks.add(pos);

            int openNeighbors = 0;
            List<BlockPos> nextCandidates = new java.util.ArrayList<>();

            for (Direction dir : Direction.values()) {
                BlockPos next = pos.relative(dir);
                long packed = next.asLong();
                if (visited.contains(packed)) continue;
                if (next.distSqr(startPos) > maxRadiusSq) continue;
                if (!serverLevel.isLoaded(next)) continue;

                if (isPassableCaveSpace(serverLevel, next) && !isExposedSky(serverLevel, next)) {
                    visited.add(packed);
                    openNeighbors++;
                    nextCandidates.add(next);
                }
            }

            double cx = pos.getX() + 0.5D;
            double cy = pos.getY() + 0.25D;
            double cz = pos.getZ() + 0.5D;

            if (current.depth % 2 == 0) {
                serverLevel.sendParticles(ParticleTypes.END_ROD, cx, cy, cz, 1, 0.05D, 0.05D, 0.05D, 0.0D);
            }
            if (openNeighbors >= 3 && current.depth > 1) {
                serverLevel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, cx, cy + 0.2D, cz, 2, 0.08D, 0.08D, 0.08D, 0.0D);
            }

            for (BlockPos next : nextCandidates) {
                queue.add(new CaveNode(next, current.depth + 1));
            }
        }

        // Highlight nearby mobs, item drops, and interactable entities visible in the mapped cave
        AABB box = new AABB(origin, origin).inflate(CAVE_SCAN_RADIUS);
        long glowUntil = serverLevel.getGameTime() + GLOW_DURATION_TICKS;

        int threatCount = 0;
        int dropCount = 0;
        int interactableCount = 0;

        List<Entity> entities = serverLevel.getEntitiesOfClass(Entity.class, box, e -> e.isAlive() && !e.isSpectator());
        for (Entity entity : entities) {
            if (entity.getUUID().equals(dragon.getUUID())) continue;
            if (entity.distanceToSqr(origin) > maxRadiusSq) continue;

            Vec3 targetCenter = entity.position().add(0.0D, entity.getBbHeight() * 0.5D, 0.0D);
            if (!isReachableInMappedCave(serverLevel, origin, targetCenter, mappedAirBlocks)) {
                continue;
            }

            if (entity instanceof Enemy && entity instanceof LivingEntity living) {
                living.addEffect(new MobEffectInstance(MobEffects.GLOWING, GLOW_DURATION_TICKS, 0, true, false, true));
                spawnEntityBeacon(serverLevel, targetCenter, true);
                threatCount++;
            } else if (entity instanceof ItemEntity itemEntity) {
                itemEntity.setGlowingTag(true);
                GLOWING_DROPS_UNTIL.put(itemEntity.getUUID(), glowUntil);
                spawnEntityBeacon(serverLevel, targetCenter, false);
                dropCount++;
            } else if (isInteractableEntity(entity)) {
                spawnInteractableBeacon(serverLevel, targetCenter, false);
                interactableCount++;
            }
        }

        // Highlight nearby chests and interactable blocks adjacent to mapped cave air
        Set<Long> checkedBlocks = new HashSet<>();
        for (BlockPos airPos : mappedAirBlocks) {
            for (Direction dir : Direction.values()) {
                BlockPos candidate = airPos.relative(dir);
                long packed = candidate.asLong();
                if (!checkedBlocks.add(packed)) continue;
                if (!serverLevel.isLoaded(candidate)) continue;
                if (candidate.distSqr(startPos) > maxRadiusSq) continue;

                BlockState state = serverLevel.getBlockState(candidate);
                boolean isChest = isChestLikeBlock(state, serverLevel, candidate);
                boolean isInteractable = isChest || isInteractableBlock(state, serverLevel, candidate);
                if (!isInteractable) continue;

                Vec3 blockCenter = Vec3.atCenterOf(candidate);
                if (!hasClearLineOrHole(serverLevel, Vec3.atCenterOf(airPos), blockCenter)
                        && !hasClearLineOrHole(serverLevel, origin, blockCenter)) {
                    continue;
                }

                spawnInteractableBeacon(serverLevel, blockCenter, isChest);
                interactableCount++;
            }
        }

        ServerPlayer recipient = notifyPlayer;
        if (recipient == null && dragon.getOwner() instanceof ServerPlayer sp && sp.level() == serverLevel) {
            if (sp.distanceToSqr(origin) <= (maxRadiusSq * 1.4D) && (manual || threatCount > 0 || dropCount > 0 || interactableCount > 0)) {
                recipient = sp;
            }
        }

        if (recipient != null) {
            recipient.displayClientMessage(
                    Component.literal("Cave Echo: " + threatCount + " threat(s), " + dropCount + " drop(s), " + interactableCount + " chest/interactable(s)")
                            .withStyle(threatCount > 0 ? ChatFormatting.AQUA : ChatFormatting.GRAY),
                    true
            );
        }
    }

    private static boolean isChestLikeBlock(BlockState state, ServerLevel level, BlockPos pos) {
        Block block = state.getBlock();
        if (block instanceof ChestBlock || block instanceof EnderChestBlock) {
            return true;
        }
        BlockEntity be = level.getBlockEntity(pos);
        return be instanceof RandomizableContainerBlockEntity;
    }

    private static boolean isInteractableBlock(BlockState state, ServerLevel level, BlockPos pos) {
        Block block = state.getBlock();
        if (block instanceof DoorBlock
                || block instanceof TrapDoorBlock
                || block instanceof LeverBlock
                || block instanceof ButtonBlock) {
            return true;
        }
        return level.getBlockEntity(pos) != null;
    }

    private static boolean isInteractableEntity(Entity entity) {
        return entity instanceof AbstractMinecart || entity instanceof Boat;
    }

    private static void spawnInteractableBeacon(ServerLevel level, Vec3 pos, boolean isChest) {
        if (isChest) {
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.x, pos.y + 0.35D, pos.z, 10, 0.30D, 0.25D, 0.30D, 0.01D);
            level.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y + 0.45D, pos.z, 6, 0.20D, 0.25D, 0.20D, 0.01D);
        } else {
            level.sendParticles(ParticleTypes.ENCHANT, pos.x, pos.y + 0.35D, pos.z, 8, 0.25D, 0.25D, 0.25D, 0.02D);
        }
    }

    private static boolean isPassableCaveSpace(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty();
    }

    private static boolean isExposedSky(ServerLevel level, BlockPos pos) {
        return level.canSeeSky(pos) && level.getBrightness(LightLayer.SKY, pos) > 5;
    }

    private static boolean isReachableInMappedCave(ServerLevel level, Vec3 dragonOrigin, Vec3 targetCenter, List<BlockPos> mappedAirBlocks) {
        if (hasClearLineOrHole(level, dragonOrigin, targetCenter)) {
            return true;
        }
        for (int i = 0; i < mappedAirBlocks.size(); i += 3) {
            BlockPos airPos = mappedAirBlocks.get(i);
            Vec3 airCenter = Vec3.atCenterOf(airPos);
            if (airCenter.distanceToSqr(targetCenter) <= (10.0D * 10.0D) && hasClearLineOrHole(level, airCenter, targetCenter)) {
                return true;
            }
        }
        return false;
    }

    private static void spawnEntityBeacon(ServerLevel level, Vec3 pos, boolean isThreat) {
        if (isThreat) {
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pos.x, pos.y + 0.3D, pos.z, 8, 0.25D, 0.35D, 0.25D, 0.01D);
        } else {
            level.sendParticles(ParticleTypes.GLOW, pos.x, pos.y + 0.25D, pos.z, 10, 0.20D, 0.20D, 0.20D, 0.01D);
        }
    }

    private static boolean hasClearLineOrHole(ServerLevel level, Vec3 from, Vec3 to) {
        BlockHitResult clip = level.clip(new ClipContext(
                from,
                to,
                ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,
                CollisionContext.empty()
        ));
        if (clip.getType() != HitResult.Type.BLOCK) {
            return true;
        }
        return clip.getLocation().distanceToSqr(to) <= 1.25D;
    }

    private static boolean isRidingOrRidden(net.magister.bookofdragons.entity.base.dragon.DragonBase dragon) {
        return dragon.isPassenger() || dragon.isVehicle() || dragon.getControllingPassenger() != null;
    }

    private static boolean isFollowingInCave(net.magister.bookofdragons.entity.base.dragon.DragonBase dragon, ServerLevel level) {
        if (!isInCave(dragon, level)) return false;
        if (dragon.isOrderedToSit()) return false;
        LivingEntity owner = dragon.getOwner();
        return owner != null && owner.level() == level && dragon.distanceToSqr(owner) <= (24.0D * 24.0D);
    }

    private static void cleanupExpiredDropGlow(ServerLevel serverLevel) {
        if (GLOWING_DROPS_UNTIL.isEmpty()) return;
        long now = serverLevel.getGameTime();
        GLOWING_DROPS_UNTIL.entrySet().removeIf(entry -> {
            if (now >= entry.getValue()) {
                Entity entity = serverLevel.getEntity(entry.getKey());
                if (entity instanceof ItemEntity itemEntity && itemEntity.isAlive()) {
                    itemEntity.setGlowingTag(false);
                }
                return true;
            }
            return false;
        });
    }

    private static boolean isRattleStaff(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id == null) return false;
        String path = id.getPath().toLowerCase();
        return path.contains("rattle") && path.contains("staff");
    }

    private static boolean isInCave(net.magister.bookofdragons.entity.base.dragon.DragonBase dragon, ServerLevel level) {
        BlockPos pos = dragon.blockPosition();
        if (!level.canSeeSky(pos)) {
            return true;
        }
        return level.getBrightness(LightLayer.SKY, pos) <= 3 && pos.getY() < level.getSeaLevel() - 4;
    }

    private static boolean isNightFuryOrHybrid(net.magister.bookofdragons.entity.base.dragon.DragonBase dragon, HybridData data) {
        if (dragon instanceof net.magister.bookofdragons.entity.custom.dragon.NightfuryEntity) return true;
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(dragon.getType());
        if (id != null && id.getPath().contains("nightfury")) return true;
        if (data != null && data.isHybrid()) {
            if ("nightfury".equalsIgnoreCase(data.motherSpecies())
                    || "nightfury".equalsIgnoreCase(data.fatherSpecies())
                    || "nightfury".equalsIgnoreCase(data.abilitySpecies())
                    || "nightfury".equalsIgnoreCase(data.breathSpecies())) {
                return true;
            }
        }
        return false;
    }
}