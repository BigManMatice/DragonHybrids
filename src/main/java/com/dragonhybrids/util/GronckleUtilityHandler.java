package com.dragonhybrids.util;

import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import com.mojang.brigadier.context.CommandContext;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.magister.bookofdragons.entity.custom.dragon.GronckleEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import java.util.HashMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class GronckleUtilityHandler {
    private static final int SMELT_TICKS_PER_ITEM = 30; // 1.5 seconds per item
    private static final int MAX_SMELT_QUEUE = 64;

    // 0 = Stay, 1 = Follow, 2 = Roam (Free), 3 = Bore (3x4 Tunnel)
    private static final Map<UUID, Integer> GRONCKLE_ORDER_MODE = new ConcurrentHashMap<>();

    private record SmeltQueue(
            Item inputItem,
            ItemStack singleResult,
            ItemStack bonusResult,
            int remainingItems,
            int ticksUntilNextSpit,
            boolean multiYieldOre
    ) {}

    private static final Map<UUID, SmeltQueue> ACTIVE_SMELTS = new ConcurrentHashMap<>();
    private record PendingSmeltConfirm(Item item, long expiresAtGameTime) {}
    private static final Map<String, PendingSmeltConfirm> PENDING_TOOL_SMELT_CONFIRMATIONS = new ConcurrentHashMap<>();
    private static final Set<UUID> QUARRY_MODE_DRAGONS = ConcurrentHashMap.newKeySet();
    private static final Map<BlockPos, Float> BORE_PROGRESS = new ConcurrentHashMap<>();

    private GronckleUtilityHandler() {}
        private static boolean hasRattlestaffInOffhand(net.minecraft.world.entity.player.Player player) {
        if (player == null) return false;
        net.minecraft.world.item.ItemStack off = player.getOffhandItem();
        if (off.isEmpty()) return false;
        String clsName = off.getItem().getClass().getName().toLowerCase(java.util.Locale.ROOT);
        if (clsName.contains("rattlestaff") || clsName.contains("rattle_staff")) return true;
        net.minecraft.resources.ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(off.getItem());
        return id != null && (id.getPath().contains("rattlestaff") || id.getPath().contains("rattle_staff"));
    }

    public static boolean isGronckleOrHybrid(DragonBase dragon, HybridData data) {
        if (dragon instanceof GronckleEntity) {
            return true;
        }
        if (data != null && data.isHybrid()) {
            return containsGronckle(data.motherSpecies())
                    || containsGronckle(data.fatherSpecies())
                    || containsGronckle(data.abilitySpecies())
                    || containsGronckle(data.breathSpecies());
        }
        return false;
    }

    private static boolean containsGronckle(String species) {
        return species != null && species.toLowerCase(Locale.ROOT).contains("gronckle");
    }

    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof DragonBase dragon) {
            ACTIVE_SMELTS.remove(dragon.getUUID());
            QUARRY_MODE_DRAGONS.remove(dragon.getUUID());
            GRONCKLE_ORDER_MODE.remove(dragon.getUUID());
        }
    }

    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        if (!(event.getTarget() instanceof DragonBase dragon)) return;
        Player player = event.getEntity();
        if (!dragon.isTame() || !player.getUUID().equals(dragon.getOwnerUUID())) return;

        HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
        if (!isGronckleOrHybrid(dragon, data)) return;

        if (player.isShiftKeyDown() && player.getMainHandItem().isEmpty() && hasRattlestaffInOffhand(player)) {
            InteractionResult res = handleRattlestaffCycle(dragon, player);
            if (res != null) {
                event.setCanceled(true);
                event.setCancellationResult(res);
                return;
            }
        }

        InteractionResult smeltRes = handleDragonInteract(dragon, player, event.getHand());
        if (smeltRes != null) {
            event.setCanceled(true);
            event.setCancellationResult(smeltRes);
        }
    }

    public static void handleBoreKeyToggle(ServerPlayer player, int targetEntityId) {
        // No hotkey needed
    }

    public static int toggleBoreCommand(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.getLevel();
        Vec3 pos = source.getPosition();

        List<DragonBase> matches = level.getEntitiesOfClass(
                DragonBase.class,
                net.minecraft.world.phys.AABB.ofSize(pos, 24.0D, 24.0D, 24.0D),
                d -> isGronckleOrHybrid(d, d.getData(HybridAttachments.HYBRID_DATA))
        );

        DragonBase target = matches.stream()
                .min(Comparator.comparingDouble(d -> d.distanceToSqr(pos)))
                .orElse(null);

        if (target == null) {
            source.sendFailure(Component.literal("No Gronckle or Gronckle hybrid within 24 blocks."));
            return 0;
        }

        boolean enabled;
        if (QUARRY_MODE_DRAGONS.contains(target.getUUID())) {
            QUARRY_MODE_DRAGONS.remove(target.getUUID());
            GRONCKLE_ORDER_MODE.put(target.getUUID(), 1);
            enabled = false;
        } else {
            QUARRY_MODE_DRAGONS.add(target.getUUID());
            GRONCKLE_ORDER_MODE.put(target.getUUID(), 3);
            target.setOrderedToSit(false);
            target.setInSittingPose(false);
            enabled = true;
        }

        source.sendSuccess(() -> Component.literal(target.getDisplayName().getString() + " Bore (3x4 Tunnel): " + (enabled ? "ON" : "OFF")), true);
        return 1;
    }

    /**
     * Cycles Stay -> Follow -> Roam -> Bore (3x4 Tunnel) when Shift + Right-Clicking a Gronckle/hybrid with a Rattle-Staff.
     */
    public static InteractionResult handleRattlestaffCycle(DragonBase dragon, Player player) {
        if (!player.isShiftKeyDown() || !hasRattlestaffInOffhand(player)) return null;
        if (!player.isShiftKeyDown() || !player.getMainHandItem().isEmpty() || !hasRattlestaffInOffhand(player)) return null;
        if (!player.isShiftKeyDown() || !player.getMainHandItem().isEmpty() || !hasRattlestaffInOffhand(player)) return null;
        if (!player.isShiftKeyDown() || !player.getMainHandItem().isEmpty() || !hasRattlestaffInOffhand(player)) return null;
        if (!dragon.isTame() || !player.getUUID().equals(dragon.getOwnerUUID())) return null;
        HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
        if (!isGronckleOrHybrid(dragon, data)) return null;

        Level level = player.level();
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }

        int current = GRONCKLE_ORDER_MODE.getOrDefault(dragon.getUUID(), dragon.isOrderedToSit() ? 0 : 1);
        int next = (current + 1) % 4;
        GRONCKLE_ORDER_MODE.put(dragon.getUUID(), next);

        if (player instanceof ServerPlayer serverPlayer) {
            switch (next) {
                case 0 -> { // Stay
                    QUARRY_MODE_DRAGONS.remove(dragon.getUUID());
                    dragon.setOrderedToSit(true);
                    dragon.setInSittingPose(true);
                    dragon.getNavigation().stop();
                    serverPlayer.displayClientMessage(
                            Component.literal(dragon.getDisplayName().getString() + " — Stay").withStyle(ChatFormatting.YELLOW),
                            true
                    );
                }
                case 1 -> { // Follow
                    QUARRY_MODE_DRAGONS.remove(dragon.getUUID());
                    dragon.setOrderedToSit(false);
                    dragon.setInSittingPose(false);
                    serverPlayer.displayClientMessage(
                            Component.literal(dragon.getDisplayName().getString() + " — Follow").withStyle(ChatFormatting.GREEN),
                            true
                    );
                }
                case 2 -> { // Roam
                    QUARRY_MODE_DRAGONS.remove(dragon.getUUID());
                    dragon.setOrderedToSit(false);
                    dragon.setInSittingPose(false);
                    serverPlayer.displayClientMessage(
                            Component.literal(dragon.getDisplayName().getString() + " — Roam").withStyle(ChatFormatting.AQUA),
                            true
                    );
                }
                case 3 -> { // Bore (3x4 Tunnel)
                    QUARRY_MODE_DRAGONS.add(dragon.getUUID());
                    dragon.setOrderedToSit(false);
                    dragon.setInSittingPose(false);
                    level.playSound(null, dragon.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.NEUTRAL, 0.35f, 1.35f);
                    serverPlayer.displayClientMessage(
                            Component.literal(dragon.getDisplayName().getString() + " — Bore (3x4 Tunnel)").withStyle(ChatFormatting.GOLD),
                            true
                    );
                }
            }
        }
        return InteractionResult.SUCCESS;
    }

    public static InteractionResult handleDragonInteract(DragonBase dragon, Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return null;
        if (!dragon.isTame() || !player.getUUID().equals(dragon.getOwnerUUID())) return null;

        HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
        if (!isGronckleOrHybrid(dragon, data)) return null;

        ItemStack held = player.getItemInHand(hand);
        if (held.isEmpty()) return null;
        if (CaveCompanionHandler.isSmallPerchableDragon(dragon) && !player.isShiftKeyDown()) {
            return null;
        }

        Level level = player.level();
        if (dragon.isFood(held)) return null;
        ResolvedSmelt resolved = resolveSmeltForStack(level, held);
        if (resolved == null) {
            return null;
        }

        if (level.isClientSide() || !(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.SUCCESS;
        }

        SmeltQueue existing = ACTIVE_SMELTS.get(dragon.getUUID());
        if (existing != null && existing.inputItem() != held.getItem()) {
            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.displayClientMessage(
                        Component.literal(dragon.getDisplayName().getString() + " is currently smelting " + existing.inputItem().getDescription().getString() + "!")
                                .withStyle(ChatFormatting.YELLOW),
                        true
                );
            }
            return InteractionResult.CONSUME;
        }

        int currentlyQueued = existing != null ? existing.remainingItems() : 0;
        if (currentlyQueued >= MAX_SMELT_QUEUE) {
            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.displayClientMessage(
                        Component.literal(dragon.getDisplayName().getString() + "'s stomach is full (" + MAX_SMELT_QUEUE + " queued)!")
                                .withStyle(ChatFormatting.YELLOW),
                        true
                );
            }
            return InteractionResult.CONSUME;
        }

        // Require a second right-click confirmation when smelting tools or armor
        if (isToolOrArmor(held)) {
            String key = player.getUUID() + ":" + dragon.getUUID();
            long now = serverLevel.getGameTime();
            PendingSmeltConfirm pending = PENDING_TOOL_SMELT_CONFIRMATIONS.get(key);
            if (pending == null || pending.item() != held.getItem() || now > pending.expiresAtGameTime()) {
                PENDING_TOOL_SMELT_CONFIRMATIONS.put(key, new PendingSmeltConfirm(held.getItem(), now + 120L));
                if (player instanceof ServerPlayer serverPlayer) {
                    ItemStack preview = resolved.singleResult();
                    String outputDesc = preview.getCount() + "x " + preview.getHoverName().getString();
                    if (resolved.bonusResult() != null && !resolved.bonusResult().isEmpty()) {
                        outputDesc += " + " + resolved.bonusResult().getCount() + "x " + resolved.bonusResult().getHoverName().getString();
                    }
                    serverPlayer.displayClientMessage(
                            Component.literal("Are you sure you want to smelt " + held.getHoverName().getString()
                                    + " into " + outputDesc
                                    + "? Right-click again to confirm.")
                                    .withStyle(ChatFormatting.GOLD),
                            false
                    );
                }
                return InteractionResult.CONSUME;
            }
            PENDING_TOOL_SMELT_CONFIRMATIONS.remove(key);
        }

        int desiredFeed = player.isShiftKeyDown() ? held.getCount() : 1;
        int feedCount = Math.min(MAX_SMELT_QUEUE - currentlyQueued, desiredFeed);

        if (!player.getAbilities().instabuild) {
            held.shrink(feedCount);
        }

        int newTotal = currentlyQueued + feedCount;
        int nextTimer = existing != null ? existing.ticksUntilNextSpit() : SMELT_TICKS_PER_ITEM;
        ACTIVE_SMELTS.put(dragon.getUUID(), new SmeltQueue(
                held.getItem(),
                resolved.singleResult().copy(),
                resolved.bonusResult() != null ? resolved.bonusResult().copy() : ItemStack.EMPTY,
                newTotal,
                nextTimer,
                resolved.multiYieldOre()
        ));

        serverLevel.playSound(null, dragon.blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.NEUTRAL, 0.9f, 0.85f);
        serverLevel.playSound(null, dragon.blockPosition(), SoundEvents.LAVA_POP, SoundSource.NEUTRAL, 0.7f, 1.1f);
        if (player instanceof ServerPlayer serverPlayer) {
            String basePart = resolved.singleResult().getCount() + "x " + resolved.singleResult().getHoverName().getString();
            String bonusPart = (resolved.bonusResult() != null && !resolved.bonusResult().isEmpty())
                    ? (" + " + resolved.bonusResult().getCount() + "x " + resolved.bonusResult().getHoverName().getString())
                    : "";
            String yieldSummary = resolved.multiYieldOre()
                    ? "(1–3 ingots each)"
                    : ("(" + basePart + bonusPart + " each)");
            serverPlayer.displayClientMessage(
                    Component.literal(dragon.getDisplayName().getString() + " smelting " + newTotal + "x " + held.getHoverName().getString() + " " + yieldSummary)
                            .withStyle(ChatFormatting.GOLD),
                    true
            );
        }
        return InteractionResult.SUCCESS;
    }

    private record ResolvedSmelt(ItemStack singleResult, ItemStack bonusResult, boolean multiYieldOre) {}

    private static boolean isToolOrArmor(ItemStack stack) {
        return stack.getItem() instanceof TieredItem || stack.getItem() instanceof ArmorItem;
    }

    private static ResolvedSmelt resolveSmeltForStack(Level level, ItemStack stack) {
        if (stack.has(DataComponents.FOOD) || isMeatOrFoodItem(stack)) return null;
        if (isToolOrArmor(stack)) {
            ResolvedSmelt toolOrArmorSmelt = resolveToolOrArmorSmelt(level, stack);
            if (toolOrArmorSmelt != null) {
                return toolOrArmorSmelt;
            }
        }

        Optional<RecipeHolder<SmeltingRecipe>> direct = level.getRecipeManager()
                .getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(stack.copyWithCount(1)), level);
        if (direct.isPresent()) {
            ItemStack res = direct.get().value().getResultItem(level.registryAccess());
            if (!res.isEmpty() && !res.has(DataComponents.FOOD) && !isMeatOrFoodItem(res)) {
                boolean isOreOrRaw = stack.is(Tags.Items.ORES)
                        || stack.is(Tags.Items.RAW_MATERIALS)
                        || isRawOrOreId(BuiltInRegistries.ITEM.getKey(stack.getItem()));
                return new ResolvedSmelt(res.copy(), ItemStack.EMPTY, isOreOrRaw);
            }
        }

        if (stack.getItem() instanceof BlockItem) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            String path = id.getPath();
            boolean isRawBlockTag = stack.is(Tags.Items.STORAGE_BLOCKS_RAW_IRON)
                    || stack.is(Tags.Items.STORAGE_BLOCKS_RAW_COPPER)
                    || stack.is(Tags.Items.STORAGE_BLOCKS_RAW_GOLD);

            if (isRawBlockTag || (path.startsWith("raw_") && path.endsWith("_block"))) {
                String rawItemPath = path.endsWith("_block") ? path.substring(0, path.length() - 6) : path;
                Item rawItem = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(id.getNamespace(), rawItemPath));
                if (rawItem != Items.AIR) {
                    Optional<RecipeHolder<SmeltingRecipe>> rawRecipe = level.getRecipeManager()
                            .getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(new ItemStack(rawItem)), level);
                    if (rawRecipe.isPresent()) {
                        ItemStack ingotResult = rawRecipe.get().value().getResultItem(level.registryAccess());
                        if (!ingotResult.isEmpty()) {
                            return new ResolvedSmelt(ingotResult.copyWithCount(ingotResult.getCount() * 9), ItemStack.EMPTY, true);
                        }
                    }
                }
            }
        }

        return null;
    }

    private static ResolvedSmelt resolveToolOrArmorSmelt(Level level, ItemStack stack) {
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        int pieceCount = countPieceMaterialUnits(level, stack, path);

        // Netherite tools & armor: returns exact diamond count + 1 Netherite Ingot
        if (path.startsWith("netherite_")) {
            return new ResolvedSmelt(
                    new ItemStack(Items.DIAMOND, pieceCount),
                    new ItemStack(Items.NETHERITE_INGOT, 1),
                    false
            );
        }

        // Diamond tools & armor: returns exact diamond count
        if (path.startsWith("diamond_")) {
            return new ResolvedSmelt(
                    new ItemStack(Items.DIAMOND, pieceCount),
                    ItemStack.EMPTY,
                    false
            );
        }

        Map<Item, Integer> ingredientCounts = new HashMap<>();
        for (RecipeHolder<CraftingRecipe> holder : level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            CraftingRecipe recipe = holder.value();
            ItemStack out = recipe.getResultItem(level.registryAccess());
            if (!out.isEmpty() && out.getItem() == stack.getItem()) {
                for (Ingredient ingredient : recipe.getIngredients()) {
                    if (ingredient.isEmpty()) continue;
                    for (ItemStack candidate : ingredient.getItems()) {
                        if (candidate.isEmpty()) continue;
                        Optional<RecipeHolder<SmeltingRecipe>> smeltCheck = level.getRecipeManager()
                                .getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(candidate.copyWithCount(1)), level);
                        if (smeltCheck.isPresent() && !smeltCheck.get().value().getResultItem(level.registryAccess()).isEmpty()) {
                            ingredientCounts.merge(candidate.getItem(), 1, Integer::sum);
                            break;
                        }
                    }
                }
                if (!ingredientCounts.isEmpty()) {
                    break;
                }
            }
        }

        if (!ingredientCounts.isEmpty()) {
            Map.Entry<Item, Integer> best = ingredientCounts.entrySet().stream()
                    .max(Map.Entry.comparingByValue())
                    .orElseThrow();
            Optional<RecipeHolder<SmeltingRecipe>> smeltRecipe = level.getRecipeManager()
                    .getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(new ItemStack(best.getKey())), level);
            if (smeltRecipe.isPresent()) {
                ItemStack ingotBase = smeltRecipe.get().value().getResultItem(level.registryAccess());
                if (!ingotBase.isEmpty()) {
                    return new ResolvedSmelt(ingotBase.copyWithCount(best.getValue()), ItemStack.EMPTY, false);
                }
            }
        }

        Item ingotItem = guessIngotItemFromPath(path);
        if (ingotItem != null && pieceCount > 0) {
            return new ResolvedSmelt(new ItemStack(ingotItem, pieceCount), ItemStack.EMPTY, false);
        }
        return null;
    }

    private static int countPieceMaterialUnits(Level level, ItemStack stack, String path) {
        for (RecipeHolder<CraftingRecipe> holder : level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            CraftingRecipe recipe = holder.value();
            ItemStack out = recipe.getResultItem(level.registryAccess());
            if (!out.isEmpty() && out.getItem() == stack.getItem()) {
                Map<Item, Integer> counts = new HashMap<>();
                for (Ingredient ingredient : recipe.getIngredients()) {
                    if (ingredient.isEmpty()) continue;
                    for (ItemStack candidate : ingredient.getItems()) {
                        if (!candidate.isEmpty()) {
                            counts.merge(candidate.getItem(), 1, Integer::sum);
                            break;
                        }
                    }
                }
                if (!counts.isEmpty()) {
                    return counts.values().stream().max(Integer::compareTo).orElse(guessStandardPieceCount(path));
                }
            }
        }
        return guessStandardPieceCount(path);
    }

    private static int guessStandardPieceCount(String path) {
        if (path.endsWith("_chestplate")) return 8;
        if (path.endsWith("_leggings")) return 7;
        if (path.endsWith("_helmet")) return 5;
        if (path.endsWith("_boots")) return 4;
        if (path.endsWith("_pickaxe") || path.endsWith("_axe")) return 3;
        if (path.endsWith("_hoe")) return 2;
        if (path.endsWith("_shovel") || path.endsWith("_sword")) return 1;
        return 1;
    }

    private static Item guessIngotItemFromPath(String path) {
        if (path.startsWith("iron_")) return Items.IRON_INGOT;
        if (path.startsWith("golden_") || path.startsWith("gold_")) return Items.GOLD_INGOT;
        if (path.startsWith("copper_")) return Items.COPPER_INGOT;
        if (path.startsWith("netherite_")) return Items.NETHERITE_INGOT;
        return null;
    }
    private static boolean isRawOrOreId(ResourceLocation id) {
        String path = id.getPath();
        return path.startsWith("raw_") || path.endsWith("_ore") || path.contains("_ore_");
    }

    public static void tickServer(DragonBase dragon, HybridData data) {
        if (!(dragon.level() instanceof ServerLevel serverLevel)) return;
        if (!isGronckleOrHybrid(dragon, data)) return;

        tickMobileSmeltery(dragon, serverLevel);
        tickTunnelBore(dragon, serverLevel);
    }

    private static void tickMobileSmeltery(DragonBase dragon, ServerLevel serverLevel) {
        SmeltQueue queue = ACTIVE_SMELTS.get(dragon.getUUID());
        if (queue == null) return;

        if (!dragon.isAlive() || queue.remainingItems() <= 0) {
            ACTIVE_SMELTS.remove(dragon.getUUID());
            return;
        }

        if (dragon.tickCount % 5 == 0) {
            Vec3 mouth = dragon.getEyePosition().add(dragon.getLookAngle().scale(dragon.getBbWidth() * 0.6D + 0.3D));
            serverLevel.sendParticles(ParticleTypes.LAVA, mouth.x, mouth.y, mouth.z, 2, 0.15D, 0.1D, 0.15D, 0.02D);
            serverLevel.sendParticles(ParticleTypes.SMOKE, mouth.x, mouth.y + 0.1D, mouth.z, 2, 0.15D, 0.1D, 0.15D, 0.01D);
        }

        int nextTicks = queue.ticksUntilNextSpit() - 1;
        if (nextTicks > 0) {
            ACTIVE_SMELTS.put(dragon.getUUID(), new SmeltQueue(
                    queue.inputItem(), queue.singleResult(), queue.bonusResult(), queue.remainingItems(), nextTicks, queue.multiYieldOre()
            ));
            return;
        }

        int multiplier = queue.multiYieldOre() ? (1 + dragon.getRandom().nextInt(3)) : 1;
        ItemStack output = queue.singleResult().copyWithCount(queue.singleResult().getCount() * multiplier);

        Vec3 look = dragon.getLookAngle();
        Vec3 mouth = dragon.getEyePosition().add(look.scale(dragon.getBbWidth() * 0.7D + 0.45D));
        ItemEntity drop = new ItemEntity(serverLevel, mouth.x, mouth.y, mouth.z, output);
        drop.setDeltaMovement(look.x * 0.25D, 0.18D, look.z * 0.25D);
        drop.setNoPickUpDelay();
        serverLevel.addFreshEntity(drop);

        if (queue.bonusResult() != null && !queue.bonusResult().isEmpty()) {
            ItemEntity bonusDrop = new ItemEntity(serverLevel, mouth.x, mouth.y, mouth.z, queue.bonusResult().copy());
            bonusDrop.setDeltaMovement(look.x * 0.22D, 0.20D, look.z * 0.22D);
            bonusDrop.setNoPickUpDelay();
            serverLevel.addFreshEntity(bonusDrop);
        }

        serverLevel.sendParticles(ParticleTypes.FLAME, mouth.x, mouth.y, mouth.z, 10, 0.18D, 0.12D, 0.18D, 0.03D);
        serverLevel.playSound(null, dragon.blockPosition(), SoundEvents.PLAYER_BURP, SoundSource.NEUTRAL, 0.75f, 0.8f);
        serverLevel.playSound(null, dragon.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.NEUTRAL, 0.45f, 1.2f);

        int remainingAfter = queue.remainingItems() - 1;
        if (remainingAfter > 0) {
            ACTIVE_SMELTS.put(dragon.getUUID(), new SmeltQueue(
                    queue.inputItem(), queue.singleResult(), queue.bonusResult(), remainingAfter, SMELT_TICKS_PER_ITEM, queue.multiYieldOre()
            ));
        } else {
            ACTIVE_SMELTS.remove(dragon.getUUID());
        }
    }
    private static void tickTunnelBore(DragonBase dragon, ServerLevel serverLevel) {
        if (!dragon.isTame() || !dragon.isAlive() || dragon.isOrderedToSit()) return;
        if (!QUARRY_MODE_DRAGONS.contains(dragon.getUUID())) return;

        LivingEntity controller = dragon.getControllingPassenger();
        LivingEntity owner = dragon.getOwner();

        Vec3 boreDir;
        if (controller != null) {
            boreDir = controller.getLookAngle();
        } else if (owner != null && owner.level() == serverLevel && owner.distanceToSqr(dragon) < 256.0D) {
            boreDir = owner.getLookAngle();
            Vec3 aheadOfOwner = owner.position().add(new Vec3(boreDir.x, 0.0D, boreDir.z).normalize().scale(2.5D));
            dragon.getNavigation().moveTo(aheadOfOwner.x, owner.getY(), aheadOfOwner.z, 1.35D);
        } else {
            boreDir = dragon.getLookAngle();
        }

        Vec3 horizontalLook = new Vec3(boreDir.x, 0.0D, boreDir.z);
        if (horizontalLook.lengthSqr() < 1.0E-4D) return;
        horizontalLook = horizontalLook.normalize();

        // Slower cadence (every 7 ticks) so block breaking is paced rather than instant
        if (dragon.tickCount % 7 != 0) return;

        Direction forward = Direction.getNearest(horizontalLook.x, 0.0D, horizontalLook.z);
        Direction right = forward.getClockWise();

        // Anchor right in front of the dragon so the first wall is included in the 3x4x3 cube
        BlockPos baseCenter = dragon.blockPosition().relative(forward, 1).above(1);
        BlockPos contactCenter = dragon.blockPosition().above(1);

        boolean progressedAny = false;
        boolean brokeAny = false;

        // Advance progress across the entire 3 wide x 4 tall x 3 deep cube on each pulse
        for (int depth = 0; depth <= 2; depth++) {
            BlockPos sliceCenter = baseCenter.relative(forward, depth);
            for (int dy = -1; dy <= 2; dy++) {
                for (int side = -1; side <= 1; side++) {
                    BlockPos targetPos = sliceCenter.above(dy).relative(right, side).immutable();
                    BlockState state = serverLevel.getBlockState(targetPos);
                    if (!isBoreableRock(serverLevel, targetPos, state)) {
                        BORE_PROGRESS.remove(targetPos);
                        if (depth == 0) {
                            BlockPos adjacentPos = contactCenter.above(dy).relative(right, side).immutable();
                            BlockState adjState = serverLevel.getBlockState(adjacentPos);
                            if (isBoreableRock(serverLevel, adjacentPos, adjState)) {
                                targetPos = adjacentPos;
                                state = adjState;
                            } else {
                                continue;
                            }
                        } else {
                            continue;
                        }
                    }

                    float hardness = Math.max(0.5f, state.getDestroySpeed(serverLevel, targetPos));
                    float stepProgress = Math.min(0.45f, 0.65f / hardness);
                    float nextProgress = BORE_PROGRESS.getOrDefault(targetPos, 0.0f) + stepProgress;
                    progressedAny = true;

                    if (nextProgress >= 1.0f) {
                        BORE_PROGRESS.remove(targetPos);
                        serverLevel.destroyBlockProgress(dragon.getId(), targetPos, -1);
                        serverLevel.destroyBlock(targetPos, true, dragon);
                        brokeAny = true;
                    } else {
                        BORE_PROGRESS.put(targetPos, nextProgress);
                        int crackStage = Math.min(9, Math.max(0, (int) (nextProgress * 10.0f)));
                        serverLevel.destroyBlockProgress(dragon.getId(), targetPos, crackStage);
                    }
                }
            }
        }

        if (brokeAny) {
            serverLevel.playSound(null, baseCenter, SoundEvents.BASALT_BREAK, SoundSource.BLOCKS, 0.85f, 0.7f);
            serverLevel.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, baseCenter.getX() + 0.5D, baseCenter.getY() + 0.5D, baseCenter.getZ() + 0.5D, 8, 0.85D, 0.95D, 0.85D, 0.02D);
        } else if (progressedAny) {
            serverLevel.playSound(null, baseCenter, SoundEvents.STONE_HIT, SoundSource.BLOCKS, 0.55f, 0.85f);
        }
    }
    private static boolean isBoreableRock(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()) {
            return false;
        }
        float destroySpeed = state.getDestroySpeed(level, pos);
        if (destroySpeed < 0.0f || destroySpeed > 12.0f) {
            return false;
        }
        if (state.is(Tags.Blocks.ORES)) {
            return false;
        }
        return state.is(BlockTags.BASE_STONE_OVERWORLD)
                || state.is(BlockTags.BASE_STONE_NETHER)
                || state.is(BlockTags.DIRT)
                || state.is(BlockTags.SAND)
                || state.is(BlockTags.TERRACOTTA)
                || state.is(Blocks.COBBLESTONE)
                || state.is(Blocks.COBBLED_DEEPSLATE)
                || state.is(Blocks.GRAVEL)
                || state.is(Blocks.SANDSTONE)
                || state.is(Blocks.RED_SANDSTONE)
                || state.is(Blocks.END_STONE)
                || state.is(Blocks.BASALT)
                || state.is(Blocks.SMOOTH_BASALT)
                || state.is(Blocks.BLACKSTONE)
                || state.is(Blocks.CALCITE);
    }

    private static boolean isMeatItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (stack.is(Tags.Items.FOODS_RAW_MEAT) || stack.is(Tags.Items.FOODS_COOKED_MEAT)) {
            return true;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id == null) return false;
        String path = id.getPath().toLowerCase(Locale.ROOT);
        return path.contains("beef") || path.contains("pork") || path.contains("chicken")
                || path.contains("mutton") || path.contains("rabbit") || path.contains("cod")
                || path.contains("salmon") || path.contains("meat") || path.contains("steak")
                || path.contains("chop") || path.contains("fish");
    }

    private static boolean isMeatOrFoodItem(ItemStack s) { if (s == null || s.isEmpty() || s.has(DataComponents.FOOD)) return true; if (s.is(Tags.Items.FOODS_RAW_MEAT) || s.is(Tags.Items.FOODS_COOKED_MEAT)) return true; String p = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().toLowerCase(Locale.ROOT); return p.contains("beef") || p.contains("pork") || p.contains("chicken") || p.contains("mutton") || p.contains("rabbit") || p.contains("cod") || p.contains("salmon") || p.contains("meat") || p.contains("steak") || p.contains("chop") || p.contains("fish") || p.contains("flesh") || p.contains("cooked_"); }
}