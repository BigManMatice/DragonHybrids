package com.dragonhybrids.util;

import com.dragonhybrids.DragonHybridsMod;
import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import com.dragonhybrids.network.WhisperingDeathSonarPayload;
import com.dragonhybrids.network.WhisperingDeathSonarPayload.SonarNode;
import net.magister.bookofdragons.entity.custom.dragon.WhisperingDeathEntity;
import net.magister.liberanimalium.sound.FaunaSoundHelper;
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
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.entity.TrialSpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@EventBusSubscriber(modid = DragonHybridsMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class WhisperingDeathUtilityHandler {

    private static final int COOLDOWN_TICKS = 30;
    private static final int SONAR_DURATION_TICKS = 240; // 12 seconds
    private static final int SCAN_RADIUS_XZ = 40;
    private static final int SCAN_RADIUS_Y = 28;
    private static final int MAX_SONAR_NODES = 8;

    // Short-burst high-speed mounted burrowing (4 seconds active, 6 seconds recovery)
    private static final int BURROW_BURST_TICKS = 80;
    private static final int BURROW_COOLDOWN_TICKS = 120;
    private static final double BURROW_SPEED = 0.72D;

    public enum SonarMode {
        ORES("ores", "Ore Veins"),
        CAVERNS("cavern", "Hidden Caverns"),
        DUNGEONS("dungeon", "Dungeons & Vaults");

        final String key;
        final String label;

        SonarMode(String key, String label) {
            this.key = key;
            this.label = label;
        }

        SonarMode next() {
            SonarMode[] vals = values();
            return vals[(this.ordinal() + 1) % vals.length];
        }
    }

    private record BurrowState(int remainingTicks, int cooldownTicks, Vec3 lockedDir) {}

    private static final Map<UUID, Long> LAST_PULSE_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, SonarMode> DRAGON_SONAR_MODE = new ConcurrentHashMap<>();
    private static final Map<UUID, BurrowState> ACTIVE_BURROWS = new ConcurrentHashMap<>();

    private WhisperingDeathUtilityHandler() {}

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        InteractionResult result = handleInteract(event.getTarget(), event.getEntity(), event.getHand());
        if (result != null && result.consumesAction()) {
            event.setCancellationResult(result);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof DragonBase dragon) {
            UUID id = dragon.getUUID();
            LAST_PULSE_TICK.remove(id);
            DRAGON_SONAR_MODE.remove(id);
            ACTIVE_BURROWS.remove(id);
        }
    }

    public static void tickServer(DragonBase dragon, HybridData data) {
        if (dragon == null || dragon.level().isClientSide() || !(dragon.level() instanceof ServerLevel level)) {
            return;
        }
        UUID id = dragon.getUUID();
        if (!dragon.isAlive() || dragon.isRemoved() || !dragon.isTame()) {
            LAST_PULSE_TICK.remove(id);
            DRAGON_SONAR_MODE.remove(id);
            ACTIVE_BURROWS.remove(id);
            return;
        }
        if (!isWhisperingDeathOrHybrid(dragon, data)) {
            return;
        }

        tickMountedBurrowBurst(dragon, level);

        Long last = LAST_PULSE_TICK.get(id);
        if (last != null && (level.getGameTime() - last) < 60 && dragon.tickCount % 6 == 0) {
            level.sendParticles(
                    ParticleTypes.MYCELIUM,
                    dragon.getX(),
                    dragon.getY() + 0.15D,
                    dragon.getZ(),
                    6,
                    0.85D,
                    0.15D,
                    0.85D,
                    0.01D
            );
        }
    }

    private static void tickMountedBurrowBurst(DragonBase dragon, ServerLevel level) {
        UUID id = dragon.getUUID();
        BurrowState state = ACTIVE_BURROWS.get(id);
        if (state == null) return;

        LivingEntity rider = dragon.getControllingPassenger();
        if (state.remainingTicks() > 0) {
            if (!(rider instanceof Player)) {
                ACTIVE_BURROWS.remove(id);
                return;
            }

            Vec3 look = rider.getLookAngle();
            Vec3 dir = new Vec3(look.x, look.y * 0.45D, look.z);
            if (dir.lengthSqr() < 1.0E-4D) {
                dir = state.lockedDir();
            } else {
                dir = dir.normalize();
            }

            dragon.setDeltaMovement(dir.x * BURROW_SPEED, dir.y * BURROW_SPEED * 0.65D, dir.z * BURROW_SPEED);
            dragon.hurtMarked = true;

            Direction forward = Direction.getNearest(dir.x, 0.0D, dir.z);
            Direction right = forward.getClockWise();
            BlockPos frontCenter = dragon.blockPosition().relative(forward, 2).above(1);

            boolean brokeAny = false;
            for (int dy = -1; dy <= 2; dy++) {
                for (int side = -1; side <= 1; side++) {
                    BlockPos pos = frontCenter.above(dy).relative(right, side);
                    BlockState blockState = level.getBlockState(pos);
                    if (isBurrowableBlock(level, pos, blockState)) {
                        level.destroyBlock(pos, true, dragon);
                        brokeAny = true;
                    }
                }
            }

            if (brokeAny && dragon.tickCount % 2 == 0) {
                level.playSound(null, frontCenter, SoundEvents.GRAVEL_BREAK, SoundSource.BLOCKS, 0.9f, 0.85f);
                level.sendParticles(
                        ParticleTypes.CAMPFIRE_COSY_SMOKE,
                        frontCenter.getX() + 0.5D,
                        frontCenter.getY() + 0.5D,
                        frontCenter.getZ() + 0.5D,
                        8,
                        0.75D,
                        0.75D,
                        0.75D,
                        0.03D
                );
            }

            int nextRem = state.remainingTicks() - 1;
            if (nextRem > 0) {
                ACTIVE_BURROWS.put(id, new BurrowState(nextRem, state.cooldownTicks(), dir));
            } else {
                ACTIVE_BURROWS.put(id, new BurrowState(0, BURROW_COOLDOWN_TICKS, dir));
                if (rider instanceof ServerPlayer sp) {
                    sp.displayClientMessage(
                            Component.literal(dragon.getDisplayName().getString() + " burrow burst finished (cooling down)")
                                    .withStyle(ChatFormatting.YELLOW),
                            true
                    );
                }
            }
            return;
        }

        int nextCd = state.cooldownTicks() - 1;
        if (nextCd > 0) {
            ACTIVE_BURROWS.put(id, new BurrowState(0, nextCd, state.lockedDir()));
        } else {
            ACTIVE_BURROWS.remove(id);
        }
    }

    private static boolean isBurrowableBlock(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()) {
            return false;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        String path = id != null ? id.getPath() : "";

        // Never break deepslate or deepslate variants
        if (path.contains("deepslate") || state.is(Blocks.DEEPSLATE) || state.is(Blocks.COBBLED_DEEPSLATE)) {
            return false;
        }

        float destroySpeed = state.getDestroySpeed(level, pos);
        if (destroySpeed < 0.0f || destroySpeed > 10.0f) {
            return false;
        }

        // Breaks all ores (except deepslate ores caught above), dirt, and normal stone
        if (state.is(Tags.Blocks.ORES)) {
            return true;
        }

        return state.is(BlockTags.DIRT)
                || state.is(BlockTags.SAND)
                || state.is(BlockTags.TERRACOTTA)
                || state.is(Blocks.STONE)
                || state.is(Blocks.COBBLESTONE)
                || state.is(Blocks.GRANITE)
                || state.is(Blocks.DIORITE)
                || state.is(Blocks.ANDESITE)
                || state.is(Blocks.TUFF)
                || state.is(Blocks.CALCITE)
                || state.is(Blocks.SANDSTONE)
                || state.is(Blocks.RED_SANDSTONE)
                || state.is(Blocks.GRAVEL);
    }

    public static InteractionResult handleInteract(Entity target, Player player, InteractionHand hand) {
        if (!(target instanceof DragonBase dragon)) return null;
        if (player == null || !player.isShiftKeyDown() || !hasRattlestaffInOffhand(player)) return null;
        if (!dragon.isTame() || !player.getUUID().equals(dragon.getOwnerUUID())) return null;

        ItemStack mainHand = player.getMainHandItem();
        boolean validHand = hand == InteractionHand.OFF_HAND
                || (hand == InteractionHand.MAIN_HAND && (mainHand.isEmpty() || !isRattleStaffStack(mainHand)));
        if (!validHand) return null;

        HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
        if (!isWhisperingDeathOrHybrid(dragon, data)) return null;

        if (player.level().isClientSide() || !(player.level() instanceof ServerLevel level)) {
            return InteractionResult.SUCCESS;
        }

        // If riding the Whispering Death, launch a short-duration high-speed underground burrow burst
        if (player.getVehicle() == dragon) {
            BurrowState existing = ACTIVE_BURROWS.get(dragon.getUUID());
            if (existing != null && existing.cooldownTicks() > 0) {
                if (player instanceof ServerPlayer sp) {
                    int secs = Math.max(1, (existing.cooldownTicks() + 19) / 20);
                    sp.displayClientMessage(
                            Component.literal("Burrow burst recharging (" + secs + "s)")
                                    .withStyle(ChatFormatting.YELLOW),
                            true
                    );
                }
                return InteractionResult.CONSUME;
            }
            Vec3 look = player.getLookAngle().normalize();
            ACTIVE_BURROWS.put(dragon.getUUID(), new BurrowState(BURROW_BURST_TICKS, 0, look));
            level.playSound(null, dragon.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.NEUTRAL, 0.45f, 0.85f);
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(
                        Component.literal(dragon.getDisplayName().getString() + " — BURROW BURST (4s through dirt, stone & ores!)")
                                .withStyle(ChatFormatting.GOLD),
                        true
                );
            }
            return InteractionResult.SUCCESS;
        }

        long now = level.getGameTime();
        Long prev = LAST_PULSE_TICK.get(dragon.getUUID());
        if (prev != null && (now - prev) < COOLDOWN_TICKS) {
            return InteractionResult.CONSUME;
        }
        LAST_PULSE_TICK.put(dragon.getUUID(), now);

        SonarMode mode;
        Set<Item> specificOreItems = Set.of();
        String filterLabel = null;

        if (!mainHand.isEmpty() && !isRattleStaffStack(mainHand)) {
            mode = SonarMode.ORES;
            DRAGON_SONAR_MODE.put(dragon.getUUID(), mode);
            specificOreItems = resolveOreFilterItems(level, mainHand.getItem());
            filterLabel = mainHand.getItem().getDescription().getString();
        } else {
            SonarMode current = DRAGON_SONAR_MODE.get(dragon.getUUID());
            mode = (current == null) ? SonarMode.ORES : current.next();
            DRAGON_SONAR_MODE.put(dragon.getUUID(), mode);
        }

        List<SonarNode> detected = switch (mode) {
            case ORES -> scanOreVeins(level, dragon.blockPosition(), specificOreItems);
            case CAVERNS -> scanHiddenCaverns(level, dragon.blockPosition());
            case DUNGEONS -> scanDungeonsAndVaults(level, dragon.blockPosition());
        };

        PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                dragon,
                new WhisperingDeathSonarPayload(dragon.getId(), mode.key, SONAR_DURATION_TICKS, detected)
        );

        FaunaSoundHelper.play(dragon, "roar");
        level.playSound(null, dragon.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.NEUTRAL, 0.35f, 0.65f);
        level.playSound(null, dragon.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.NEUTRAL, 0.9f, 0.7f);

        if (player instanceof ServerPlayer serverPlayer) {
            String title = filterLabel != null
                    ? "Seismic Sonar [" + filterLabel + "]"
                    : "Seismic Sonar [" + mode.label + "]";
            if (detected.isEmpty()) {
                serverPlayer.displayClientMessage(
                        Component.literal(dragon.getDisplayName().getString() + " " + title + " -> no pockets within " + SCAN_RADIUS_XZ + "m")
                                .withStyle(ChatFormatting.GRAY),
                        true
                );
            } else {
                SonarNode closest = detected.get(0);
                int dist = (int) Math.round(Math.sqrt(closest.pos().distSqr(dragon.blockPosition())));
                String extra = detected.size() > 1 ? " (+" + (detected.size() - 1) + " more)" : "";
                serverPlayer.displayClientMessage(
                        Component.literal(dragon.getDisplayName().getString() + " " + title + " -> " + closest.label() + " (" + dist + "m)" + extra)
                                .withStyle(ChatFormatting.GOLD),
                        true
                );
            }
        }

        return InteractionResult.SUCCESS;
    }

    private static Set<Item> resolveOreFilterItems(ServerLevel level, Item heldItem) {
        Set<Item> items = new HashSet<>();
        items.add(heldItem);
        for (Item candidate : BuiltInRegistries.ITEM) {
            var recipeOpt = level.getRecipeManager().getRecipeFor(
                    RecipeType.SMELTING,
                    new SingleRecipeInput(new ItemStack(candidate)),
                    level
            );
            if (recipeOpt.isPresent()) {
                ItemStack res = recipeOpt.get().value().getResultItem(level.registryAccess());
                if (!res.isEmpty() && res.is(heldItem)) {
                    items.add(candidate);
                }
            }
        }
        return items;
    }

    private static List<SonarNode> scanOreVeins(ServerLevel level, BlockPos origin, Set<Item> specificFilter) {
        int minX = origin.getX() - SCAN_RADIUS_XZ;
        int maxX = origin.getX() + SCAN_RADIUS_XZ;
        int minY = Math.max(level.getMinBuildHeight(), origin.getY() - SCAN_RADIUS_Y);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, origin.getY() + SCAN_RADIUS_Y);
        int minZ = origin.getZ() - SCAN_RADIUS_XZ;
        int maxZ = origin.getZ() + SCAN_RADIUS_XZ;

        Set<BlockPos> matchingOres = new HashSet<>();
        int minChunkX = minX >> 4;
        int maxChunkX = maxX >> 4;
        int minChunkZ = minZ >> 4;
        int maxChunkZ = maxZ >> 4;

        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                if (!level.hasChunk(cx, cz)) continue;
                LevelChunk chunk = level.getChunk(cx, cz);
                LevelChunkSection[] sections = chunk.getSections();
                for (int secIdx = 0; secIdx < sections.length; secIdx++) {
                    LevelChunkSection section = sections[secIdx];
                    if (section == null || section.hasOnlyAir()) continue;
                    int secMinY = level.getSectionYFromSectionIndex(secIdx) << 4;
                    int secMaxY = secMinY + 15;
                    if (secMaxY < minY || secMinY > maxY) continue;

                    int startY = Math.max(minY, secMinY);
                    int endY = Math.min(maxY, secMaxY);
                    int startX = Math.max(minX, cx << 4);
                    int endX = Math.min(maxX, (cx << 4) + 15);
                    int startZ = Math.max(minZ, cz << 4);
                    int endZ = Math.min(maxZ, (cz << 4) + 15);

                    for (int y = startY; y <= endY; y++) {
                        for (int x = startX; x <= endX; x++) {
                            for (int z = startZ; z <= endZ; z++) {
                                BlockState state = section.getBlockState(x & 15, y & 15, z & 15);
                                if (isTargetOre(level, state, specificFilter)) {
                                    matchingOres.add(new BlockPos(x, y, z));
                                }
                            }
                        }
                    }
                }
            }
        }

        Set<BlockPos> visited = new HashSet<>();
        List<SonarNode> veins = new ArrayList<>();
        for (BlockPos seed : matchingOres) {
            if (!visited.add(seed)) continue;

            BlockState seedState = level.getBlockState(seed);
            Block seedBlock = seedState.getBlock();
            ArrayDeque<BlockPos> queue = new ArrayDeque<>();
            queue.add(seed);

            BlockPos closestInVein = seed;
            double bestDistSq = seed.distSqr(origin);
            int count = 0;

            while (!queue.isEmpty() && count < 32) {
                BlockPos cur = queue.poll();
                count++;
                double dSq = cur.distSqr(origin);
                if (dSq < bestDistSq) {
                    bestDistSq = dSq;
                    closestInVein = cur;
                }
                for (Direction dir : Direction.values()) {
                    BlockPos adj = cur.relative(dir);
                    if (matchingOres.contains(adj) && level.getBlockState(adj).getBlock() == seedBlock && visited.add(adj)) {
                        queue.add(adj);
                    }
                }
            }

            int color = classifyOreColor(seedBlock);
            String label = seedBlock.getName().getString() + " (" + count + ")";
            veins.add(new SonarNode(closestInVein, color, count, label));
        }

        veins.sort(Comparator.comparingDouble(n -> n.pos().distSqr(origin)));
        return veins.size() > MAX_SONAR_NODES ? veins.subList(0, MAX_SONAR_NODES) : veins;
    }

    private static boolean isTargetOre(ServerLevel level, BlockState state, Set<Item> specificFilter) {
        if (state.isAir()) return false;
        boolean isOre = state.is(Tags.Blocks.ORES) || state.is(Blocks.ANCIENT_DEBRIS);
        if (!isOre && specificFilter.isEmpty()) return false;

        if (specificFilter.isEmpty()) {
            return true;
        }
        Block block = state.getBlock();
        if (specificFilter.contains(block.asItem())) return true;
        List<ItemStack> drops = Block.getDrops(state, level, BlockPos.ZERO, null);
        for (ItemStack drop : drops) {
            if (!drop.isEmpty() && specificFilter.contains(drop.getItem())) {
                return true;
            }
        }
        return false;
    }

    private static int classifyOreColor(Block block) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        String path = id != null ? id.getPath() : "";
        if (path.contains("diamond")) return 0x3CE8FF;
        if (path.contains("emerald")) return 0x2CE668;
        if (path.contains("ancient_debris") || path.contains("netherite")) return 0xFF5A36;
        if (path.contains("gold")) return 0xFFD230;
        if (path.contains("redstone")) return 0xFF3333;
        if (path.contains("lapis")) return 0x3B6EFF;
        if (path.contains("copper")) return 0xE67E45;
        if (path.contains("iron")) return 0xE8D2C0;
        if (path.contains("quartz")) return 0xF5EFE6;
        return 0xA4B5C6;
    }

    private static List<SonarNode> scanHiddenCaverns(ServerLevel level, BlockPos origin) {
        Set<BlockPos> visited = new HashSet<>();
        List<SonarNode> caverns = new ArrayList<>();

        for (int dx = -SCAN_RADIUS_XZ; dx <= SCAN_RADIUS_XZ; dx += 4) {
            for (int dy = -SCAN_RADIUS_Y; dy <= SCAN_RADIUS_Y; dy += 3) {
                for (int dz = -SCAN_RADIUS_XZ; dz <= SCAN_RADIUS_XZ; dz += 4) {
                    if (dx * dx + dz * dz < 36) continue;
                    BlockPos pos = origin.offset(dx, dy, dz);
                    if (visited.contains(pos) || !level.isLoaded(pos)) continue;

                    BlockState state = level.getBlockState(pos);
                    boolean isPocketAir = state.isAir() && !level.canSeeSky(pos);
                    boolean isLavaPocket = state.is(Blocks.LAVA);
                    if (!isPocketAir && !isLavaPocket) continue;

                    ArrayDeque<BlockPos> queue = new ArrayDeque<>();
                    queue.add(pos);
                    visited.add(pos);
                    int size = 0;
                    boolean hasLava = isLavaPocket;

                    while (!queue.isEmpty() && size < 48) {
                        BlockPos cur = queue.poll();
                        size++;
                        for (Direction dir : Direction.values()) {
                            BlockPos adj = cur.relative(dir);
                            if (adj.distSqr(origin) > SCAN_RADIUS_XZ * SCAN_RADIUS_XZ) continue;
                            if (!visited.add(adj)) continue;
                            BlockState adjState = level.getBlockState(adj);
                            if (adjState.is(Blocks.LAVA)) {
                                hasLava = true;
                                queue.add(adj);
                            } else if (adjState.isAir() && !level.canSeeSky(adj)) {
                                queue.add(adj);
                            }
                        }
                    }

                    if (size >= 14) {
                        int color = hasLava ? 0xFF6B1A : 0x35C9A8;
                        String label = hasLava ? "Magma Cavern" : "Subterranean Cavern";
                        caverns.add(new SonarNode(pos.immutable(), color, size, label));
                    }
                }
            }
        }

        caverns.sort(Comparator.comparingDouble(n -> n.pos().distSqr(origin)));
        return caverns.size() > MAX_SONAR_NODES ? caverns.subList(0, MAX_SONAR_NODES) : caverns;
    }

    private static List<SonarNode> scanDungeonsAndVaults(ServerLevel level, BlockPos origin) {
        List<SonarNode> findings = new ArrayList<>();
        int minChunkX = (origin.getX() - SCAN_RADIUS_XZ) >> 4;
        int maxChunkX = (origin.getX() + SCAN_RADIUS_XZ) >> 4;
        int minChunkZ = (origin.getZ() - SCAN_RADIUS_XZ) >> 4;
        int maxChunkZ = (origin.getZ() + SCAN_RADIUS_XZ) >> 4;

        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                if (!level.hasChunk(cx, cz)) continue;
                LevelChunk chunk = level.getChunk(cx, cz);
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    BlockPos pos = be.getBlockPos();
                    if (Math.abs(pos.getX() - origin.getX()) > SCAN_RADIUS_XZ
                            || Math.abs(pos.getY() - origin.getY()) > SCAN_RADIUS_Y
                            || Math.abs(pos.getZ() - origin.getZ()) > SCAN_RADIUS_XZ) {
                        continue;
                    }

                    if (be instanceof SpawnerBlockEntity || be instanceof TrialSpawnerBlockEntity) {
                        findings.add(new SonarNode(pos.immutable(), 0xD938FF, 6, "Monster Spawner"));
                    } else if (be instanceof RandomizableContainerBlockEntity lootContainer && lootContainer.getLootTable() != null) {
                        findings.add(new SonarNode(pos.immutable(), 0xFFBE2E, 4, "Loot Chest"));
                    } else if (level.getBlockState(pos).is(Blocks.BUDDING_AMETHYST)) {
                        findings.add(new SonarNode(pos.immutable(), 0xB86BFF, 5, "Amethyst Geode"));
                    }
                }
            }
        }

        findings.sort(Comparator.comparingDouble(n -> n.pos().distSqr(origin)));
        return findings.size() > MAX_SONAR_NODES ? findings.subList(0, MAX_SONAR_NODES) : findings;
    }

    private static boolean isRattleStaffStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        String clsName = stack.getItem().getClass().getName().toLowerCase(Locale.ROOT);
        if (clsName.contains("rattlestaff") || clsName.contains("rattle_staff")) return true;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id != null && (id.getPath().contains("rattlestaff") || id.getPath().contains("rattle_staff"));
    }

    private static boolean hasRattlestaffInOffhand(Player player) {
        return player != null && isRattleStaffStack(player.getOffhandItem());
    }

    public static boolean isWhisperingDeathOrHybrid(DragonBase dragon, HybridData data) {
        if (dragon instanceof WhisperingDeathEntity) return true;
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(dragon.getType());
        if (id != null && (id.getPath().contains("whisperingdeath") || id.getPath().contains("whispering_death"))) {
            return true;
        }
        if (data != null && data.isHybrid()) {
            return containsWhisperingDeath(data.motherSpecies())
                    || containsWhisperingDeath(data.fatherSpecies())
                    || containsWhisperingDeath(data.abilitySpecies())
                    || containsWhisperingDeath(data.breathSpecies());
        }
        return false;
    }

    private static boolean containsWhisperingDeath(String species) {
        if (species == null) return false;
        String lower = species.toLowerCase(Locale.ROOT);
        return lower.contains("whisperingdeath") || lower.contains("whispering_death") || lower.contains("whispering death");
    }
}