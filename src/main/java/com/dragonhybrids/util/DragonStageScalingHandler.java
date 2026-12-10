package com.dragonhybrids.util;

import com.dragonhybrids.config.ModConfig;
import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import net.magister.bookofdragons.entity.ability.GasIgniteAbility;
import net.magister.bookofdragons.entity.ability.LightningShieldAbility;
import net.magister.bookofdragons.entity.ability.LightningStrikeAbility;
import net.magister.bookofdragons.entity.ability.SelfImmolationAbility;
import net.magister.bookofdragons.entity.ability.SpikeBarrageAbility;
import net.magister.bookofdragons.entity.ability.StingAbility;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.magister.bookofdragons.entity.custom.dragon.HobgobblerEntity;
import net.magister.bookofdragons.entity.custom.dragon.SpeedStingerEntity;
import net.magister.bookofdragons.entity.custom.dragon.TerribleTerrorEntity;
import net.magister.liberanimalium.chassis.FaunaBase;
import net.magister.liberanimalium.chassis.ability.FaunaAbility;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.lang.reflect.Method;
import java.util.List;

public final class DragonStageScalingHandler {

    private static final String NBT_STAGE = "DragonHybridsStage";
    private static final String NBT_GROWTH_XP = "DragonHybridsGrowthXp";
    private static final String NBT_INITIALIZED = "DragonHybridsStageInit";

    private static final ResourceLocation MOD_MAX_HEALTH = ResourceLocation.fromNamespaceAndPath("dragonhybrids", "stage_max_health");
    private static final ResourceLocation MOD_ATTACK_DAMAGE = ResourceLocation.fromNamespaceAndPath("dragonhybrids", "stage_attack_damage");
    private static final ResourceLocation MOD_ARMOR = ResourceLocation.fromNamespaceAndPath("dragonhybrids", "stage_armor");
    private static final ResourceLocation MOD_TOUGHNESS = ResourceLocation.fromNamespaceAndPath("dragonhybrids", "stage_toughness");
    private static final ResourceLocation MOD_KNOCKBACK_RES = ResourceLocation.fromNamespaceAndPath("dragonhybrids", "stage_knockback_resistance");
    private static final ResourceLocation MOD_SCALE = ResourceLocation.fromNamespaceAndPath("dragonhybrids", "stage_scale");
    private static final ResourceLocation MOD_FOLLOW_RANGE = ResourceLocation.fromNamespaceAndPath("dragonhybrids", "stage_follow_range");

    private static final int MAX_GROWTH_XP = 72000;

