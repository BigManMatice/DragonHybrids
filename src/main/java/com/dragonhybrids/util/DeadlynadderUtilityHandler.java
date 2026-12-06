package com.dragonhybrids.util;

import com.dragonhybrids.DragonHybridsMod;
import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import com.dragonhybrids.item.ScentSwabItem;
import com.dragonhybrids.network.NadderScentTrailPayload;
import net.magister.liberanimalium.sound.FaunaSoundHelper;
import net.neoforged.neoforge.network.PacketDistributor;
import net.magister.bookofdragons.entity.custom.dragon.DeadlynadderEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.joml.Vector3f;

import java.lang.reflect.Method;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@EventBusSubscriber(modid = DragonHybridsMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class DeadlynadderUtilityHandler {

    private static final int MANUAL_COOLDOWN_TICKS = 15;
    private static final double ENTITY_SEARCH_RADIUS = 512.0D; // 1024x1024 entity & drop scan area
    private static final int BLOCK_SCAN_XZ = 256;               // 513x513 horizontal block scan
    private static final int BLOCK_SCAN_Y = 128;                // 257 vertical block scan
    private static final int TRAIL_DURATION_TICKS = 600;       // 30 seconds
    private static final int TRAIL_STEP_INTERVAL = 3;
    private static final double PARTICLE_VIEW_DIST_SQ = 512.0D * 512.0D;

    public enum ScentKind {
        ITEM_OR_SOURCE,
        BLOCK_SCENT,
        ENTITY_SCENT
    }

    private record ScentSample(
            ScentKind kind,
            String category, // "item", "block", "player", "dragon", "mob"
            Item item,
            Block block,
            UUID sampledEntityUuid,
            EntityType<?> sampledEntityType,
            String variantSignature,
            String label
    ) {
        static ScentSample ofItem(Item item) {
            return new ScentSample(ScentKind.ITEM_OR_SOURCE, "item", item, null, null, null, "", item.getDescription().getString());
        }

        static ScentSample fromSwabTag(CompoundTag tag) {
            String kind = tag.getString(ScentSwabItem.TAG_KIND);
            String label = tag.getString(ScentSwabItem.TAG_LABEL);
            String category = tag.getString(ScentSwabItem.TAG_CATEGORY);
            String variantSig = tag.getString(ScentSwabItem.TAG_VARIANT_SIG);

            if (ScentSwabItem.KIND_ENTITY.equals(kind)) {
                UUID uuid = ScentSwabItem.getSampledEntityUuid(tag);
                EntityType<?> et = null;
                if (tag.contains(ScentSwabItem.TAG_ENTITY_TYPE)) {
                    ResourceLocation id = ResourceLocation.tryParse(tag.getString(ScentSwabItem.TAG_ENTITY_TYPE));
                    if (id != null) {
                        et = BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
                    }
                }
                return new ScentSample(ScentKind.ENTITY_SCENT, category.isEmpty() ? "mob" : category, null, null, uuid, et, variantSig, label);
            }

            if (ScentSwabItem.KIND_BLOCK.equals(kind)) {
                Block block = null;
                if (tag.contains(ScentSwabItem.TAG_BLOCK_ID)) {
                    ResourceLocation id = ResourceLocation.tryParse(tag.getString(ScentSwabItem.TAG_BLOCK_ID));
                    if (id != null) {
                        block = BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
                    }
                }
                Item item = null;
                if (tag.contains(ScentSwabItem.TAG_ITEM_ID)) {
                    ResourceLocation id = ResourceLocation.tryParse(tag.getString(ScentSwabItem.TAG_ITEM_ID));
                    if (id != null) {
                        item = BuiltInRegistries.ITEM.getOptional(id).orElse(null);
                    }
                }
                if (block != null) {
                    return new ScentSample(ScentKind.BLOCK_SCENT, "block", item, block, null, null, "", label);
                }
            }

            if (tag.contains(ScentSwabItem.TAG_ITEM_ID)) {
                ResourceLocation id = ResourceLocation.tryParse(tag.getString(ScentSwabItem.TAG_ITEM_ID));
                if (id != null) {
                    Item item = BuiltInRegistries.ITEM.getOptional(id).orElse(null);
                    if (item != null && item != Items.AIR) {
                        return new ScentSample(ScentKind.ITEM_OR_SOURCE, "item", item, null, null, null, "", label);
                    }
                }
            }
            return null;
        }
    }

    private record ActiveTrail(
            ScentSample scent,
            UUID targetEntityUuid,
            BlockPos targetBlockPos,
            int remainingTicks
    ) {}

    private static final Map<UUID, Long> LAST_TRIGGER = new ConcurrentHashMap<>();
    private static final Map<UUID, ScentSample> DRAGON_MEMORIZED_SCENTS = new ConcurrentHashMap<>();
    private static final Map<UUID, ActiveTrail> ACTIVE_TRAILS = new ConcurrentHashMap<>();

    private DeadlynadderUtilityHandler() {}

    @SubscribeEvent(priority = EventPriority.HIGH)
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
            LAST_TRIGGER.remove(id);
            DRAGON_MEMORIZED_SCENTS.remove(id);
            ACTIVE_TRAILS.remove(id);
        }
    }

    public static void tickServer(DragonBase dragon, HybridData data) {
        if (dragon == null || dragon.level().isClientSide() || !(dragon.level() instanceof ServerLevel level)) {
            return;
        }
        if (!dragon.isAlive() || dragon.isRemoved() || !dragon.isTame()) {
            UUID id = dragon.getUUID();
            ACTIVE_TRAILS.remove(id);
            DRAGON_MEMORIZED_SCENTS.remove(id);
            return;
        }
        if (!isDeadlynadderOrHybrid(dragon, data)) {
            return;
        }

        ActiveTrail trail = ACTIVE_TRAILS.get(dragon.getUUID());
        if (trail == null || trail.remainingTicks() <= 0) {
            ACTIVE_TRAILS.remove(dragon.getUUID());
            return;
        }

        int nextTicks = trail.remainingTicks() - 1;
        if (nextTicks > 0) {
            if (dragon.tickCount % 5 == 0) {
                Vec3 targetPos = resolveTrailTargetPos(level, trail);
                if (targetPos != null) {
                    int targetEntityId = resolveTargetEntityNumericId(level, trail);
                    broadcastScentTrail(dragon, trail.scent(), targetEntityId, targetPos, nextTicks, true);
                }
            }
            ACTIVE_TRAILS.put(dragon.getUUID(), new ActiveTrail(
                    trail.scent(),
                    trail.targetEntityUuid(),
                    trail.targetBlockPos(),
                    nextTicks
            ));
        } else {
            ACTIVE_TRAILS.remove(dragon.getUUID());
            broadcastScentTrail(dragon, trail.scent(), -1, dragon.position(), 0, false);
        }
    }

    public static InteractionResult handleInteract(Entity target, Player player, InteractionHand hand) {
        if (target == null || player == null) return null;

        ItemStack clickedStack = player.getItemInHand(hand);
        ItemStack mainHand = player.getMainHandItem();

        boolean isOwnTamedNadder = false;
        if (target instanceof DragonBase dragon
                && dragon.isTame()
                && player.getUUID().equals(dragon.getOwnerUUID())) {
            HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
            isOwnTamedNadder = isDeadlynadderOrHybrid(dragon, data);
        }

        // 1. Holding a Scent Swab in the clicked hand
        if (clickedStack.getItem() instanceof ScentSwabItem) {
            if (!isOwnTamedNadder) {
                if (!(target instanceof LivingEntity livingTarget) || !livingTarget.isAlive()) {
                    return null;
                }
                if (player.level().isClientSide() || !(player.level() instanceof ServerLevel level)) {
                    return InteractionResult.SUCCESS;
                }
                long now = level.getGameTime();
                Long prev = LAST_TRIGGER.get(player.getUUID());
                if (prev != null && (now - prev) < 8) {
                    return InteractionResult.CONSUME;
                }
                LAST_TRIGGER.put(player.getUUID(), now);

                String category = classifyEntityCategory(livingTarget);
                ItemStack filled = ScentSwabItem.createEntitySwab(livingTarget, category);
                String collectedLabel = ScentSwabItem.buildEntityDisplayLabel(livingTarget);
                ScentSwabItem.giveSwabResult(player, hand, clickedStack, filled);

                level.playSound(null, player.blockPosition(), SoundEvents.WOOL_PLACE, SoundSource.PLAYERS, 0.85f, 1.35f);
                if (player instanceof ServerPlayer serverPlayer) {
                    serverPlayer.displayClientMessage(
                            Component.literal("Collected scent: " + collectedLabel)
                                    .withStyle(ChatFormatting.AQUA),
                            true
                    );
                }
                return InteractionResult.SUCCESS;
            }

            DragonBase nadder = (DragonBase) target;
            if (!ScentSwabItem.hasScent(clickedStack)) {
                if (!player.level().isClientSide() && player.level() instanceof ServerLevel srvLevel) {
                    boolean hadScent = DRAGON_MEMORIZED_SCENTS.remove(nadder.getUUID()) != null
                            || ACTIVE_TRAILS.remove(nadder.getUUID()) != null;
                    broadcastScentTrail(nadder, null, -1, nadder.position(), 0, false);
                    if (hadScent) {
                        srvLevel.playSound(null, nadder.blockPosition(), SoundEvents.WOLF_SHAKE, SoundSource.NEUTRAL, 0.8f, 1.15f);
                        if (player instanceof ServerPlayer serverPlayer) {
                            serverPlayer.displayClientMessage(
                                    Component.literal(nadder.getDisplayName().getString() + " cleared its tracked scent.")
                                            .withStyle(ChatFormatting.AQUA),
                                    true
                            );
                        }
                    } else if (player instanceof ServerPlayer serverPlayer) {
                        serverPlayer.displayClientMessage(
                                Component.literal("Scent Swab is blank! Use it on a mob, player, or block first.")
                                        .withStyle(ChatFormatting.YELLOW),
                                true
                        );
                    }
                }
                return InteractionResult.SUCCESS;
            }

            ScentSample swabScent = ScentSample.fromSwabTag(ScentSwabItem.getScentTag(clickedStack));
            if (swabScent == null) return InteractionResult.PASS;

            return triggerNadderSearch(nadder, player, swabScent, true);
        }

        // 2. Classic Rattle-Staff in off-hand + Shift + right-click on your tamed Deadly Nadder
        if (!isOwnTamedNadder) return null;
        if (!player.isShiftKeyDown() || !hasRattlestaffInOffhand(player)) return null;

        boolean validHand = hand == InteractionHand.OFF_HAND
                || (hand == InteractionHand.MAIN_HAND && (mainHand.isEmpty() || !isRattleStaffStack(mainHand)));
        if (!validHand) return null;

        DragonBase nadder = (DragonBase) target;
        ScentSample activeScent;
        boolean learnedNewScent = false;

        if (!mainHand.isEmpty() && !isRattleStaffStack(mainHand)) {
            activeScent = ScentSample.ofItem(mainHand.getItem());
            learnedNewScent = true;
        } else {
            activeScent = DRAGON_MEMORIZED_SCENTS.get(nadder.getUUID());
        }

        if (activeScent == null) {
            if (!player.level().isClientSide() && player.level() instanceof ServerLevel level) {
                level.playSound(null, nadder.blockPosition(), SoundEvents.FOX_SNIFF, SoundSource.NEUTRAL, 0.85f, 0.95f);
                if (player instanceof ServerPlayer serverPlayer) {
                    serverPlayer.displayClientMessage(
                            Component.literal(nadder.getDisplayName().getString() + " has no scent! Give it a Scent Swab or item first.")
                                    .withStyle(ChatFormatting.YELLOW),
                            true
                    );
                }
            }
            return InteractionResult.SUCCESS;
        }

        return triggerNadderSearch(nadder, player, activeScent, learnedNewScent);
    }

    private static InteractionResult triggerNadderSearch(DragonBase dragon, Player player, ScentSample activeScent, boolean learnedNewScent) {
        if (player.level().isClientSide() || !(player.level() instanceof ServerLevel level)) {
            return InteractionResult.SUCCESS;
        }

        long now = level.getGameTime();
        Long prev = LAST_TRIGGER.get(dragon.getUUID());
        if (prev != null && (now - prev) < MANUAL_COOLDOWN_TICKS) {
            return InteractionResult.CONSUME;
        }
        LAST_TRIGGER.put(dragon.getUUID(), now);

        DRAGON_MEMORIZED_SCENTS.put(dragon.getUUID(), activeScent);

        if (learnedNewScent) {
            level.playSound(null, dragon.blockPosition(), SoundEvents.FOX_SNIFF, SoundSource.NEUTRAL, 1.0f, 1.2f);
        }

        UUID matchedEntityId = null;
        BlockPos matchedBlockPos = null;
        Vec3 targetPos = null;
        String summary;

        if (activeScent.kind() == ScentKind.ENTITY_SCENT) {
            LivingEntity matchedLiving = findMatchingSampledEntity(dragon, level, activeScent);
            if (matchedLiving != null) {
                matchedEntityId = matchedLiving.getUUID();
                targetPos = matchedLiving.position().add(0.0D, matchedLiving.getBbHeight() * 0.55D, 0.0D);
                matchedLiving.addEffect(new MobEffectInstance(MobEffects.GLOWING, TRAIL_DURATION_TICKS, 0, true, false, true));
                summary = ScentSwabItem.buildEntityDisplayLabel(matchedLiving)
                        + " (" + (int) Math.round(dragon.distanceTo(matchedLiving)) + "m)";
            } else {
                summary = "lost scent within " + (int) ENTITY_SEARCH_RADIUS + "m";
            }
        } else if (activeScent.kind() == ScentKind.BLOCK_SCENT && activeScent.block() != null) {
            Set<Block> targetBlocks = new HashSet<>();
            targetBlocks.add(activeScent.block());

            BlockPos closestBlock = findClosestMatchingBlockFast(dragon, level, targetBlocks);
            ItemEntity closestDrop = activeScent.item() != null
                    ? findClosestMatchingDrop(dragon, level, Set.of(activeScent.item()))
                    : null;

            double bestDistSq = Double.MAX_VALUE;
            if (closestBlock != null) {
                Vec3 center = Vec3.atCenterOf(closestBlock);
                bestDistSq = dragon.distanceToSqr(center.x, center.y, center.z);
                matchedBlockPos = closestBlock;
                targetPos = center;
            }
            if (closestDrop != null) {
                double dSq = closestDrop.distanceToSqr(dragon);
                if (dSq < bestDistSq) {
                    bestDistSq = dSq;
                    matchedBlockPos = null;
                    matchedEntityId = closestDrop.getUUID();
                    targetPos = closestDrop.position().add(0.0D, 0.25D, 0.0D);
                    closestDrop.setGlowingTag(true);
                }
            }

            if (targetPos != null) {
                int distBlocks = (int) Math.round(Math.sqrt(bestDistSq));
                summary = activeScent.label() + " (" + distBlocks + "m)";
            } else {
                summary = "none found within " + BLOCK_SCAN_XZ + "m";
            }
        } else {
            Item sampleItem = activeScent.item();
            Set<Item> acceptedItems = resolveItemAndSmeltingInputs(level, sampleItem);
            Set<Block> acceptedBlocks = resolveMatchingBlocksForItems(acceptedItems);

            ItemEntity closestDrop = findClosestMatchingDrop(dragon, level, acceptedItems);
            Mob closestMob = findClosestMatchingMob(dragon, level, acceptedItems);
            BlockPos closestBlock = findClosestMatchingBlockFast(dragon, level, acceptedBlocks);

            double bestDistSq = Double.MAX_VALUE;

            if (closestDrop != null) {
                double dSq = closestDrop.distanceToSqr(dragon);
                if (dSq < bestDistSq) {
                    bestDistSq = dSq;
                    matchedEntityId = closestDrop.getUUID();
                    matchedBlockPos = null;
                    targetPos = closestDrop.position().add(0.0D, 0.25D, 0.0D);
                    closestDrop.setGlowingTag(true);
                }
            }
            if (closestMob != null) {
                double dSq = closestMob.distanceToSqr(dragon);
                if (dSq < bestDistSq) {
                    bestDistSq = dSq;
                    matchedEntityId = closestMob.getUUID();
                    matchedBlockPos = null;
                    targetPos = closestMob.position().add(0.0D, closestMob.getBbHeight() * 0.55D, 0.0D);
                    closestMob.addEffect(new MobEffectInstance(MobEffects.GLOWING, TRAIL_DURATION_TICKS, 0, true, false, true));
                }
            }
            if (closestBlock != null) {
                Vec3 center = Vec3.atCenterOf(closestBlock);
                double dSq = dragon.distanceToSqr(center.x, center.y, center.z);
                if (dSq < bestDistSq) {
                    bestDistSq = dSq;
                    matchedEntityId = null;
                    matchedBlockPos = closestBlock;
                    targetPos = center;
                }
            }

            if (targetPos != null) {
                int distBlocks = (int) Math.round(Math.sqrt(bestDistSq));
                if (matchedBlockPos != null) {
                    summary = level.getBlockState(matchedBlockPos).getBlock().getName().getString() + " (" + distBlocks + "m)";
                } else {
                    Entity found = level.getEntity(matchedEntityId);
                    summary = (found != null ? found.getDisplayName().getString() : sampleItem.getDescription().getString())
                            + " (" + distBlocks + "m)";
                }
            } else {
                summary = "none found within " + (int) ENTITY_SEARCH_RADIUS + "m";
            }
        }

        if (targetPos != null) {
            ActiveTrail newTrail = new ActiveTrail(
                    activeScent,
                    matchedEntityId,
                    matchedBlockPos,
                    TRAIL_DURATION_TICKS
            );
            ACTIVE_TRAILS.put(dragon.getUUID(), newTrail);
            dragon.getLookControl().setLookAt(targetPos.x, targetPos.y, targetPos.z, 30.0f, 30.0f);
            int targetEntityId = resolveTargetEntityNumericId(level, newTrail);
            broadcastScentTrail(dragon, activeScent, targetEntityId, targetPos, TRAIL_DURATION_TICKS, true);
            FaunaSoundHelper.play(dragon, "sniff");
            level.playSound(null, dragon.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.85f, 1.35f);
        } else {
            ACTIVE_TRAILS.remove(dragon.getUUID());
            broadcastScentTrail(dragon, activeScent, -1, dragon.position(), 0, false);
            level.playSound(null, dragon.blockPosition(), SoundEvents.WOLF_AMBIENT, SoundSource.NEUTRAL, 0.65f, 1.15f);
        }

        if (player instanceof ServerPlayer serverPlayer) {
            String prefix = learnedNewScent ? "Caught scent [" : "Tracking [";
            serverPlayer.displayClientMessage(
                    Component.literal(dragon.getDisplayName().getString() + " " + prefix + activeScent.label() + "] -> " + summary)
                            .withStyle(targetPos != null ? ChatFormatting.GOLD : ChatFormatting.AQUA),
                    true
            );
        }

        return InteractionResult.SUCCESS;
    }

    private static String classifyEntityCategory(LivingEntity entity) {
        if (entity instanceof Player) return "player";
        if (entity instanceof DragonBase) return "dragon";
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if (id != null && (id.getNamespace().equals("bookofdragons") || id.getPath().contains("dragon"))) {
            return "dragon";
        }
        return "mob";
    }

    private static LivingEntity findMatchingSampledEntity(DragonBase nadder, ServerLevel level, ScentSample scent) {
        double maxDistSq = ENTITY_SEARCH_RADIUS * ENTITY_SEARCH_RADIUS;

        // 1. Prioritize the exact sampled individual if still alive within range
        if (scent.sampledEntityUuid() != null) {
            Entity exact = level.getEntity(scent.sampledEntityUuid());
            if (exact instanceof LivingEntity living
                    && living.isAlive()
                    && !living.isSpectator()
                    && !living.getUUID().equals(nadder.getUUID())
                    && living.distanceToSqr(nadder) <= maxDistSq) {
                return living;
            }
        }

        // 2. For mobs/dragons (not players), match the exact EntityType AND exact VariantSignature (e.g. Brown Sheep)
        if (!"player".equals(scent.category()) && scent.sampledEntityType() != null) {
            String requiredSig = scent.variantSignature();
            AABB box = new AABB(nadder.blockPosition()).inflate(ENTITY_SEARCH_RADIUS);
            return level.getEntitiesOfClass(
                            LivingEntity.class,
                            box,
                            e -> {
                                if (!e.isAlive()
                                        || e.isSpectator()
                                        || e.getUUID().equals(nadder.getUUID())
                                        || e.getType() != scent.sampledEntityType()
                                        || e.distanceToSqr(nadder) > maxDistSq) {
                                    return false;
                                }
                                if (requiredSig != null && !requiredSig.isEmpty()) {
                                    String candidateSig = ScentSwabItem.extractVariantInfo(e).signature();
                                    return requiredSig.equals(candidateSig);
                                }
                                return true;
                            }
                    ).stream()
                    .min(Comparator.comparingDouble(e -> e.distanceToSqr(nadder)))
                    .orElse(null);
        }

        return null;
    }

    private static Set<Item> resolveItemAndSmeltingInputs(ServerLevel level, Item targetItem) {
        Set<Item> accepted = new HashSet<>();
        if (targetItem == null || targetItem == Items.AIR) return accepted;
        accepted.add(targetItem);

        for (Item candidate : BuiltInRegistries.ITEM) {
            ItemStack candidateStack = new ItemStack(candidate);
            var recipeOpt = level.getRecipeManager().getRecipeFor(
                    RecipeType.SMELTING,
                    new SingleRecipeInput(candidateStack),
                    level
            );
            if (recipeOpt.isPresent()) {
                RecipeHolder<SmeltingRecipe> holder = recipeOpt.get();
                ItemStack result = holder.value().getResultItem(level.registryAccess());
                if (!result.isEmpty() && result.is(targetItem)) {
                    accepted.add(candidate);
                }
            }
        }
        return accepted;
    }

    private static Set<Block> resolveMatchingBlocksForItems(Set<Item> acceptedItems) {
        Set<Block> blocks = new HashSet<>();
        if (acceptedItems.isEmpty()) return blocks;

        for (Block block : BuiltInRegistries.BLOCK) {
            if (block == Blocks.AIR) continue;
            Item asItem = block.asItem();
            if (asItem != Items.AIR && acceptedItems.contains(asItem)) {
                blocks.add(block);
                continue;
            }
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            if (id != null) {
                String path = id.getPath();
                if (path.endsWith("_ore")) {
                    String base = path.substring(0, path.length() - 4);
                    if (base.startsWith("deepslate_")) {
                        base = base.substring("deepslate_".length());
                    } else if (base.startsWith("nether_")) {
                        base = base.substring("nether_".length());
                    }
                    for (Item item : acceptedItems) {
                        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(item);
                        if (itemId != null && itemId.getNamespace().equals(id.getNamespace())) {
                            String iPath = itemId.getPath();
                            if (iPath.equals(base)
                                    || iPath.equals("raw_" + base)
                                    || iPath.equals(base + "_ingot")
                                    || iPath.equals(base + "_nugget")
                                    || iPath.equals(base + "_shard")) {
                                blocks.add(block);
                                break;
                            }
                        }
                    }
                }
            }
        }
        return blocks;
    }

    private static ItemEntity findClosestMatchingDrop(DragonBase dragon, ServerLevel level, Set<Item> acceptedItems) {
        if (acceptedItems.isEmpty()) return null;
        AABB box = new AABB(dragon.blockPosition()).inflate(ENTITY_SEARCH_RADIUS);
        double maxDistSq = ENTITY_SEARCH_RADIUS * ENTITY_SEARCH_RADIUS;
        return level.getEntitiesOfClass(
                        ItemEntity.class,
                        box,
                        e -> e.isAlive()
                                && !e.getItem().isEmpty()
                                && acceptedItems.contains(e.getItem().getItem())
                                && e.distanceToSqr(dragon) <= maxDistSq
                ).stream()
                .min(Comparator.comparingDouble(e -> e.distanceToSqr(dragon)))
                .orElse(null);
    }

    private static Mob findClosestMatchingMob(DragonBase dragon, ServerLevel level, Set<Item> acceptedItems) {
        if (acceptedItems.isEmpty()) return null;
        AABB box = new AABB(dragon.blockPosition()).inflate(ENTITY_SEARCH_RADIUS);
        double maxDistSq = ENTITY_SEARCH_RADIUS * ENTITY_SEARCH_RADIUS;
        return level.getEntitiesOfClass(
                        Mob.class,
                        box,
                        m -> m.isAlive()
                                && !m.isSpectator()
                                && !(m instanceof DragonBase)
                                && m.distanceToSqr(dragon) <= maxDistSq
                                && mobLootTableContainsAny(level, m, acceptedItems)
                ).stream()
                .min(Comparator.comparingDouble(m -> m.distanceToSqr(dragon)))
                .orElse(null);
    }

    private static boolean mobLootTableContainsAny(ServerLevel level, Mob mob, Set<Item> acceptedItems) {
        try {
            Method getLootTableMethod = findLootTableMethod(mob.getClass());
            if (getLootTableMethod == null) return false;
            Object tableObj = getLootTableMethod.invoke(mob);
            if (!(tableObj instanceof ResourceKey<?> keyObj)) return false;

            @SuppressWarnings("unchecked")
            ResourceKey<LootTable> lootTableKey = (ResourceKey<LootTable>) keyObj;
            LootTable lootTable = level.getServer().reloadableRegistries().getLootTable(lootTableKey);
            if (lootTable == LootTable.EMPTY) return false;

            LootParams params = new LootParams.Builder(level)
                    .withParameter(LootContextParams.THIS_ENTITY, mob)
                    .withParameter(LootContextParams.ORIGIN, mob.position())
                    .withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().mobAttack(mob))
                    .create(LootContextParamSets.ENTITY);

            for (int attempt = 0; attempt < 4; attempt++) {
                List<ItemStack> rolled = lootTable.getRandomItems(params);
                for (ItemStack stack : rolled) {
                    if (!stack.isEmpty() && acceptedItems.contains(stack.getItem())) {
                        return true;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private static Method findLootTableMethod(Class<?> cls) {
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Method m = c.getDeclaredMethod("getLootTable");
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
            }
        }
        return null;
    }

    private static BlockPos findClosestMatchingBlockFast(DragonBase dragon, ServerLevel level, Set<Block> acceptedBlocks) {
        if (acceptedBlocks.isEmpty()) return null;

        BlockPos origin = dragon.blockPosition();
        int ox = origin.getX();
        int oy = origin.getY();
        int oz = origin.getZ();

        int minX = ox - BLOCK_SCAN_XZ;
        int maxX = ox + BLOCK_SCAN_XZ;
        int minY = Math.max(level.getMinBuildHeight(), oy - BLOCK_SCAN_Y);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, oy + BLOCK_SCAN_Y);
        int minZ = oz - BLOCK_SCAN_XZ;
        int maxZ = oz + BLOCK_SCAN_XZ;

        int originChunkX = ox >> 4;
        int originChunkZ = oz >> 4;
        int maxChunkRadius = (BLOCK_SCAN_XZ >> 4) + 1;

        BlockPos bestPos = null;
        double bestDistSq = (double) BLOCK_SCAN_XZ * (double) BLOCK_SCAN_XZ + (double) BLOCK_SCAN_Y * (double) BLOCK_SCAN_Y;

        for (int ring = 0; ring <= maxChunkRadius; ring++) {
            double minRingDist = Math.max(0.0D, (ring - 1) * 16.0D);
            if (minRingDist * minRingDist >= bestDistSq) {
                break;
            }

            for (int dcx = -ring; dcx <= ring; dcx++) {
                for (int dcz = -ring; dcz <= ring; dcz++) {
                    if (Math.max(Math.abs(dcx), Math.abs(dcz)) != ring) continue;

                    int cx = originChunkX + dcx;
                    int cz = originChunkZ + dcz;
                    int chunkMinX = cx << 4;
                    int chunkMinZ = cz << 4;

                    int clampedX = Math.max(chunkMinX, Math.min(chunkMinX + 15, ox));
                    int clampedZ = Math.max(chunkMinZ, Math.min(chunkMinZ + 15, oz));
                    double chunkHorizDistSq = (double) (clampedX - ox) * (clampedX - ox) + (double) (clampedZ - oz) * (clampedZ - oz);
                    if (chunkHorizDistSq >= bestDistSq) continue;

                    LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                    if (chunk == null) continue;

                    int startLx = Math.max(0, minX - chunkMinX);
                    int endLx = Math.min(15, maxX - chunkMinX);
                    int startLz = Math.max(0, minZ - chunkMinZ);
                    int endLz = Math.min(15, maxZ - chunkMinZ);

                    LevelChunkSection[] sections = chunk.getSections();
                    int minSectionIdx = chunk.getSectionIndex(minY);
                    int maxSectionIdx = chunk.getSectionIndex(maxY);

                    for (int sIdx = minSectionIdx; sIdx <= maxSectionIdx; sIdx++) {
                        if (sIdx < 0 || sIdx >= sections.length) continue;
                        LevelChunkSection section = sections[sIdx];
                        if (section == null || section.hasOnlyAir()) continue;

                        int sectionMinY = chunk.getSectionYFromSectionIndex(sIdx) << 4;
                        int startLy = Math.max(0, minY - sectionMinY);
                        int endLy = Math.min(15, maxY - sectionMinY);

                        for (int ly = startLy; ly <= endLy; ly++) {
                            int wy = sectionMinY + ly;
                            double dy = wy - oy;
                            double dySq = dy * dy;
                            if (chunkHorizDistSq + dySq >= bestDistSq) continue;

                            for (int lx = startLx; lx <= endLx; lx++) {
                                int wx = chunkMinX + lx;
                                double dx = wx - ox;
                                double dxySq = dx * dx + dySq;
                                if (dxySq >= bestDistSq) continue;

                                for (int lz = startLz; lz <= endLz; lz++) {
                                    int wz = chunkMinZ + lz;
                                    double dz = wz - oz;
                                    double distSq = dxySq + dz * dz;
                                    if (distSq >= bestDistSq) continue;

                                    BlockState state = section.getBlockState(lx, ly, lz);
                                    if (acceptedBlocks.contains(state.getBlock())) {
                                        bestDistSq = distSq;
                                        bestPos = new BlockPos(wx, wy, wz);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        return bestPos;
    }

    private static int resolveTargetEntityNumericId(ServerLevel level, ActiveTrail trail) {
        if (trail.targetEntityUuid() != null) {
            Entity entity = level.getEntity(trail.targetEntityUuid());
            if (entity != null && entity.isAlive()) {
                return entity.getId();
            }
        }
        return -1;
    }

    private static void broadcastScentTrail(
            DragonBase dragon,
            ScentSample scent,
            int targetEntityId,
            Vec3 targetPos,
            int durationTicks,
            boolean active
    ) {
        String cat = scent != null && scent.category() != null ? scent.category() : "item";
        NadderScentTrailPayload payload = new NadderScentTrailPayload(
                dragon.getId(),
                targetEntityId,
                targetPos.x,
                targetPos.y,
                targetPos.z,
                cat,
                durationTicks,
                active
        );
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(dragon, payload);
    }

    private static Vec3 resolveTrailTargetPos(ServerLevel level, ActiveTrail trail) {
        if (trail.targetEntityUuid() != null) {
            Entity entity = level.getEntity(trail.targetEntityUuid());
            if (entity != null && entity.isAlive()) {
                return entity.position().add(0.0D, entity.getBbHeight() * 0.55D, 0.0D);
            }
        }
        if (trail.targetBlockPos() != null) {
            BlockState state = level.getBlockState(trail.targetBlockPos());
            if (!state.isAir()) {
                return Vec3.atCenterOf(trail.targetBlockPos());
            }
        }
        return null;
    }

    private static void spawnScentRibbon(DragonBase dragon, ServerLevel level, ScentSample scent, Vec3 targetPos) {
        Vec3 look = dragon.getLookAngle().normalize();
        Vec3 nose = dragon.getEyePosition()
                .add(look.scale(dragon.getBbWidth() * 0.75D + 0.25D))
                .add(0.0D, -0.12D, 0.0D);

        emitRibbonStream(level, dragon.tickCount, scent, nose, targetPos, 1.0f);

        LivingEntity owner = dragon.getOwner();
        if (owner instanceof ServerPlayer player
                && player.getVehicle() != dragon
                && player.distanceToSqr(dragon) <= ENTITY_SEARCH_RADIUS * ENTITY_SEARCH_RADIUS) {
            Vec3 ownerStart = player.getEyePosition()
                    .add(player.getLookAngle().normalize().scale(0.85D))
                    .add(0.0D, -0.25D, 0.0D);
            emitRibbonStream(level, dragon.tickCount, scent, ownerStart, targetPos, 0.8f);
        }

        level.sendParticles(ParticleTypes.GLOW, targetPos.x, targetPos.y, targetPos.z, 4, 0.25D, 0.25D, 0.25D, 0.01D);
    }

    private static void emitRibbonStream(ServerLevel level, int tickCount, ScentSample scent, Vec3 start, Vec3 targetPos, float scaleMult) {
        Vec3 delta = targetPos.subtract(start);
        double distance = delta.length();
        if (distance < 0.35D) return;

        Vec3 dir = delta.scale(1.0D / distance);

        double closeness = 1.0D - Math.min(1.0D, Math.max(0.0D, distance / ENTITY_SEARCH_RADIUS));
        double farR = 0.30D, farG = 0.65D, farB = 0.96D;
        if ("mob".equals(scent.category())) {
            farR = 0.20D; farG = 0.88D; farB = 0.42D;
        } else if ("dragon".equals(scent.category())) {
            farR = 0.82D; farG = 0.32D; farB = 0.95D;
        } else if ("player".equals(scent.category())) {
            farR = 0.96D; farG = 0.34D; farB = 0.22D;
        }

        float r = (float) (farR + (1.00D - farR) * closeness);
        float g = (float) (farG + (0.84D - farG) * closeness);
        float b = (float) (farB + (0.12D - farB) * closeness);
        float particleScale = (float) (0.85D + 0.70D * closeness) * scaleMult;

        DustParticleOptions ribbonDust = new DustParticleOptions(new Vector3f(r, g, b), particleScale);

        double renderDistance = Math.min(distance, 96.0D);
        int steps = Math.min(72, Math.max(8, (int) (renderDistance * 0.95D)));
        for (int i = 1; i <= steps; i++) {
            double t = (double) i / (double) steps;
            double wave = Math.sin(t * Math.PI * 4.0D + tickCount * 0.25D) * 0.18D * (1.0D - 0.4D * t);
            Vec3 point = start.add(dir.scale(renderDistance * t)).add(0.0D, wave, 0.0D);
            for (ServerPlayer viewer : level.players()) {
                if (viewer.distanceToSqr(point) <= PARTICLE_VIEW_DIST_SQ) {
                    level.sendParticles(viewer, ribbonDust, true, point.x, point.y, point.z, 1, 0.03D, 0.03D, 0.03D, 0.0D);
                }
            }
        }
    }

    private static boolean isRattleStaffStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        String clsName = stack.getItem().getClass().getName().toLowerCase(Locale.ROOT);
        if (clsName.contains("rattlestaff") || clsName.contains("rattle_staff")) return true;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id != null && (id.getPath().contains("rattlestaff") || id.getPath().contains("rattle_staff"));
    }

    private static boolean hasRattlestaffInOffhand(Player player) {
        if (player == null) return false;
        return isRattleStaffStack(player.getOffhandItem());
    }

    public static boolean isDeadlynadderOrHybrid(DragonBase dragon, HybridData data) {
        if (dragon instanceof DeadlynadderEntity) return true;
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(dragon.getType());
        if (id != null && (id.getPath().contains("deadlynadder") || id.getPath().contains("nadder"))) return true;
        if (data != null && data.isHybrid()) {
            return containsNadder(data.motherSpecies())
                    || containsNadder(data.fatherSpecies())
                    || containsNadder(data.abilitySpecies())
                    || containsNadder(data.breathSpecies());
        }
        return false;
    }

    private static boolean containsNadder(String species) {
        return species != null && species.toLowerCase(Locale.ROOT).contains("nadder");
    }
}