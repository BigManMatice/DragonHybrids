package com.dragonhybrids.block.entity;

import com.dragonhybrids.menu.DragonFeederMenu;
import com.dragonhybrids.registry.DragonFeederRegistry;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.magister.liberanimalium.chassis.component.simulation.FaunaNeedsSystem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;

public class DragonFeederBlockEntity extends RandomizableContainerBlockEntity {
    public static final int SLOT_COUNT = 9;
    private static final int FEED_INTERVAL_TICKS = 40;
    private static final double FEED_RADIUS = 8.0D;
    private static final int HUNGER_EAT_THRESHOLD = 92; // FaunaNeedsSystem max hunger is 100

    private NonNullList<ItemStack> items = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);
    private int cooldown = 0;

    public DragonFeederBlockEntity(BlockPos pos, BlockState state) {
        super(DragonFeederRegistry.DRAGON_FEEDER_BE.get(), pos, state);
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.dragonhybrids.dragon_feeder");
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return this.items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> items) {
        this.items = items;
    }

    @Override
    public int getContainerSize() {
        return SLOT_COUNT;
    }

    @Override
    public void setChanged() {
        super.setChanged();
        if (this.level != null && !this.level.isClientSide) {
            BlockState state = this.getBlockState();
            this.level.sendBlockUpdated(this.worldPosition, state, state, 3);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        ContainerHelper.saveAllItems(tag, this.items, true, registries);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected AbstractContainerMenu createMenu(int containerId, Inventory playerInventory) {
        return new DragonFeederMenu(containerId, playerInventory, this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!this.trySaveLootTable(tag)) {
            ContainerHelper.saveAllItems(tag, this.items, registries);
        }
        tag.putInt("FeedCooldown", this.cooldown);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.items = NonNullList.withSize(this.getContainerSize(), ItemStack.EMPTY);
        if (!this.tryLoadLootTable(tag)) {
            ContainerHelper.loadAllItems(tag, this.items, registries);
        }
        this.cooldown = tag.getInt("FeedCooldown");
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, DragonFeederBlockEntity feeder) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        if (level.hasNeighborSignal(pos)) return;
        if (feeder.cooldown > 0) {
            feeder.cooldown--;
            return;
        }
        feeder.cooldown = FEED_INTERVAL_TICKS;
        if (feeder.isEmpty()) return;

        AABB box = new AABB(pos).inflate(FEED_RADIUS, 4.0D, FEED_RADIUS);
        List<DragonBase> dragons = serverLevel.getEntitiesOfClass(DragonBase.class, box,
                d -> d.isAlive() && d.isTame() && !d.isEating());
        if (dragons.isEmpty()) return;

        boolean fedAny = false;
        for (DragonBase dragon : dragons) {
            FaunaNeedsSystem needs = dragon.getNeedsSystem();
            boolean needsHeal = dragon.getHealth() < dragon.getMaxHealth();
            boolean isHungry = needs != null && needs.getFoodLevel() < HUNGER_EAT_THRESHOLD;
            boolean isBaby = dragon.isBaby();
            boolean breedingReady = isDragonBondBreedingReady(serverLevel, dragon);
            if (!needsHeal && !isHungry && !isBaby && !breedingReady) {
                continue;
            }

            int slot = feeder.findBestFoodSlot(dragon, breedingReady);
            if (slot < 0) continue;

            ItemStack stack = feeder.getItem(slot);
            ItemStack single = stack.copyWithCount(1);
            boolean favorite = dragon.isFavoriteFood(single);

            stack.shrink(1);
            if (stack.isEmpty()) {
                feeder.setItem(slot, ItemStack.EMPTY);
            }

            if (needs != null) {
                int foodBefore = needs.getFoodLevel();
                boolean ateFoodProps = needs.eat(single);
                // Fallback for non-FoodProperties items (e.g. Gronckle stone/ores) or if all nutrition went to healing
                if (!ateFoodProps || needs.getFoodLevel() <= foodBefore) {
                    needs.feed(favorite ? 25 : 15);
                }
            }
            if (needsHeal && dragon.getHealth() < dragon.getMaxHealth()) {
                dragon.heal(favorite ? 6.0F : 4.0F);
            }
            if (isBaby) {
                dragon.ageUp(favorite ? 15 : 8);
            }
            if (breedingReady) {
                triggerDragonBondSeason(serverLevel, dragon);
            }

            serverLevel.playSound(null, dragon.blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.NEUTRAL,
                    0.85F, 0.95F + serverLevel.random.nextFloat() * 0.15F);
            serverLevel.sendParticles(breedingReady ? ParticleTypes.HEART : ParticleTypes.HAPPY_VILLAGER,
                    dragon.getX(), dragon.getY() + dragon.getBbHeight() * 0.7D, dragon.getZ(),
                    6, 0.35D, 0.25D, 0.35D, 0.02D);
            fedAny = true;
            break;
        }

        if (fedAny) {
            feeder.setChanged();
        }
    }

    private int findBestFoodSlot(DragonBase dragon, boolean preferFavorite) {
        int fallbackSlot = -1;
        for (int i = 0; i < this.items.size(); i++) {
            ItemStack stack = this.items.get(i);
            if (stack.isEmpty()) continue;
            if (dragon.isDislikedFood(stack)) continue;
            if (dragon.isFavoriteFood(stack)) {
                return i;
            }
            if (!preferFavorite && fallbackSlot < 0 && dragon.isFood(stack)) {
                fallbackSlot = i;
            }
        }
        return fallbackSlot;
    }

    private static boolean isDragonBondBreedingReady(ServerLevel level, DragonBase dragon) {
        if (dragon.isBaby()) return false;
        try {
            Class<?> bondDataCls = Class.forName("net.dragonbond.data.DragonBondData");
            Method getMethod = bondDataCls.getMethod("get", MinecraftServer.class);
            Object data = getMethod.invoke(null, level.getServer());
            Method bondMethod = bondDataCls.getMethod("bond", UUID.class);
            Object bond = bondMethod.invoke(data, dragon.getUUID());
            if (bond == null) return false;
            Field breedingField = bond.getClass().getField("breeding");
            if (!breedingField.getBoolean(bond)) return false;
            Field cooldownField = bond.getClass().getField("breedCooldownUntil");
            long cooldownUntil = cooldownField.getLong(bond);
            return level.getGameTime() >= cooldownUntil;
        } catch (Throwable ignored) {
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    private static void triggerDragonBondSeason(ServerLevel level, DragonBase dragon) {
        try {
            Class<?> breedingCls = Class.forName("net.dragonbond.breed.Breeding");
            Field seasonField = breedingCls.getDeclaredField("SEASON");
            seasonField.setAccessible(true);
            Object mapObj = seasonField.get(null);
            if (mapObj instanceof java.util.Map) {
                java.util.Map<UUID, Long> seasonMap = (java.util.Map<UUID, Long>) mapObj;
                long until = level.getGameTime() + 2400L;
                Long existing = seasonMap.get(dragon.getUUID());
                if (existing == null || existing < level.getGameTime()) {
                    seasonMap.put(dragon.getUUID(), until);
                }
            }
        } catch (Throwable ignored) {}
    }
}