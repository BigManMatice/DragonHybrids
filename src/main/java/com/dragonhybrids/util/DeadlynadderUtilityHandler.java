package com.dragonhybrids.util;

import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.magister.bookofdragons.entity.custom.dragon.DeadlynadderEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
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
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.joml.Vector3f;

import java.lang.reflect.Method;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class DeadlynadderUtilityHandler {
    private static final int MANUAL_COOLDOWN_TICKS = 20;
    private static final double SEARCH_RADIUS = 32.0D;
    private static final int BLOCK_SCAN_XZ = 20;
    private static final int BLOCK_SCAN_Y = 10;
    private static final int TRAIL_DURATION_TICKS = 220; // 11 seconds
    private static final int TRAIL_STEP_INTERVAL = 3;

    public enum TrackMode {
        ITEM_OR_SOURCE("Item / Block / Loot"),
        OTHER_DRAGONS("Other Dragons"),
        PLAYERS("Players");

        private final String label;

        TrackMode(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }

        public TrackMode next() {
            TrackMode[] vals = values();
            return vals[(this.ordinal() + 1) % vals.length];
        }
    }

    private record ActiveTrail(
            TrackMode mode,
            Item targetItem,
            UUID ownerUuid,
            UUID targetEntityUuid,
            BlockPos targetBlockPos,
            int remainingTicks
    ) {}

    private record TargetMatch(UUID entityUuid, BlockPos blockPos, double distSq, String summary) {}

    private static final Map<UUID, Long> LAST_TRIGGER = new ConcurrentHashMap<>();
    private static final Map<UUID, TrackMode> DRAGON_MODES = new ConcurrentHashMap<>();
    private static final Map<UUID, ActiveTrail> ACTIVE_TRAILS = new ConcurrentHashMap<>();

    private DeadlynadderUtilityHandler() {}

    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof Entity target)) return;
        InteractionResult result = handleInteract(target, event.getEntity(), event.getHand());
        if (result != null) {
            event.setCanceled(true);
            event.setCancellationResult(result);
        }
    }

    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof DragonBase dragon) {
            UUID id = dragon.getUUID();
            LAST_TRIGGER.remove(id);
            DRAGON_MODES.remove(id);
            ACTIVE_TRAILS.remove(id);
        }
    }

    public static void tickServer(DragonBase dragon, HybridData data) {
        if (dragon.level().isClientSide() || !(dragon.level() instanceof ServerLevel level)) {
            return;
        }
        if (!dragon.isAlive() || dragon.isRemoved() || !dragon.isTame()) {
            ACTIVE_TRAILS.remove(dragon.getUUID());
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

        if (dragon.tickCount % TRAIL_STEP_INTERVAL == 0) {
            Vec3 dest = resolveTrailDestination(level, trail);
            if (dest != null) {
                Player owner = trail.ownerUuid() != null ? level.getPlayerByUUID(trail.ownerUuid()) : null;
                spawnParticleTrail(dragon, owner, level, dest);
            }
        }

        int next = trail.remainingTicks() - 1;
        if (next > 0) {
            ACTIVE_TRAILS.put(dragon.getUUID(), new ActiveTrail(
                    trail.mode(),
                    trail.targetItem(),
                    trail.ownerUuid(),
                    trail.targetEntityUuid(),
                    trail.targetBlockPos(),
                    next
            ));
        } else {
            ACTIVE_TRAILS.remove(dragon.getUUID());
        }
    }

    public static InteractionResult handleInteract(Entity target, Player player, InteractionHand hand) {
        if (!(target instanceof DragonBase dragon)) return null;
        if (!dragon.isTame() || !player.getUUID().equals(dragon.getOwnerUUID())) return null;

        HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
        if (!isDeadlynadderOrHybrid(dragon, data)) return null;

        boolean offhandStaff = hasRattlestaffInOffhand(player);
        boolean mainhandStaff = hasRattlestaffInMainhand(player);
        if (!player.isShiftKeyDown() || (!offhandStaff && !mainhandStaff)) {
            return null;
        }

        if (offhandStaff && !player.getMainHandItem().isEmpty()) {
            if (hand != InteractionHand.MAIN_HAND) {
                return InteractionResult.CONSUME;
            }
        } else if (hand != InteractionHand.MAIN_HAND) {
            return null;
        }

        if (player.level().isClientSide() || !(player.level() instanceof ServerLevel level)) {
            return InteractionResult.SUCCESS;
        }

        long now = level.getGameTime();
        Long prev = LAST_TRIGGER.get(dragon.getUUID());
        if (prev != null && (now - prev) < MANUAL_COOLDOWN_TICKS) {
            return InteractionResult.CONSUME;
        }
        LAST_TRIGGER.put(dragon.getUUID(), now);

        ItemStack mainStack = player.getMainHandItem();
        TrackMode mode;
        Item targetItem;

        if (offhandStaff && !mainStack.isEmpty()) {
            mode = TrackMode.ITEM_OR_SOURCE;
            targetItem = mainStack.getItem();
            DRAGON_MODES.put(dragon.getUUID(), mode);
        } else if (mainhandStaff && !player.getOffhandItem().isEmpty()) {
            mode = TrackMode.ITEM_OR_SOURCE;
            targetItem = player.getOffhandItem().getItem();
            DRAGON_MODES.put(dragon.getUUID(), mode);
        } else {
            TrackMode current = DRAGON_MODES.getOrDefault(dragon.getUUID(), TrackMode.ITEM_OR_SOURCE);
            mode = current.next();
            DRAGON_MODES.put(dragon.getUUID(), mode);
            targetItem = Items.LEATHER;
        }

        TargetMatch match = switch (mode) {
            case ITEM_OR_SOURCE -> findClosestMatchOrSource(dragon, level, targetItem);
            case OTHER_DRAGONS -> findClosestOtherDragon(dragon, level);
            case PLAYERS -> findClosestPlayer(dragon, level, player);
        };

        if (match != null) {
            ACTIVE_TRAILS.put(dragon.getUUID(), new ActiveTrail(
                    mode,
                    targetItem,
                    player.getUUID(),
                    match.entityUuid(),
                    match.blockPos(),
                    TRAIL_DURATION_TICKS
            ));

            if (match.entityUuid() != null) {
                Entity ent = level.getEntity(match.entityUuid());
                if (ent instanceof LivingEntity living) {
                    living.addEffect(new MobEffectInstance(MobEffects.GLOWING, TRAIL_DURATION_TICKS, 0, true, false, true));
                    dragon.getLookControl().setLookAt(living, 30.0f, 30.0f);
                } else if (ent != null) {
                    ent.setGlowingTag(true);
                    dragon.getLookControl().setLookAt(ent, 30.0f, 30.0f);
                }
            } else if (match.blockPos() != null) {
                dragon.getLookControl().setLookAt(
                        match.blockPos().getX() + 0.5D,
                        match.blockPos().getY() + 0.5D,
                        match.blockPos().getZ() + 0.5D,
                        30.0f,
                        30.0f
                );
            }

            Vec3 dest = resolveTrailDestination(level, ACTIVE_TRAILS.get(dragon.getUUID()));
            if (dest != null) {
                spawnParticleTrail(dragon, player, level, dest);
            }
            level.playSound(null, dragon.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.85f, 1.3f);
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(
                        Component.literal(dragon.getDisplayName().getString() + " [" + mode.label() + "] -> " + match.summary())
                                .withStyle(ChatFormatting.GOLD),
                        true
                );
            }
        } else {
            ACTIVE_TRAILS.remove(dragon.getUUID());
            level.playSound(null, dragon.blockPosition(), SoundEvents.WOLF_AMBIENT, SoundSource.NEUTRAL, 0.65f, 1.15f);
            if (player instanceof ServerPlayer sp) {
                String queryLabel = (mode == TrackMode.ITEM_OR_SOURCE)
                        ? mode.label() + " (" + targetItem.getDescription().getString() + ")"
                        : mode.label();
                sp.displayClientMessage(
                        Component.literal(dragon.getDisplayName().getString() + " [" + queryLabel + "]: no match within " + (int) SEARCH_RADIUS + "m")
                                .withStyle(ChatFormatting.AQUA),
                        true
                );
            }
        }

        return InteractionResult.SUCCESS;
    }

    private static TargetMatch findClosestOtherDragon(DragonBase nadder, ServerLevel level) {
        double maxDistSq = SEARCH_RADIUS * SEARCH_RADIUS;
        List<DragonBase> dragons = level.getEntitiesOfClass(
                DragonBase.class,
                new AABB(nadder.blockPosition()).inflate(SEARCH_RADIUS),
                d -> d.isAlive()
                        && !d.isSpectator()
                        && !d.getUUID().equals(nadder.getUUID())
                        && d.distanceToSqr(nadder) <= maxDistSq
        );
        return dragons.stream()
                .min(Comparator.comparingDouble(d -> d.distanceToSqr(nadder)))
                .map(d -> new TargetMatch(
                        d.getUUID(),
                        null,
                        d.distanceToSqr(nadder),
                        "dragon: " + d.getDisplayName().getString()
                ))
                .orElse(null);
    }

    private static TargetMatch findClosestPlayer(DragonBase nadder, ServerLevel level, Player requester) {
        double maxDistSq = SEARCH_RADIUS * SEARCH_RADIUS;
        List<Player> players = level.getEntitiesOfClass(
                Player.class,
                new AABB(nadder.blockPosition()).inflate(SEARCH_RADIUS),
                p -> p.isAlive()
                        && !p.isSpectator()
                        && !p.getUUID().equals(requester.getUUID())
                        && p.distanceToSqr(nadder) <= maxDistSq
        );
        return players.stream()
                .min(Comparator.comparingDouble(p -> p.distanceToSqr(nadder)))
                .map(p -> new TargetMatch(
                        p.getUUID(),
                        null,
                        p.distanceToSqr(nadder),
                        "player: " + p.getDisplayName().getString()
                ))
                .orElse(null);
    }

    private static TargetMatch findClosestMatchOrSource(DragonBase dragon, ServerLevel level, Item targetItem) {
        double maxDistSq = SEARCH_RADIUS * SEARCH_RADIUS;
        TargetMatch best = null;

        List<ItemEntity> itemDrops = level.getEntitiesOfClass(
                ItemEntity.class,
                new AABB(dragon.blockPosition()).inflate(SEARCH_RADIUS),
                e -> e.isAlive() && !e.getItem().isEmpty() && e.getItem().is(targetItem) && e.distanceToSqr(dragon) <= maxDistSq
        );
        for (ItemEntity drop : itemDrops) {
            double dSq = drop.distanceToSqr(dragon);
            if (best == null || dSq < best.distSq()) {
                best = new TargetMatch(drop.getUUID(), null, dSq, "drop: " + targetItem.getDescription().getString());
            }
        }

        BlockPos origin = dragon.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(
                origin.offset(-BLOCK_SCAN_XZ, -BLOCK_SCAN_Y, -BLOCK_SCAN_XZ),
                origin.offset(BLOCK_SCAN_XZ, BLOCK_SCAN_Y, BLOCK_SCAN_XZ)
        )) {
            double dSq = pos.distSqr(origin);
            if (dSq > maxDistSq) continue;
            if (best != null && dSq >= best.distSq()) continue;

            BlockState state = level.getBlockState(pos);
            if (state.isAir()) continue;

            Block block = state.getBlock();
            if (block.asItem() == targetItem) {
                best = new TargetMatch(null, pos.immutable(), dSq, "block: " + block.getName().getString());
                continue;
            }

            BlockEntity be = level.getBlockEntity(pos);
            List<ItemStack> drops = Block.getDrops(state, level, pos, be, dragon, ItemStack.EMPTY);
            if (drops.stream().anyMatch(s -> !s.isEmpty() && s.is(targetItem))) {
                best = new TargetMatch(null, pos.immutable(), dSq, "source block: " + block.getName().getString());
                continue;
            }

            Item asBlockItem = block.asItem();
            if (asBlockItem != null && smeltsInto(level, asBlockItem, targetItem)) {
                best = new TargetMatch(null, pos.immutable(), dSq, "smelt from: " + block.getName().getString());
            }
        }

        List<Mob> mobs = level.getEntitiesOfClass(
                Mob.class,
                new AABB(dragon.blockPosition()).inflate(SEARCH_RADIUS),
                m -> m.isAlive() && !m.isSpectator() && !(m instanceof DragonBase) && m.distanceToSqr(dragon) <= maxDistSq
        );
        for (Mob mob : mobs) {
            double dSq = mob.distanceToSqr(dragon);
            if (best != null && dSq >= best.distSq()) continue;

            if (mobLootTableContainsItem(level, mob, targetItem)) {
                best = new TargetMatch(mob.getUUID(), null, dSq, "mob drop (" + targetItem.getDescription().getString() + "): " + mob.getDisplayName().getString());
            }
        }

        return best;
    }

    private static boolean smeltsInto(ServerLevel level, Item sourceItem, Item desiredResult) {
        Optional<RecipeHolder<SmeltingRecipe>> recipe = level.getRecipeManager()
                .getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(new ItemStack(sourceItem)), level);
        return recipe.isPresent() && recipe.get().value().getResultItem(level.registryAccess()).is(desiredResult);
    }

    private static boolean mobLootTableContainsItem(ServerLevel level, Mob mob, Item targetItem) {
        try {
            Method getLootTableMethod = LivingEntity.class.getDeclaredMethod("getLootTable");
            getLootTableMethod.setAccessible(true);
            Object tableObj = getLootTableMethod.invoke(mob);
            if (!(tableObj instanceof ResourceKey<?> keyObj)) {
                return false;
            }
            @SuppressWarnings("unchecked")
            ResourceKey<LootTable> lootTableKey = (ResourceKey<LootTable>) keyObj;
            LootTable lootTable = level.getServer().reloadableRegistries().getLootTable(lootTableKey);
            if (lootTable == LootTable.EMPTY) {
                return false;
            }

            LootParams params = new LootParams.Builder(level)
                    .withParameter(LootContextParams.THIS_ENTITY, mob)
                    .withParameter(LootContextParams.ORIGIN, mob.position())
                    .withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().mobAttack(mob))
                    .create(LootContextParamSets.ENTITY);

            for (int attempt = 0; attempt < 4; attempt++) {
                List<ItemStack> rolled = lootTable.getRandomItems(params);
                for (ItemStack stack : rolled) {
                    if (!stack.isEmpty() && stack.is(targetItem)) {
                        return true;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private static Vec3 resolveTrailDestination(ServerLevel level, ActiveTrail trail) {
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

    private static void spawnParticleTrail(DragonBase dragon, Player owner, ServerLevel level, Vec3 dest) {
        Vec3 nose = dragon.getEyePosition().add(0.0D, -0.10D, 0.0D);
        drawLineBetween(level, dragon, nose, dest);

        if (owner != null && owner.level() == level && owner.isAlive() && !owner.equals(dragon.getControllingPassenger())) {
            Vec3 playerOrigin = owner.position().add(0.0D, 1.05D, 0.0D);
            if (playerOrigin.distanceToSqr(dest) <= (SEARCH_RADIUS * SEARCH_RADIUS * 1.25D)) {
                drawLineBetween(level, dragon, playerOrigin, dest);
            }
        }

        level.sendParticles(ParticleTypes.GLOW, dest.x, dest.y, dest.z, 3, 0.2D, 0.2D, 0.2D, 0.01D);
    }

    private static void drawLineBetween(ServerLevel level, DragonBase dragon, Vec3 start, Vec3 dest) {
        Vec3 delta = dest.subtract(start);
        double dist = delta.length();
        if (dist < 0.25D) return;

        Vec3 dir = delta.scale(1.0D / dist);
        double closeness = 1.0D - Math.min(1.0D, Math.max(0.0D, dist / SEARCH_RADIUS));

        float r = (float) (0.35D + (1.00D - 0.35D) * closeness);
        float g = (float) (0.65D + (0.85D - 0.65D) * closeness);
        float b = (float) (0.95D + (0.15D - 0.95D) * closeness);
        DustParticleOptions dust = new DustParticleOptions(new Vector3f(r, g, b), 1.20f);

        int steps = Math.min(28, Math.max(5, (int) (dist * 1.35D)));
        for (int i = 1; i <= steps; i++) {
            double t = (double) i / (double) steps;
            double arc = Math.sin(t * Math.PI) * 0.30D;
            Vec3 p = start.add(dir.scale(dist * t)).add(0.0D, arc, 0.0D);
            level.sendParticles(dust, p.x, p.y, p.z, 1, 0.02D, 0.02D, 0.02D, 0.0D);
        }
    }

    private static boolean hasRattlestaffInOffhand(Player player) {
        return player != null && isRattlestaff(player.getOffhandItem());
    }

    private static boolean hasRattlestaffInMainhand(Player player) {
        return player != null && isRattlestaff(player.getMainHandItem());
    }

    private static boolean isRattlestaff(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        String clsName = stack.getItem().getClass().getName().toLowerCase(Locale.ROOT);
        if (clsName.contains("rattlestaff") || clsName.contains("rattle_staff")) return true;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id != null && (id.getPath().contains("rattlestaff") || id.getPath().contains("rattle_staff"));
    }

    private static boolean isDeadlynadderOrHybrid(DragonBase dragon, HybridData data) {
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