package com.dragonhybrids.util;

import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ZipplebackUtilityHandler {
    private static final int MANUAL_TOGGLE_COOLDOWN_TICKS = 20;

    // Radius range: starts at 5 blocks, scales up to 20 blocks
    private static final int MIN_RADIUS = 5;
    private static final int MAX_RADIUS = 20;
    private static final int MAX_GROWN_PER_STEP = 6;

    // Pulse timing: bonemeal for PULSE_ACTIVE_TICKS (applying steps every BONEMEAL_STEP_INTERVAL),
    // then wait/pause for PULSE_WAIT_TICKS before the next pulse
    private static final int PULSE_ACTIVE_TICKS = 1;        // 2.0s active bonemeal window per pulse
    private static final int BONEMEAL_STEP_INTERVAL = 400;   // bonemeal step every 0.5s during active window
    private static final int PULSE_WAIT_TICKS = 400;         // 5.0s wait time between pulses

    private static final class PulseSession {
        boolean active;
        int phaseTicks;       // ticks elapsed in current active/wait sub-phase
        boolean inWaitPhase;  // false = active bonemeal window, true = waiting between pulses
        int radius;
        UUID ownerUuid;
    }

    private static final Map<UUID, Long> LAST_TOGGLE = new ConcurrentHashMap<>();
    private static final Map<UUID, PulseSession> SESSIONS = new ConcurrentHashMap<>();

    private ZipplebackUtilityHandler() {}

    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof Entity target)) return;
        InteractionResult result = handleInteract(target, event.getEntity(), event.getHand());
        if (result != null) {
            event.setCanceled(true);
            event.setCancellationResult(result);
        }
    }

    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof DragonBase dragon) {
            UUID id = dragon.getUUID();
            LAST_TOGGLE.remove(id);
            SESSIONS.remove(id);
        }
    }

    public static void tickServer(DragonBase dragon, HybridData data) {
        if (dragon.level().isClientSide() || !(dragon.level() instanceof ServerLevel level)) {
            return;
        }

        UUID dragonId = dragon.getUUID();
        PulseSession session = SESSIONS.get(dragonId);
        if (session == null || !session.active) {
            return;
        }

        if (!dragon.isAlive() || !dragon.isTame() || !isZipplebackOrHybrid(dragon, data)) {
            SESSIONS.remove(dragonId);
            return;
        }

        // Refresh radius dynamically if bond changes
        double bondStrength = resolveBondStrength(dragon, data);
        session.radius = computeRadius(bondStrength);

        session.phaseTicks++;

        if (!session.inWaitPhase) {
            // Active bonemeal pulse window
            if (session.phaseTicks == 1 || session.phaseTicks % BONEMEAL_STEP_INTERVAL == 0) {
                int grown = releaseRadiusMist(dragon, level, session.radius);
                level.playSound(null, dragon.blockPosition(), SoundEvents.BONE_MEAL_USE, SoundSource.BLOCKS, 0.85f, 1.05f);
                if (grown > 0 && dragon.getOwner() instanceof ServerPlayer sp && sp.level() == level) {
                    sp.displayClientMessage(
                            Component.literal(dragon.getDisplayName().getString() + " pulse (" + session.radius + "m): +" + grown + " grown")
                                    .withStyle(ChatFormatting.GREEN),
                            true
                    );
                }
            }

            if (session.phaseTicks >= PULSE_ACTIVE_TICKS) {
                session.inWaitPhase = true;
                session.phaseTicks = 0;
            }
        } else {
            // Waiting period between pulses
            if (session.phaseTicks >= PULSE_WAIT_TICKS) {
                session.inWaitPhase = false;
                session.phaseTicks = 0;
            }
        }
    }

    public static InteractionResult handleInteract(Entity target, Player player, InteractionHand hand) {
        if (!isRattlestaffAbilityTrigger(player, hand)) return null;
        if (!(target instanceof DragonBase dragon)) return null;
        if (!isRattlestaffAbilityTrigger(player, hand)) return null;
        if (!dragon.isTame() || !player.getUUID().equals(dragon.getOwnerUUID())) return null;

        HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
        if (!isZipplebackOrHybrid(dragon, data)) return null;

        // Must be ordered to sit, player sneaking, main hand empty, and Rattle-Staff in off-hand
        if (!dragon.isOrderedToSit()) return null;
        if (!player.isShiftKeyDown()) return null;
        if (!player.getMainHandItem().isEmpty()) return null;
        if (!hasRattlestaffInOffhand(player)) return null;

        if (player.level().isClientSide() || !(player.level() instanceof ServerLevel level)) {
            return InteractionResult.SUCCESS;
        }

        long now = level.getGameTime();
        Long prev = LAST_TOGGLE.get(dragon.getUUID());
        if (prev != null && (now - prev) < MANUAL_TOGGLE_COOLDOWN_TICKS) {
            return InteractionResult.CONSUME;
        }
        LAST_TOGGLE.put(dragon.getUUID(), now);

        UUID dragonId = dragon.getUUID();
        PulseSession existing = SESSIONS.get(dragonId);

        if (existing != null && existing.active) {
            SESSIONS.remove(dragonId);
            level.playSound(null, dragon.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.NEUTRAL, 0.6f, 0.8f);
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(
                        Component.literal(dragon.getDisplayName().getString() + " auto-mist pulses: OFF")
                                .withStyle(ChatFormatting.YELLOW),
                        true
                );
            }
            return InteractionResult.SUCCESS;
        }

        double bondStrength = resolveBondStrength(dragon, data);
        int radius = computeRadius(bondStrength);

        PulseSession session = new PulseSession();
        session.active = true;
        session.inWaitPhase = false;
        session.phaseTicks = 0;
        session.radius = radius;
        session.ownerUuid = player.getUUID();
        SESSIONS.put(dragonId, session);

        // Fire first pulse immediately and enter the pulse -> wait cycle
        int grownNow = releaseRadiusMist(dragon, level, radius);
        level.playSound(null, dragon.blockPosition(), SoundEvents.DRAGON_FIREBALL_EXPLODE, SoundSource.NEUTRAL, 0.55f, 1.35f);
        level.playSound(null, dragon.blockPosition(), SoundEvents.BONE_MEAL_USE, SoundSource.BLOCKS, 0.95f, 1.0f);

        if (player instanceof ServerPlayer sp) {
            int waitSeconds = PULSE_WAIT_TICKS / 20;
            sp.displayClientMessage(
                    Component.literal(dragon.getDisplayName().getString() + " auto-mist ON (radius " + radius + "m, " + grownNow + " grown, " + waitSeconds + "s wait)")
                            .withStyle(ChatFormatting.GREEN),
                    true
            );
        }
        return InteractionResult.SUCCESS;
    }

    private static int computeRadius(double bondStrength) {
        double clamped = Math.max(0.0D, Math.min(1.0D, bondStrength));
        return MIN_RADIUS + (int) Math.round((MAX_RADIUS - MIN_RADIUS) * clamped);
    }

    private static int releaseRadiusMist(DragonBase dragon, ServerLevel level, int radius) {
        Vec3 centerVec = dragon.position().add(0.0D, 0.4D, 0.0D);
        double maxDistSq = (double) radius * (double) radius;
        int grown = 0;

        int ringParticles = Math.min(96, 36 + radius * 3);
        for (int i = 0; i < ringParticles; i++) {
            double angle = (Math.PI * 2.0D * i) / ringParticles;
            double r = radius * (0.45D + 0.55D * dragon.getRandom().nextDouble());
            double px = dragon.getX() + Math.cos(angle) * r;
            double pz = dragon.getZ() + Math.sin(angle) * r;
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, px, dragon.getY() + 0.5D, pz, 1, 0.15D, 0.25D, 0.15D, 0.01D);
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, px, dragon.getY() + 0.3D, pz, 1, 0.12D, 0.15D, 0.12D, 0.01D);
        }

        BlockPos origin = dragon.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(
                origin.offset(-radius, -2, -radius),
                origin.offset(radius, 3, radius)
        )) {
            if (pos.distToCenterSqr(centerVec) > maxDistSq) continue;

            BlockState state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof BonemealableBlock bonemealable)) continue;
            if (!bonemealable.isValidBonemealTarget(level, pos, state)) continue;

            if (bonemealable.isBonemealSuccess(level, level.random, pos, state)) {
                bonemealable.performBonemeal(level, level.random, pos, state);
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5D, pos.getY() + 0.6D, pos.getZ() + 0.5D, 3, 0.2D, 0.2D, 0.2D, 0.02D);
                grown++;
            }
        }
        return grown;
    }

    private static double resolveBondStrength(DragonBase dragon, HybridData data) {
        for (Object target : new Object[]{data, dragon}) {
            if (target == null) continue;
            for (String methodName : new String[]{"bond", "bondLevel", "bondProgress", "getBond", "getBondLevel", "getTrust", "trust", "affection", "getAffection"}) {
                try {
                    Method m = target.getClass().getMethod(methodName);
                    Object val = m.invoke(target);
                    double normalized = normalizeBondValue(val);
                    if (normalized >= 0.0D) return normalized;
                } catch (Exception ignored) {
                }
            }
            for (String fieldName : new String[]{"bond", "bondLevel", "bondProgress", "trust", "affection"}) {
                try {
                    Field f = target.getClass().getDeclaredField(fieldName);
                    f.setAccessible(true);
                    Object val = f.get(target);
                    double normalized = normalizeBondValue(val);
                    if (normalized >= 0.0D) return normalized;
                } catch (Exception ignored) {
                }
            }
        }
        return 0.0D;
    }

    private static double normalizeBondValue(Object val) {
        if (val instanceof Number n) {
            double d = n.doubleValue();
            if (d <= 0.0D) return 0.0D;
            if (d <= 1.0D) return d;
            if (d <= 100.0D) return d / 100.0D;
            return Math.min(1.0D, d / 1000.0D);
        }
        return -1.0D;
    }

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

    private static boolean isZipplebackOrHybrid(DragonBase dragon, HybridData data) {
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(dragon.getType());
        if (id != null && id.getPath().toLowerCase(Locale.ROOT).contains("zippleback")) {
            return true;
        }
        if (data != null && data.isHybrid()) {
            return containsZippleback(data.motherSpecies())
                    || containsZippleback(data.fatherSpecies())
                    || containsZippleback(data.abilitySpecies())
                    || containsZippleback(data.breathSpecies());
        }
        return false;
    }

    private static boolean containsZippleback(String species) {
        return species != null && species.toLowerCase(Locale.ROOT).contains("zippleback");
    }
}