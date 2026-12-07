package com.dragonhybrids.util;

import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import net.magister.bookofdragons.entity.ability.SelfImmolationAbility;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.magister.bookofdragons.entity.custom.dragon.MonstrousnightmareEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmokingRecipe;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class NightmareUtilityHandler {

    private static final int MAX_SMOKE_QUEUE = 16;
    private static final int SMOKE_TICKS_PER_ITEM = 45;
    private static final int FURNACE_BOOST_RADIUS = 6;
    private static final int SPONGE_DRY_RADIUS = 5;

    private record SmokeQueue(
            Item inputItem,
            ItemStack cookedResult,
            int remainingItems,
            int ticksUntilNextSpit
    ) {}

    private static final Map<UUID, SmokeQueue> ACTIVE_SMOKES = new ConcurrentHashMap<>();
    private static Field COOKING_PROGRESS_FIELD;
    private static Field COOKING_TOTAL_TIME_FIELD;
    private static boolean furnaceReflectionInitialized = false;

    private NightmareUtilityHandler() {}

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
        if (!(event.getTarget() instanceof DragonBase dragon)) return;
        InteractionResult result = handleDragonInteract(dragon, event.getEntity(), event.getHand());
        if (result != null) {
            event.setCanceled(true);
            event.setCancellationResult(result);
        }
    }

    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof DragonBase dragon) {
            ACTIVE_SMOKES.remove(dragon.getUUID());
        }
    }

    public static void tickServer(DragonBase dragon, HybridData data) {
        if (dragon.level().isClientSide() || !(dragon.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!dragon.isAlive()) {
            ACTIVE_SMOKES.remove(dragon.getUUID());
            return;
        }
        if (!isNightmareOrHybrid(dragon, data)) {
            return;
        }

        tickFoodSmoker(dragon, serverLevel);

        if (!dragon.isTame()) {
            return;
        }

        if (dragon.tickCount % 4 == 0) {
            boostNearbyFurnaces(dragon, serverLevel);
        }

        if (dragon.tickCount % 20 == 0) {
            dryNearbySponges(dragon, serverLevel);
        }
    }

    public static InteractionResult handleDragonInteract(DragonBase dragon, Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return null;
        if (!dragon.isTame() || !player.getUUID().equals(dragon.getOwnerUUID())) return null;

        HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
        if (!isNightmareOrHybrid(dragon, data)) return null;
        if (GronckleUtilityHandler.isGronckleOrHybrid(dragon, data)) return null;

        ItemStack held = player.getItemInHand(hand);
        if (held.isEmpty()) return null;
        if (CaveCompanionHandler.isSmallPerchableDragon(dragon) && !player.isShiftKeyDown()) {
            return null;
        }

        Level level = player.level();
        ItemStack cookedStack = resolveFoodCookResult(level, held);
        if (cookedStack == null || cookedStack.isEmpty()) {
            return null;
        }

        if (level.isClientSide() || !(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.SUCCESS;
        }

        SmokeQueue existing = ACTIVE_SMOKES.get(dragon.getUUID());
        if (existing != null && existing.inputItem() != held.getItem()) {
            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.displayClientMessage(
                        net.minecraft.network.chat.Component.literal(
                                dragon.getDisplayName().getString() + " is currently smoking " + existing.inputItem().getDescription().getString() + "!"
                        ).withStyle(net.minecraft.ChatFormatting.YELLOW),
                        true
                );
            }
            return InteractionResult.CONSUME;
        }

        int currentlyQueued = existing != null ? existing.remainingItems() : 0;
        if (currentlyQueued >= MAX_SMOKE_QUEUE) {
            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.displayClientMessage(
                        net.minecraft.network.chat.Component.literal(
                                dragon.getDisplayName().getString() + "'s smoker is full (" + MAX_SMOKE_QUEUE + " queued)!"
                        ).withStyle(net.minecraft.ChatFormatting.YELLOW),
                        true
                );
            }
            return InteractionResult.CONSUME;
        }

        int desiredFeed = player.isShiftKeyDown() ? held.getCount() : 1;
        int feedCount = Math.min(MAX_SMOKE_QUEUE - currentlyQueued, desiredFeed);

        if (!player.getAbilities().instabuild) {
            held.shrink(feedCount);
        }

        int newTotal = currentlyQueued + feedCount;
        int nextTimer = existing != null ? existing.ticksUntilNextSpit() : SMOKE_TICKS_PER_ITEM;
        ACTIVE_SMOKES.put(dragon.getUUID(), new SmokeQueue(
                held.getItem(),
                cookedStack.copy(),
                newTotal,
                nextTimer
        ));

        serverLevel.playSound(null, dragon.blockPosition(), SoundEvents.CAMPFIRE_CRACKLE, SoundSource.NEUTRAL, 0.9f, 1.05f);
        serverLevel.sendParticles(ParticleTypes.SMOKE, dragon.getX(), dragon.getEyeY(), dragon.getZ(), 6, 0.2D, 0.15D, 0.2D, 0.02D);
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.displayClientMessage(
                    net.minecraft.network.chat.Component.literal(
                            dragon.getDisplayName().getString() + " smoking " + newTotal + "x " + held.getHoverName().getString()
                    ).withStyle(net.minecraft.ChatFormatting.GOLD),
                    true
            );
        }
        return InteractionResult.SUCCESS;
    }

    private static void tickFoodSmoker(DragonBase dragon, ServerLevel serverLevel) {
        SmokeQueue queue = ACTIVE_SMOKES.get(dragon.getUUID());
        if (queue == null) return;

        if (!dragon.isAlive() || queue.remainingItems() <= 0) {
            ACTIVE_SMOKES.remove(dragon.getUUID());
            return;
        }

        if (dragon.tickCount % 5 == 0) {
            Vec3 mouth = dragon.getEyePosition().add(dragon.getLookAngle().scale(dragon.getBbWidth() * 0.6D + 0.3D));
            serverLevel.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, mouth.x, mouth.y, mouth.z, 2, 0.15D, 0.12D, 0.15D, 0.015D);
            serverLevel.sendParticles(ParticleTypes.FLAME, mouth.x, mouth.y, mouth.z, 1, 0.1D, 0.08D, 0.1D, 0.01D);
        }

        int nextTicks = queue.ticksUntilNextSpit() - 1;
        if (nextTicks > 0) {
            ACTIVE_SMOKES.put(dragon.getUUID(), new SmokeQueue(
                    queue.inputItem(), queue.cookedResult(), queue.remainingItems(), nextTicks
            ));
            return;
        }

        ItemStack output = queue.cookedResult().copy();
        Vec3 look = dragon.getLookAngle();
        Vec3 mouth = dragon.getEyePosition().add(look.scale(dragon.getBbWidth() * 0.7D + 0.45D));
        ItemEntity drop = new ItemEntity(serverLevel, mouth.x, mouth.y, mouth.z, output);
        drop.setDeltaMovement(look.x * 0.22D, 0.16D, look.z * 0.22D);
        drop.setNoPickUpDelay();
        serverLevel.addFreshEntity(drop);

        serverLevel.sendParticles(ParticleTypes.SMOKE, mouth.x, mouth.y, mouth.z, 8, 0.18D, 0.12D, 0.18D, 0.02D);
        serverLevel.playSound(null, dragon.blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.NEUTRAL, 0.75f, 1.05f);
        serverLevel.playSound(null, dragon.blockPosition(), SoundEvents.CAMPFIRE_CRACKLE, SoundSource.NEUTRAL, 0.55f, 1.25f);

        int remainingAfter = queue.remainingItems() - 1;
        if (remainingAfter > 0) {
            ACTIVE_SMOKES.put(dragon.getUUID(), new SmokeQueue(
                    queue.inputItem(), queue.cookedResult(), remainingAfter, SMOKE_TICKS_PER_ITEM
            ));
        } else {
            ACTIVE_SMOKES.remove(dragon.getUUID());
        }
    }

    private static void boostNearbyFurnaces(DragonBase dragon, ServerLevel serverLevel) {
        initFurnaceReflection();
        if (COOKING_PROGRESS_FIELD == null || COOKING_TOTAL_TIME_FIELD == null) return;

        boolean immolated = isImmolated(dragon);
        int extraProgress = immolated ? 4 : 2;

        BlockPos center = dragon.blockPosition();
        for (int dx = -FURNACE_BOOST_RADIUS; dx <= FURNACE_BOOST_RADIUS; dx++) {
            for (int dy = -3; dy <= 3; dy++) {
                for (int dz = -FURNACE_BOOST_RADIUS; dz <= FURNACE_BOOST_RADIUS; dz++) {
                    BlockPos pos = center.offset(dx, dy, dz);
                    BlockEntity be = serverLevel.getBlockEntity(pos);
                    if (!(be instanceof AbstractFurnaceBlockEntity furnace)) continue;

                    try {
                        int progress = COOKING_PROGRESS_FIELD.getInt(furnace);
                        int totalTime = COOKING_TOTAL_TIME_FIELD.getInt(furnace);
                        if (progress > 0 && totalTime > 1 && progress < totalTime - 1) {
                            int boosted = Math.min(totalTime - 1, progress + extraProgress);
                            COOKING_PROGRESS_FIELD.setInt(furnace, boosted);
                            furnace.setChanged();
                            if (serverLevel.random.nextFloat() < 0.25f) {
                                serverLevel.sendParticles(
                                        ParticleTypes.FLAME,
                                        pos.getX() + 0.5D,
                                        pos.getY() + 1.05D,
                                        pos.getZ() + 0.5D,
                                        1, 0.15D, 0.05D, 0.15D, 0.01D
                                );
                            }
                        }
                    } catch (IllegalAccessException ignored) {
                    }
                }
            }
        }
    }

    private static void dryNearbySponges(DragonBase dragon, ServerLevel serverLevel) {
        BlockPos center = dragon.blockPosition();
        for (int dx = -SPONGE_DRY_RADIUS; dx <= SPONGE_DRY_RADIUS; dx++) {
            for (int dy = -3; dy <= 3; dy++) {
                for (int dz = -SPONGE_DRY_RADIUS; dz <= SPONGE_DRY_RADIUS; dz++) {
                    BlockPos pos = center.offset(dx, dy, dz);
                    BlockState state = serverLevel.getBlockState(pos);
                    if (state.is(Blocks.WET_SPONGE)) {
                        serverLevel.setBlock(pos, Blocks.SPONGE.defaultBlockState(), 3);
                        serverLevel.sendParticles(
                                ParticleTypes.CLOUD,
                                pos.getX() + 0.5D,
                                pos.getY() + 0.6D,
                                pos.getZ() + 0.5D,
                                8, 0.25D, 0.2D, 0.25D, 0.02D
                        );
                        serverLevel.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.6f, 1.25f);
                    }
                }
            }
        }
    }

    private static ItemStack resolveFoodCookResult(Level level, ItemStack stack) {
        if (!stack.has(DataComponents.FOOD)) {
            return null;
        }

        SingleRecipeInput input = new SingleRecipeInput(stack.copyWithCount(1));
        Optional<RecipeHolder<SmokingRecipe>> smoking = level.getRecipeManager()
                .getRecipeFor(RecipeType.SMOKING, input, level);
        if (smoking.isPresent()) {
            ItemStack res = smoking.get().value().getResultItem(level.registryAccess());
            if (!res.isEmpty()) return res.copy();
        }

        Optional<RecipeHolder<SmeltingRecipe>> smelting = level.getRecipeManager()
                .getRecipeFor(RecipeType.SMELTING, input, level);
        if (smelting.isPresent()) {
            ItemStack res = smelting.get().value().getResultItem(level.registryAccess());
            if (!res.isEmpty()) return res.copy();
        }

        return null;
    }

    private static boolean isNightmareOrHybrid(DragonBase dragon, HybridData data) {
        if (dragon instanceof MonstrousnightmareEntity) return true;
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(dragon.getType());
        if (id != null && id.getPath().contains("nightmare")) return true;
        if (data != null && data.isHybrid()) {
            if ("monstrousnightmare".equalsIgnoreCase(data.motherSpecies())
                    || "monstrousnightmare".equalsIgnoreCase(data.fatherSpecies())
                    || "monstrousnightmare".equalsIgnoreCase(data.abilitySpecies())
                    || "monstrousnightmare".equalsIgnoreCase(data.breathSpecies())) {
                return true;
            }
        }
        return false;
    }

    private static boolean isImmolated(DragonBase dragon) {
        if (dragon instanceof MonstrousnightmareEntity nightmare && nightmare.isSelfImmolating()) {
            return true;
        }
        return dragon.getSecondaryAbility() instanceof SelfImmolationAbility ability && ability.isActive();
    }

    private static void initFurnaceReflection() {
        if (furnaceReflectionInitialized) return;
        furnaceReflectionInitialized = true;
        try {
            COOKING_PROGRESS_FIELD = AbstractFurnaceBlockEntity.class.getDeclaredField("cookingProgress");
            COOKING_PROGRESS_FIELD.setAccessible(true);
            COOKING_TOTAL_TIME_FIELD = AbstractFurnaceBlockEntity.class.getDeclaredField("cookingTotalTime");
            COOKING_TOTAL_TIME_FIELD.setAccessible(true);
        } catch (NoSuchFieldException ignored) {
            COOKING_PROGRESS_FIELD = null;
            COOKING_TOTAL_TIME_FIELD = null;
        }
    }
}