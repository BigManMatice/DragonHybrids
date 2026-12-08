package com.dragonhybrids.util;

import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import com.dragonhybrids.mixin.client.FaunaRendererMixin;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.tags.BlockTags;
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
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class NightFuryUtilityHandler {

    private static final int CAVE_FOLLOW_COOLDOWN_TICKS = 600;
    private static final int MANUAL_COOLDOWN_TICKS = 40;
    private static final int ECHO_ANIM_DURATION_TICKS = 16;
    public static final int ECHO_SONAR_DURATION_TICKS = 180;
    private static final double CAVE_SCAN_RADIUS = 96.0D;
    private static final int GLOW_DURATION_TICKS = 200;
    private static final int MAX_ECHO_BLOCK_LIGHT = 4;

    private static final Map<UUID, Long> LAST_FOLLOW_PULSE = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_MANUAL_PULSE = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> GLOWING_DROPS_UNTIL = new ConcurrentHashMap<>();
    private static final Map<Integer, Long> CLIENT_LAST_ECHO_TICK = new ConcurrentHashMap<>();

    private NightFuryUtilityHandler() {}

        private static boolean hasRattlestaffInOffhand(net.minecraft.world.entity.player.Player player) {
        if (player == null) return false;
        net.minecraft.world.item.ItemStack off = player.getOffhandItem();
        if (off.isEmpty()) return false;
        String clsName = off.getItem().getClass().getName().toLowerCase(java.util.Locale.ROOT);
        if (clsName.contains("rattlestaff") || clsName.contains("rattle_staff")) return true;
        net.minecraft.resources.ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(off.getItem());
        return id != null && (id.getPath().contains("rattlestaff") || id.getPath().contains("rattle_staff"));
    }

    private static boolean isRattlestaffAbilityTrigger(net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand) {
        if (player == null || !player.isShiftKeyDown() || !hasRattlestaffInOffhand(player)) return false;
        return hand == net.minecraft.world.InteractionHand.OFF_HAND
                || (hand == net.minecraft.world.InteractionHand.MAIN_HAND && player.getMainHandItem().isEmpty());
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
        if (isRidingOrRidden(dragon)) {
            return;
        }
        if (!isNightFuryOrHybrid(dragon, data)) {
            return;
        }
        if (!isFollowingInCave(dragon, serverLevel)) {
            return;
        }

        long now = serverLevel.getGameTime();
        Long last = LAST_FOLLOW_PULSE.get(dragon.getUUID());
        if (last == null || (now - last) >= CAVE_FOLLOW_COOLDOWN_TICKS) {
            LAST_FOLLOW_PULSE.put(dragon.getUUID(), now);
            triggerSingleCaveEcho(dragon, serverLevel, null, false);
        }
    }

    public static InteractionResult handleInteract(Entity target, Player player, InteractionHand hand) {
        if (!isRattlestaffAbilityTrigger(player, hand)) return null;
        if (!(target instanceof net.magister.bookofdragons.entity.base.dragon.DragonBase dragon)) return null;
        if (!isRattlestaffAbilityTrigger(player, hand)) return null;
        if (!dragon.isTame() || !player.getUUID().equals(dragon.getOwnerUUID())) return null;

        HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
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

    public static void notifyEchoPulseClient(int entityId, long gameTime) {
        CLIENT_LAST_ECHO_TICK.put(entityId, gameTime);
    }

    public static long getLastEchoPulseTime(int entityId) {
        return CLIENT_LAST_ECHO_TICK.getOrDefault(entityId, Long.MIN_VALUE);
    }

    public static boolean isEchoAnimating(int entityId, long currentGameTime) {
        long elapsed = currentGameTime - getLastEchoPulseTime(entityId);
        return elapsed >= 0 && elapsed <= ECHO_ANIM_DURATION_TICKS;
    }

    public static float getEchoProgress(int entityId, long currentGameTime, float partialTick) {
        double exactElapsed = (currentGameTime + partialTick) - getLastEchoPulseTime(entityId);
        if (exactElapsed < 0.0 || exactElapsed > ECHO_ANIM_DURATION_TICKS) {
            return -1.0f;
        }
        return (float) (exactElapsed / ECHO_ANIM_DURATION_TICKS);
    }

    private static void triggerSingleCaveEcho(
            net.magister.bookofdragons.entity.base.dragon.DragonBase dragon,
            ServerLevel serverLevel,
            ServerPlayer notifyPlayer,
            boolean manual
    ) {
        Vec3 origin = dragon.getEyePosition();
        Vec3 look = dragon.getLookAngle().normalize();
        Vec3 mouthOrigin = origin.add(look.scale(0.85D));

        serverLevel.playSound(null, dragon.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.NEUTRAL, 0.30f, 1.55f);
        serverLevel.playSound(null, dragon.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.95f, 1.25f);
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                dragon,
                new com.dragonhybrids.network.NightFuryEchoPulsePayload(dragon.getId(), origin.x, origin.y, origin.z, serverLevel.getGameTime(), ECHO_SONAR_DURATION_TICKS)
        );
        serverLevel.playSound(null, dragon.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.NEUTRAL, 0.35f, 0.65f);

        serverLevel.sendParticles(ParticleTypes.SONIC_BOOM, mouthOrigin.x, mouthOrigin.y, mouthOrigin.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        serverLevel.sendParticles(ParticleTypes.END_ROD, mouthOrigin.x, mouthOrigin.y, mouthOrigin.z, 10, 0.20D, 0.20D, 0.20D, 0.04D);

        int rays = 36;
        for (int i = 0; i < rays; i++) {
            double yaw = (Math.PI * 2.0D * i) / rays;
            for (double pitch : new double[]{-0.65D, -0.28D, 0.0D, 0.28D, 0.65D}) {
                double cosPitch = Math.cos(pitch);
                Vec3 dir = new Vec3(
                        Math.cos(yaw) * cosPitch,
                        Math.sin(pitch),
                        Math.sin(yaw) * cosPitch
                ).normalize();

                Vec3 end = origin.add(dir.scale(CAVE_SCAN_RADIUS));
                BlockHitResult hit = serverLevel.clip(new ClipContext(
                        origin,
                        end,
                        ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE,
                        CollisionContext.empty()
                ));

                double reach = hit.getType() == HitResult.Type.BLOCK
                        ? hit.getLocation().distanceTo(origin)
                        : CAVE_SCAN_RADIUS;

                boolean deepPassage = reach > 8.0D;
                int stepCount = Math.min(18, Math.max(4, (int) (reach / 2.5D)));
                for (int s = 1; s <= stepCount; s++) {
                    double t = (reach * s) / stepCount;
                    Vec3 p = origin.add(dir.scale(t));
                    if (deepPassage) {
                        serverLevel.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 1, 0.03D, 0.03D, 0.03D, 0.0D);
                        if (s % 4 == 0) {
                            serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 1, 0.04D, 0.04D, 0.04D, 0.01D);
                        }
                    } else if (s == stepCount) {
                        serverLevel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.x, p.y, p.z, 1, 0.05D, 0.05D, 0.05D, 0.0D);
                    }
                }
            }
        }

        AABB box = new AABB(origin, origin).inflate(CAVE_SCAN_RADIUS);
        long glowUntil = serverLevel.getGameTime() + GLOW_DURATION_TICKS;
        double maxDistSq = CAVE_SCAN_RADIUS * CAVE_SCAN_RADIUS;

        int threatCount = 0;
        int dropCount = 0;

        List<Entity> entities = serverLevel.getEntitiesOfClass(Entity.class, box, e -> e.isAlive() && !e.isSpectator());
        for (Entity entity : entities) {
            if (entity.getUUID().equals(dragon.getUUID())) continue;
            if (entity.distanceToSqr(origin) > maxDistSq) continue;

            Vec3 targetCenter = entity.position().add(0.0D, entity.getBbHeight() * 0.5D, 0.0D);
            if (!hasClearLineOrHole(serverLevel, origin, targetCenter)) {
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
            }
        }

        ServerPlayer recipient = notifyPlayer;
        if (recipient == null && dragon.getOwner() instanceof ServerPlayer sp && sp.level() == serverLevel) {
            if (sp.distanceToSqr(origin) <= (CAVE_SCAN_RADIUS * CAVE_SCAN_RADIUS * 1.4D) && (manual || threatCount > 0 || dropCount > 0)) {
                recipient = sp;
            }
        }

        if (recipient != null) {
            recipient.displayClientMessage(
                    Component.literal("Cave Echo: " + threatCount + " threat(s), " + dropCount + " drop(s) marked")
                            .withStyle(threatCount > 0 ? ChatFormatting.AQUA : ChatFormatting.GRAY),
                    true
            );
        }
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
        if (dragon.isOrderedToSit() || dragon.isInSittingPose()) return false;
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

    private static boolean hasActiveCaveLanternNearby(net.magister.bookofdragons.entity.base.dragon.DragonBase dragon, ServerLevel level) {
        HybridData selfData = dragon.getData(HybridAttachments.HYBRID_DATA);
        if (selfData != null && selfData.caveLantern()) {
            return true;
        }

        AABB searchBox = dragon.getBoundingBox().inflate(18.0D);
        for (net.magister.bookofdragons.entity.base.dragon.DragonBase other : level.getEntitiesOfClass(
                net.magister.bookofdragons.entity.base.dragon.DragonBase.class, searchBox)) {
            if (!other.isAlive() || !other.isTame()) continue;
            HybridData otherData = other.getData(HybridAttachments.HYBRID_DATA);
            if (otherData != null && otherData.caveLantern()) {
                return true;
            }
        }

        for (Player player : level.getEntitiesOfClass(Player.class, searchBox)) {
            if (player.getShoulderEntityLeft().getBoolean("DragonHybridsLanternOn")
                    || player.getShoulderEntityRight().getBoolean("DragonHybridsLanternOn")) {
                return true;
            }
        }
        return false;
    }

    private static boolean isInCave(net.magister.bookofdragons.entity.base.dragon.DragonBase dragon, ServerLevel level) {
        BlockPos pos = dragon.blockPosition();
        if (level.canSeeSky(pos)) {
            return false;
        }

        // Reject surface overhangs, trees, or windowed buildings
        if (level.getBrightness(LightLayer.SKY, pos) > 2) {
            return false;
        }

        boolean ignoreLanternLight = hasActiveCaveLanternNearby(dragon, level);

        // Reject lit areas or underground bases unless light comes from a dragon's Cave Lantern Mode
        if (!ignoreLanternLight && (level.getBrightness(LightLayer.BLOCK, pos) > MAX_ECHO_BLOCK_LIGHT
                || level.getBrightness(LightLayer.BLOCK, pos.above()) > MAX_ECHO_BLOCK_LIGHT)) {
            return false;
        }

        // Verify the ceiling overhead is natural terrain (not a building or base ceiling)
        int naturalCeilingBlocks = 0;
        int maxScanY = Math.min(level.getMaxBuildHeight() - 1, pos.getY() + 24);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = pos.getY() + 1; y <= maxScanY; y++) {
            cursor.set(pos.getX(), y, pos.getZ());
            BlockState state = level.getBlockState(cursor);
            if (state.isAir() || state.is(Blocks.LIGHT)) {
                if (!ignoreLanternLight && level.getBrightness(LightLayer.BLOCK, cursor) > MAX_ECHO_BLOCK_LIGHT) {
                    return false;
                }
                continue;
            }
            if (isBuildingOrBaseBlock(state)) {
                return false;
            }
            if (isNaturalCaveBlock(state)) {
                naturalCeilingBlocks++;
                if (naturalCeilingBlocks >= 2) {
                    break;
                }
            }
        }
        if (naturalCeilingBlocks < 2) {
            return false;
        }

        // Sample surrounding walls/floor/air within 6 blocks to reject underground bases
        int naturalSurroundings = 0;
        int baseSurroundings = 0;
        for (Direction dir : Direction.values()) {
            for (int dist = 1; dist <= 6; dist++) {
                cursor.setWithOffset(pos, dir.getStepX() * dist, dir.getStepY() * dist, dir.getStepZ() * dist);
                BlockState state = level.getBlockState(cursor);
                if (state.isAir() || state.is(Blocks.LIGHT)) {
                    if (!ignoreLanternLight && level.getBrightness(LightLayer.BLOCK, cursor) > MAX_ECHO_BLOCK_LIGHT) {
                        return false;
                    }
                    continue;
                }
                if (isBuildingOrBaseBlock(state)) {
                    baseSurroundings++;
                } else if (isNaturalCaveBlock(state)) {
                    naturalSurroundings++;
                }
                break;
            }
        }

        if (baseSurroundings > 0 || naturalSurroundings < 3) {
            return false;
        }

        return pos.getY() < level.getSeaLevel() - 6 || level.getBrightness(LightLayer.SKY, pos) <= 1;
    }

    private static boolean isNaturalCaveBlock(BlockState state) {
        return state.is(BlockTags.BASE_STONE_OVERWORLD)
                || state.is(BlockTags.BASE_STONE_NETHER)
                || state.is(BlockTags.DIRT)
                || state.is(BlockTags.SAND)
                || state.is(BlockTags.TERRACOTTA)
                || state.is(BlockTags.COAL_ORES)
                || state.is(BlockTags.IRON_ORES)
                || state.is(BlockTags.COPPER_ORES)
                || state.is(BlockTags.GOLD_ORES)
                || state.is(BlockTags.REDSTONE_ORES)
                || state.is(BlockTags.LAPIS_ORES)
                || state.is(BlockTags.DIAMOND_ORES)
                || state.is(BlockTags.EMERALD_ORES)
                || state.is(Blocks.GRAVEL)
                || state.is(Blocks.CLAY)
                || state.is(Blocks.SANDSTONE)
                || state.is(Blocks.RED_SANDSTONE)
                || state.is(Blocks.CALCITE)
                || state.is(Blocks.SMOOTH_BASALT)
                || state.is(Blocks.AMETHYST_BLOCK)
                || state.is(Blocks.BUDDING_AMETHYST)
                || state.is(Blocks.DRIPSTONE_BLOCK)
                || state.is(Blocks.POINTED_DRIPSTONE)
                || state.is(Blocks.MOSS_BLOCK)
                || state.is(Blocks.SCULK)
                || state.is(Blocks.OBSIDIAN)
                || state.is(Blocks.CRYING_OBSIDIAN)
                || state.is(Blocks.ICE)
                || state.is(Blocks.PACKED_ICE)
                || state.is(Blocks.BLUE_ICE)
                || state.is(Blocks.SNOW_BLOCK);
    }

    private static boolean isBuildingOrBaseBlock(BlockState state) {
        if (state.isAir() || state.is(Blocks.LIGHT)) {
            return false;
        }
        ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (blockId != null && "liberanimalium".equals(blockId.getNamespace())) {
            return false;
        }
        return state.getLightEmission() > MAX_ECHO_BLOCK_LIGHT
                || state.is(BlockTags.PLANKS)
                || state.is(BlockTags.LOGS)
                || state.is(BlockTags.WOOL)
                || state.is(BlockTags.SLABS)
                || state.is(BlockTags.STAIRS)
                || state.is(BlockTags.DOORS)
                || state.is(BlockTags.TRAPDOORS)
                || state.is(BlockTags.FENCES)
                || state.is(BlockTags.WALLS)
                || state.is(BlockTags.BEDS)
                || state.is(BlockTags.WOOL_CARPETS)
                || state.is(BlockTags.CANDLES)
                || state.is(BlockTags.CAMPFIRES)
                || state.is(Blocks.TORCH)
                || state.is(Blocks.WALL_TORCH)
                || state.is(Blocks.SOUL_TORCH)
                || state.is(Blocks.SOUL_WALL_TORCH)
                || state.is(Blocks.LANTERN)
                || state.is(Blocks.SOUL_LANTERN)
                || state.is(Blocks.GLOWSTONE)
                || state.is(Blocks.SEA_LANTERN)
                || state.is(Blocks.SHROOMLIGHT)
                || state.is(Blocks.REDSTONE_LAMP)
                || state.is(Blocks.COBBLESTONE)
                || state.is(Blocks.MOSSY_COBBLESTONE)
                || state.is(Blocks.STONE_BRICKS)
                || state.is(Blocks.MOSSY_STONE_BRICKS)
                || state.is(Blocks.CRACKED_STONE_BRICKS)
                || state.is(Blocks.CHISELED_STONE_BRICKS)
                || state.is(Blocks.DEEPSLATE_BRICKS)
                || state.is(Blocks.DEEPSLATE_TILES)
                || state.is(Blocks.POLISHED_DEEPSLATE)
                || state.is(Blocks.POLISHED_ANDESITE)
                || state.is(Blocks.POLISHED_DIORITE)
                || state.is(Blocks.POLISHED_GRANITE)
                || state.is(Blocks.BRICKS)
                || state.is(Blocks.GLASS)
                || state.is(Blocks.GLASS_PANE)
                || state.is(Blocks.CRAFTING_TABLE)
                || state.is(Blocks.FURNACE)
                || state.is(Blocks.BLAST_FURNACE)
                || state.is(Blocks.SMOKER)
                || state.is(Blocks.CHEST)
                || state.is(Blocks.BARREL);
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