    private DragonStageScalingHandler() {}

    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof DragonBase dragon) {
            initializeStageOnSpawn(dragon);
        }
    }

    public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        float scaled = scaleDragonOutgoingDamage(event.getSource(), event.getEntity(), event.getAmount());
        if (scaled != event.getAmount()) {
            event.setAmount(scaled);
        }
    }

    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!event.getLevel().isClientSide() && event.getTarget() instanceof DragonBase dragon) {
            if (dragon.isFood(event.getItemStack())) {
                int xpGain = dragon.isFavoriteFood(event.getItemStack()) ? 900 : 350;
                addGrowthXp(dragon, xpGain);
            }
        }
    }

    public static void initializeStageOnSpawn(DragonBase dragon) {
        if (!ModConfig.ENABLE_STAGE_SCALING.get() || dragon.level().isClientSide()) {
            return;
        }
        CompoundTag tag = dragon.getPersistentData();
        if (!tag.getBoolean(NBT_INITIALIZED)) {
            int initialStage;
            int initialXp;
            if (dragon.isBaby()) {
                initialStage = 1;
                initialXp = 0;
            } else if (dragon.isTame()) {
                initialStage = 3;
                initialXp = (int) (MAX_GROWTH_XP * 0.50D);
            } else {
                RandomSource rand = dragon.getRandom();
                float roll = rand.nextFloat();
                if (roll < 0.30F) {
                    initialStage = 2;
                    initialXp = (int) (MAX_GROWTH_XP * 0.25D);
                } else if (roll < 0.65F) {
                    initialStage = 3;
                    initialXp = (int) (MAX_GROWTH_XP * 0.50D);
                } else if (roll < 0.88F) {
                    initialStage = 4;
                    initialXp = (int) (MAX_GROWTH_XP * 0.78D);
                } else {
                    initialStage = 5;
                    initialXp = MAX_GROWTH_XP;
                }
            }
            tag.putInt(NBT_STAGE, initialStage);
            tag.putInt(NBT_GROWTH_XP, initialXp);
            tag.putBoolean(NBT_INITIALIZED, true);
        }
        applyStageAttributes(dragon, true);
        syncStageToClients(dragon);
    }

    public static void tickStageScaling(DragonBase dragon) {
        if (!ModConfig.ENABLE_STAGE_SCALING.get() || dragon.level().isClientSide()) {
            return;
        }
        CompoundTag tag = dragon.getPersistentData();
        if (!tag.getBoolean(NBT_INITIALIZED)) {
            initializeStageOnSpawn(dragon);
            return;
        }

        if (dragon.tickCount % 20 == 0) {
            int currentXp = tag.getInt(NBT_GROWTH_XP);
            int gain = dragon.isTame() ? 18 : 6;
            if (dragon.getControllingPassenger() != null) gain += 12;
            if (dragon.engagedTarget() != null) gain += 15;

            int bondLevel = resolveDragonBondLevel(dragon);
            int bondFloorXp = (int) (MAX_GROWTH_XP * Mth.clamp(bondLevel / 1000.0D, 0.0D, 1.0D));
            int nextXp = Mth.clamp(Math.max(currentXp + gain, bondFloorXp), 0, MAX_GROWTH_XP);

            int oldStage = getStage(dragon);
            tag.putInt(NBT_GROWTH_XP, nextXp);
            int newStage = computeStageFromXp(dragon, nextXp);

            if (newStage != oldStage) {
                tag.putInt(NBT_STAGE, newStage);
                applyStageAttributes(dragon, true);
        syncStageToClients(dragon);
            } else if (dragon.tickCount % 100 == 0) {
                applyStageAttributes(dragon, false);
                syncStageToClients(dragon);
            }
            applyStagePassiveRegen(dragon, newStage);
        }

        int stage = getStage(dragon);
        if (stage > 1) {
            scaleCooldownsAndBreathFuel(dragon, stage);
            tickScaledSecondaryAbility(dragon, stage);
        }
    }

    public static void addGrowthXp(DragonBase dragon, int amount) {
        if (!ModConfig.ENABLE_STAGE_SCALING.get() || dragon.level().isClientSide()) {
            return;
        }
        CompoundTag tag = dragon.getPersistentData();
        int nextXp = Mth.clamp(tag.getInt(NBT_GROWTH_XP) + amount, 0, MAX_GROWTH_XP);
        int oldStage = getStage(dragon);
        tag.putInt(NBT_GROWTH_XP, nextXp);
        int newStage = computeStageFromXp(dragon, nextXp);
        if (newStage != oldStage) {
            tag.putInt(NBT_STAGE, newStage);
            applyStageAttributes(dragon, true);
        syncStageToClients(dragon);
        }
    }

    public static int getStage(DragonBase dragon) {
        CompoundTag tag = dragon.getPersistentData();
        if (!tag.contains(NBT_STAGE)) {
            return dragon.isBaby() ? 1 : 3;
        }
        return Mth.clamp(tag.getInt(NBT_STAGE), 1, 5);
    }

    public static void setStage(DragonBase dragon, int stage) {
        int clamped = Mth.clamp(stage, 1, 5);
        int xpForStage = switch (clamped) {
            case 1 -> 0;
            case 2 -> (int) (MAX_GROWTH_XP * 0.25D);
            case 3 -> (int) (MAX_GROWTH_XP * 0.50D);
            case 4 -> (int) (MAX_GROWTH_XP * 0.75D);
            default -> MAX_GROWTH_XP;
        };
        CompoundTag tag = dragon.getPersistentData();
        tag.putBoolean(NBT_INITIALIZED, true);
        tag.putInt(NBT_STAGE, clamped);
        tag.putInt(NBT_GROWTH_XP, xpForStage);
        applyStageAttributes(dragon, true);
        syncStageToClients(dragon);
    }

    public static double getAbilityDamageMultiplier(DragonBase dragon) {
        if (!ModConfig.ENABLE_STAGE_SCALING.get()) {
            return 1.0D;
        }
        int stage = getStage(dragon);
        double minMult = ModConfig.STAGE_1_ABILITY_MULT.get();
        double maxMult = ModConfig.STAGE_5_ABILITY_MULT.get();
        double t = (stage - 1) / 4.0D;
        double mult = Mth.lerp(Math.pow(t, 1.35D), minMult, maxMult);
        if (isSmallCompanionSpecies(dragon) && !ModConfig.SCALE_SMALL_COMPANION_DRAGONS.get()) {
            mult = 1.0D + (mult - 1.0D) * 0.55D;
        }
        return mult;
    }

    public static double getAbilityRadiusMultiplier(DragonBase dragon) {
        return 1.0D + (getStage(dragon) - 1) * 0.225D;
    }

    public static float scaleDragonOutgoingDamage(DamageSource source, LivingEntity target, float baseAmount) {
        if (!ModConfig.ENABLE_STAGE_SCALING.get() || baseAmount <= 0.0F || source == null) {
            return baseAmount;
        }
        DragonBase attackerDragon = resolveAttackerDragon(source);
        if (attackerDragon == null || target == attackerDragon) {
            return baseAmount;
        }
        int stage = getStage(attackerDragon);
        double mult = getAbilityDamageMultiplier(attackerDragon);
        boolean isProjectileOrAbility = source.getDirectEntity() instanceof Projectile
                || source.getDirectEntity() != attackerDragon;

        float scaled = isProjectileOrAbility
                ? (float) (baseAmount * mult)
                : (float) (baseAmount * (1.0D + (stage - 1) * 0.20D));

        if (stage >= 4 && isProjectileOrAbility && target != null) {
            scaled += (stage == 5 ? 6.0F : 3.0F);
        }
        return scaled;
    }

    public static int getGrowthXp(DragonBase dragon) {
        return dragon.getPersistentData().getInt(NBT_GROWTH_XP);
    }

    public static void syncStageToClients(DragonBase dragon) {
        if (!dragon.level().isClientSide()) {
            try {
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntity(
                        dragon,
                        new com.dragonhybrids.network.DragonStageSyncPayload(dragon.getId(), getStage(dragon), getGrowthXp(dragon))
                );
            } catch (Throwable ignored) {}
        }
    }
    public static void applyStageAttributes(DragonBase dragon, boolean healToFull) {
        int stage = getStage(dragon);
        double targetMaxHp = getTargetMaxHpForStage(dragon, stage);

        AttributeInstance maxHealthAttr = dragon.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealthAttr != null) {
            double deltaHp = targetMaxHp - maxHealthAttr.getBaseValue();
            applyTransientModifier(maxHealthAttr, MOD_MAX_HEALTH, deltaHp, AttributeModifier.Operation.ADD_VALUE);
            if (healToFull || dragon.getHealth() > dragon.getMaxHealth()) {
                dragon.setHealth(dragon.getMaxHealth());
            }
        }

        AttributeInstance attackAttr = dragon.getAttribute(Attributes.ATTACK_DAMAGE);
        if (attackAttr != null) {
            applyTransientModifier(attackAttr, MOD_ATTACK_DAMAGE, (stage - 1) * 0.65D, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        }

        double t = (stage - 1) / 4.0D;
        double armorBonus = ModConfig.STAGE_5_ARMOR_BONUS.get() * Math.pow(t, 1.25D);
        double toughnessBonus = ModConfig.STAGE_5_TOUGHNESS_BONUS.get() * Math.pow(t, 1.25D);

        AttributeInstance armorAttr = dragon.getAttribute(Attributes.ARMOR);
        if (armorAttr != null) {
            applyTransientModifier(armorAttr, MOD_ARMOR, armorBonus, AttributeModifier.Operation.ADD_VALUE);
        }

        AttributeInstance toughnessAttr = dragon.getAttribute(Attributes.ARMOR_TOUGHNESS);
        if (toughnessAttr != null) {
            applyTransientModifier(toughnessAttr, MOD_TOUGHNESS, toughnessBonus, AttributeModifier.Operation.ADD_VALUE);
        }

        AttributeInstance kbAttr = dragon.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kbAttr != null) {
            applyTransientModifier(kbAttr, MOD_KNOCKBACK_RES, t * 0.85D, AttributeModifier.Operation.ADD_VALUE);
        }

        AttributeInstance followAttr = dragon.getAttribute(Attributes.FOLLOW_RANGE);
        if (followAttr != null) {
            applyTransientModifier(followAttr, MOD_FOLLOW_RANGE, (stage - 1) * 8.0D, AttributeModifier.Operation.ADD_VALUE);
        }

        AttributeInstance scaleAttr = dragon.getAttribute(Attributes.SCALE);
        if (scaleAttr != null) {
            double stageScale = Mth.lerp(t, 0.65D, ModConfig.STAGE_5_SCALE_MULT.get());
            HybridData hybridData = dragon.getData(HybridAttachments.HYBRID_DATA);
            if (hybridData.isHybrid()) {
                stageScale *= hybridData.scaleMultiplier();
            }
            if (isSmallCompanionSpecies(dragon) && !ModConfig.SCALE_SMALL_COMPANION_DRAGONS.get()) {
                stageScale = Mth.lerp(t, 0.75D, 1.15D);
            }
            applyTransientModifier(scaleAttr, MOD_SCALE, stageScale - 1.0D, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        }
    }

    private static double getTargetMaxHpForStage(DragonBase dragon, int stage) {
        double hp = switch (stage) {
            case 1 -> ModConfig.STAGE_1_MAX_HP.get();
            case 2 -> ModConfig.STAGE_2_MAX_HP.get();
            case 3 -> ModConfig.STAGE_3_MAX_HP.get();
            case 4 -> ModConfig.STAGE_4_MAX_HP.get();
            default -> ModConfig.STAGE_5_MAX_HP.get();
        };
        if (isSmallCompanionSpecies(dragon) && !ModConfig.SCALE_SMALL_COMPANION_DRAGONS.get()) {
            hp = 20.0D + (hp - 20.0D) * 0.50D;
        }
        return hp;
    }

    private static void scaleCooldownsAndBreathFuel(DragonBase dragon, int stage) {
        double t = (stage - 1) / 4.0D;
        double reduction = ModConfig.STAGE_5_COOLDOWN_REDUCTION.get() * t;

        int abilityCd = dragon.getAbilityCooldownTicks();
        if (abilityCd > 2 && reduction > 0.0D) {
            int interval = Math.max(2, (int) Math.round(1.0D / reduction));
            if (dragon.tickCount % interval == 0) {
                dragon.setAbilityCooldownTicks(Math.max(0, abilityCd - 1));
            }
        }

        int breathCd = dragon.getEntityData().get(FaunaBase.BREATH_COOLDOWN);
        if (breathCd > 2 && reduction > 0.0D) {
            int interval = Math.max(2, (int) Math.round(1.0D / reduction));
            if (dragon.tickCount % interval == 0) {
                dragon.getEntityData().set(FaunaBase.BREATH_COOLDOWN, Math.max(0, breathCd - 1));
            }
        }

        if (dragon.tickCount % 5 == 0 && !dragon.getEntityData().get(FaunaBase.BREATH_IS_BREATHING)) {
            int fuel = dragon.getEntityData().get(FaunaBase.BREATH_CURRENT_FUEL);
            int bonusFuel = stage - 1;
            if (fuel > 0 && bonusFuel > 0) {
                dragon.getEntityData().set(FaunaBase.BREATH_CURRENT_FUEL, fuel + bonusFuel);
            }
        }
    }

    private static void tickScaledSecondaryAbility(DragonBase dragon, int stage) {
        FaunaAbility ability = dragon.getSecondaryAbility();
        if (ability == null || !ability.isActive() || !(dragon.level() instanceof ServerLevel level)) {
            return;
        }
        double damageMult = getAbilityDamageMultiplier(dragon);
        double radiusMult = getAbilityRadiusMultiplier(dragon);

        if (dragon.tickCount % 10 == 0 && (ability instanceof SelfImmolationAbility || ability instanceof LightningShieldAbility)) {
            double radius = (3.5D + stage * 0.85D) * radiusMult;
            AABB box = dragon.getBoundingBox().inflate(radius, 2.5D, radius);
            List<LivingEntity> nearby = level.getEntitiesOfClass(
                    LivingEntity.class, box, e -> e != dragon && e.isAlive() && isValidAbilityTarget(dragon, e)
            );
            float auraDamage = (float) ((1.5D + stage * 0.75D) * (damageMult * 0.45D));
            for (LivingEntity target : nearby) {
                if (ability instanceof SelfImmolationAbility) {
                    target.igniteForSeconds(3 + stage);
                    target.hurt(dragon.damageSources().inFire(), auraDamage);
                } else {
                    target.hurt(dragon.damageSources().lightningBolt(), auraDamage);
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, Math.min(2, stage - 2)));
                }
            }
            if (stage >= 4) {
                level.sendParticles(
                        ability instanceof SelfImmolationAbility ? ParticleTypes.FLAME : ParticleTypes.ELECTRIC_SPARK,
                        dragon.getX(), dragon.getY() + dragon.getBbHeight() * 0.5D, dragon.getZ(),
                        8 + stage * 2, radius * 0.45D, 0.6D, radius * 0.45D, 0.04D
                );
            }
        }

        if (ability instanceof SpikeBarrageAbility || ability instanceof StingAbility) {
            if (dragon.tickCount % 20 == 0 && dragon.engagedTarget() instanceof LivingEntity target && target.isAlive()) {
                if (dragon.distanceToSqr(target) <= (16.0D * radiusMult) * (16.0D * radiusMult)) {
                    target.addEffect(new MobEffectInstance(MobEffects.POISON, 60 + stage * 30, Math.min(3, stage - 1)));
                }
            }
        } else if (ability instanceof LightningStrikeAbility || ability instanceof GasIgniteAbility) {
            if (stage >= 4 && dragon.tickCount % 15 == 0) {
                double blastRadius = 4.0D * radiusMult;
                AABB box = dragon.getBoundingBox().inflate(blastRadius);
                for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box, e -> e != dragon && e.isAlive() && isValidAbilityTarget(dragon, e))) {
                    target.hurt(dragon.damageSources().mobAttack(dragon), (float) (2.0D * damageMult));
                }
            }
        }
    }

    private static void applyStagePassiveRegen(DragonBase dragon, int stage) {
        if (!dragon.isAlive() || dragon.getHealth() >= dragon.getMaxHealth()) return;
        double t = (stage - 1) / 4.0D;
        float regen = (float) (ModConfig.STAGE_5_REGEN_PER_SECOND.get() * Math.pow(t, 1.3D));
        if (regen > 0.05F) dragon.heal(regen);
    }

    private static int computeStageFromXp(DragonBase dragon, int xp) {
        if (dragon.isBaby() && xp < MAX_GROWTH_XP * 0.15D) return 1;
        double ratio = Mth.clamp((double) xp / (double) MAX_GROWTH_XP, 0.0D, 1.0D);
        if (ratio < 0.20D) return 1;
        if (ratio < 0.45D) return 2;
        if (ratio < 0.70D) return 3;
        if (ratio < 0.92D) return 4;
        return 5;
    }

    private static int resolveDragonBondLevel(DragonBase dragon) {
        if (!dragon.isTame() || !(dragon.level() instanceof ServerLevel serverLevel)) return 0;
        try {
            Class<?> bondDataCls = Class.forName("net.dragonbond.data.DragonBondData");
            Method getMethod = bondDataCls.getMethod("get", net.minecraft.server.MinecraftServer.class);
            Object data = getMethod.invoke(null, serverLevel.getServer());
            Method bondMethod = bondDataCls.getMethod("bond", java.util.UUID.class);
            Object bond = bondMethod.invoke(data, dragon.getUUID());
            if (bond != null) return bond.getClass().getField("level").getInt(bond);
        } catch (Throwable ignored) {}
        return 0;
    }

    private static DragonBase resolveAttackerDragon(DamageSource source) {
        Entity direct = source.getDirectEntity();
        if (direct instanceof DragonBase dragon) return dragon;
        Entity causing = source.getEntity();
        if (causing instanceof DragonBase dragon) return dragon;
        if (direct instanceof Projectile proj && proj.getOwner() instanceof DragonBase dragon) return dragon;
        return null;
    }

    private static boolean isValidAbilityTarget(DragonBase dragon, LivingEntity target) {
        if (dragon.isTame()) {
            if (target == dragon.getOwner()) return false;
            if (target instanceof DragonBase otherDragon && otherDragon.isTame()
                    && dragon.getOwnerUUID() != null && dragon.getOwnerUUID().equals(otherDragon.getOwnerUUID())) {
                return false;
            }
            return target instanceof Enemy || target == dragon.engagedTarget();
        }
        return target == dragon.engagedTarget();
    }

    private static boolean isSmallCompanionSpecies(DragonBase dragon) {
        return dragon instanceof TerribleTerrorEntity
                || dragon instanceof HobgobblerEntity
                || dragon instanceof SpeedStingerEntity;
    }

    private static void applyTransientModifier(AttributeInstance attr, ResourceLocation id, double amount, AttributeModifier.Operation op) {
        AttributeModifier existing = attr.getModifier(id);
        if (existing != null) {
            if (Math.abs(existing.amount() - amount) < 1.0E-4D && existing.operation() == op) return;
            attr.removeModifier(id);
        }
        if (Math.abs(amount) > 1.0E-4D) {
            attr.addTransientModifier(new AttributeModifier(id, amount, op));
        }
    }
}