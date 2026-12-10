package com.dragonhybrids.util;

import com.dragonhybrids.DragonHybridsMod;
import com.dragonhybrids.config.ModConfig;
import com.dragonhybrids.data.DragonGeneticsData;
import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import com.dragonhybrids.network.HybridNetwork;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.List;
import java.util.Locale;

public final class ApexDragonHandler {
    public static final String NBT_IS_APEX = "DragonHybridsApex";
    public static final String NBT_APEX_ROLLED = "DragonHybridsApexRolled";
    public static final String NBT_PARENT_APEX = "DragonHybridsParentApex";

    private static final ResourceLocation APEX_HEALTH_MOD =
            ResourceLocation.fromNamespaceAndPath("dragonhybrids", "apex_titan_health");
    private static final ResourceLocation APEX_DAMAGE_MOD =
            ResourceLocation.fromNamespaceAndPath("dragonhybrids", "apex_titan_damage");
    private static final ResourceLocation APEX_ARMOR_MOD =
            ResourceLocation.fromNamespaceAndPath("dragonhybrids", "apex_titan_armor");
    private static final ResourceLocation APEX_TOUGHNESS_MOD =
            ResourceLocation.fromNamespaceAndPath("dragonhybrids", "apex_titan_toughness");
    private static final ResourceLocation APEX_SCALE_MOD =
            ResourceLocation.fromNamespaceAndPath("dragonhybrids", "apex_titan_scale");
    private static final ResourceLocation APEX_KNOCKBACK_MOD =
            ResourceLocation.fromNamespaceAndPath("dragonhybrids", "apex_titan_knockback");

    private ApexDragonHandler() {}

    public static boolean isApex(Entity entity) {
        if (!(entity instanceof DragonBase dragon)) {
            return false;
        }
        if (dragon.getPersistentData().getBoolean(NBT_IS_APEX)) {
            return true;
        }
        // Synced client-side check via HybridData activeVisualState bitflag (bit 4 = 0x10)
        HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
        return (data.activeVisualState() & 0x10) != 0;
    }

    public static void setApex(DragonBase dragon, boolean apex, boolean announceNearby) {
        if (dragon == null) return;
        CompoundTag tag = dragon.getPersistentData();
        tag.putBoolean(NBT_IS_APEX, apex);
        tag.putBoolean(NBT_APEX_ROLLED, true);

        HybridData current = dragon.getData(HybridAttachments.HYBRID_DATA);
        int baseVisual = current.activeVisualState() & 0x0F;
        int newVisual = apex ? (baseVisual | 0x10) : baseVisual;
        HybridData updated = current.withActiveVisualState(newVisual);
        dragon.setData(HybridAttachments.HYBRID_DATA, updated);

        if (apex) {
            promoteGeneticsToApex(dragon);
            applyApexAttributes(dragon, true);
            if (dragon.level() instanceof ServerLevel serverLevel) {
                HybridNetwork.syncToTracking(dragon, updated);
                if (announceNearby) {
                    serverLevel.playSound(null, dragon.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 1.15F, 1.15F);
                    serverLevel.sendParticles(ParticleTypes.END_ROD, dragon.getX(), dragon.getY() + dragon.getBbHeight() * 0.6D, dragon.getZ(), 36, 1.2D, 1.0D, 1.2D, 0.08D);
                    String speciesLabel = updated.isHybrid()
                            ? updated.hybridSpeciesName()
                            : HybridData.shortName(HybridHelper.getSpeciesKey(dragon));
                    Component alert = Component.literal("✦ An ")
                            .withStyle(ChatFormatting.GOLD)
                            .append(Component.literal("APEX " + speciesLabel).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
                            .append(Component.literal(" has awakened!").withStyle(ChatFormatting.GOLD));
                    for (ServerPlayer player : serverLevel.getEntitiesOfClass(ServerPlayer.class, dragon.getBoundingBox().inflate(48.0D))) {
                        player.displayClientMessage(alert, false);
                    }
                }
            }
        } else {
            removeApexAttributes(dragon);
            if (!dragon.level().isClientSide()) {
                HybridNetwork.syncToTracking(dragon, updated);
            }
        }
    }

    private static void promoteGeneticsToApex(DragonBase dragon) {
        DragonGeneticsData genes = HybridHelper.ensureGenetics(dragon);
        DragonGeneticsData boosted = new DragonGeneticsData(
                true,
                Math.max(1, genes.generation()),
                Math.max(92, genes.hpA()), Math.max(88, genes.hpB()),
                Math.max(92, genes.biteA()), Math.max(88, genes.biteB()),
                Math.max(92, genes.fireA()), Math.max(88, genes.fireB()),
                Math.max(90, genes.armorA()), Math.max(86, genes.armorB()),
                Math.max(90, genes.speedA()), Math.max(86, genes.speedB()),
                Math.max(90, genes.staminaA()), Math.max(86, genes.staminaB()),
                genes.recessiveSpecies(), genes.recessiveBreath(), genes.recessiveAbility(),
                genes.motherUuid(), genes.fatherUuid(),
                genes.motherName(), genes.fatherName(),
                genes.inbreedingCoeff()
        );
        dragon.setData(HybridAttachments.DRAGON_GENETICS, boosted);
        HybridHelper.applyGeneticAttributes(dragon);
    }

    public static void applyApexAttributes(DragonBase dragon, boolean healToFull) {
        if (dragon == null || !isApex(dragon)) return;

        applyPermanentMod(dragon.getAttribute(Attributes.MAX_HEALTH), APEX_HEALTH_MOD, ModConfig.APEX_HEALTH_BONUS.get(), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        applyPermanentMod(dragon.getAttribute(Attributes.ATTACK_DAMAGE), APEX_DAMAGE_MOD, ModConfig.APEX_DAMAGE_BONUS.get(), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        applyPermanentMod(dragon.getAttribute(Attributes.ARMOR), APEX_ARMOR_MOD, ModConfig.APEX_ARMOR_BONUS.get(), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        applyPermanentMod(dragon.getAttribute(Attributes.ARMOR_TOUGHNESS), APEX_TOUGHNESS_MOD, 6.0D, AttributeModifier.Operation.ADD_VALUE);
        applyPermanentMod(dragon.getAttribute(Attributes.KNOCKBACK_RESISTANCE), APEX_KNOCKBACK_MOD, 0.35D, AttributeModifier.Operation.ADD_VALUE);
        applyPermanentMod(dragon.getAttribute(Attributes.SCALE), APEX_SCALE_MOD, ModConfig.APEX_SCALE_BONUS.get(), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

        if (healToFull || dragon.getHealth() > dragon.getMaxHealth()) {
            dragon.setHealth(dragon.getMaxHealth());
        }
    }

    public static void removeApexAttributes(DragonBase dragon) {
        removeMod(dragon.getAttribute(Attributes.MAX_HEALTH), APEX_HEALTH_MOD);
        removeMod(dragon.getAttribute(Attributes.ATTACK_DAMAGE), APEX_DAMAGE_MOD);
        removeMod(dragon.getAttribute(Attributes.ARMOR), APEX_ARMOR_MOD);
        removeMod(dragon.getAttribute(Attributes.ARMOR_TOUGHNESS), APEX_TOUGHNESS_MOD);
        removeMod(dragon.getAttribute(Attributes.KNOCKBACK_RESISTANCE), APEX_KNOCKBACK_MOD);
        removeMod(dragon.getAttribute(Attributes.SCALE), APEX_SCALE_MOD);
    }

    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof DragonBase dragon)) {
            return;
        }
        if (!ModConfig.ENABLE_APEX_DRAGONS.get()) {
            return;
        }

        CompoundTag tag = dragon.getPersistentData();
        if (tag.getBoolean(NBT_IS_APEX)) {
            applyApexAttributes(dragon, false);
            HybridData current = dragon.getData(HybridAttachments.HYBRID_DATA);
            if ((current.activeVisualState() & 0x10) == 0) {
                HybridData updated = current.withActiveVisualState(current.activeVisualState() | 0x10);
                dragon.setData(HybridAttachments.HYBRID_DATA, updated);
                HybridNetwork.syncToTracking(dragon, updated);
            }
            return;
        }

        if (!tag.getBoolean(NBT_APEX_ROLLED)) {
            tag.putBoolean(NBT_APEX_ROLLED, true);
            // Roll wild Apex status on naturally spawned wild adult/sub-adult dragons
            if (!dragon.isTame() && !dragon.isBaby()) {
                double chance = ModConfig.WILD_APEX_SPAWN_CHANCE.get();
                if (dragon.level().isThundering() || dragon.level().isNight()) {
                    chance *= 1.35D;
                }
                if (dragon.getRandom().nextDouble() < chance) {
                    setApex(dragon, true, false);
                    DragonHybridsMod.LOGGER.info("Spawned Wild APEX {} at {}",
                            HybridData.shortName(HybridHelper.getSpeciesKey(dragon)), dragon.blockPosition());
                }
            }
        }
    }

    public static void rollApexOnHatch(DragonBase hatchling, CompoundTag eggPersistentData, RandomSource random) {
        if (!ModConfig.ENABLE_APEX_DRAGONS.get() || hatchling == null) {
            return;
        }
        CompoundTag tag = hatchling.getPersistentData();
        tag.putBoolean(NBT_APEX_ROLLED, true);

        if (tag.getBoolean(NBT_IS_APEX)) {
            setApex(hatchling, true, true);
            return;
        }

        DragonGeneticsData genes = HybridHelper.ensureGenetics(hatchling);
        HybridData hybrid = hatchling.getData(HybridAttachments.HYBRID_DATA);
        int gen = Math.max(genes.generation(), hybrid.generation());
        double overallScore = genes.overallScore() / 100.0D;

        double chance = ModConfig.HATCH_APEX_BASE_CHANCE.get();
        if (eggPersistentData != null && eggPersistentData.getBoolean(NBT_PARENT_APEX)) {
            chance = Math.max(chance, ModConfig.APEX_PARENT_INHERIT_CHANCE.get());
        }
        if (gen >= 2) {
            chance += Math.min(0.25D, (gen - 1) * 0.05D);
        }
        if (overallScore >= 0.85D) {
            chance += 0.15D;
        }

        if (random.nextDouble() < Math.min(0.85D, chance)) {
            setApex(hatchling, true, true);
        }
    }

    public static void tickServer(DragonBase dragon) {
        if (!isApex(dragon) || !(dragon.level() instanceof ServerLevel level)) {
            return;
        }

        if (dragon.tickCount % 40 == 0) {
            // Gentle Apex vitality regeneration
            if (dragon.getHealth() < dragon.getMaxHealth()) {
                dragon.heal(1.5F);
            }

            // Alpha Pack Rally Aura: buffs nearby tamed/allied dragons
            double radius = ModConfig.APEX_AURA_RADIUS.get();
            AABB box = dragon.getBoundingBox().inflate(radius);
            List<DragonBase> nearby = level.getEntitiesOfClass(DragonBase.class, box, d -> d != dragon && d.isAlive());
            for (DragonBase ally : nearby) {
                boolean sameSide = (dragon.isTame() && ally.isTame())
                        || (!dragon.isTame() && !ally.isTame() && ally.getType() == dragon.getType());
                if (sameSide) {
                    ally.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 60, 0, true, false));
                    ally.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 0, true, false));
                    ally.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 0, true, false));
                }
            }
        }
    }

    public static void tickClient(DragonBase dragon, Level level) {
        if (!isApex(dragon)) {
            return;
        }
        if (dragon.tickCount % 3 != 0) {
            return;
        }
        RandomSource rand = level.getRandom();
        double halfW = dragon.getBbWidth() * 0.55D;
        double height = dragon.getBbHeight();

        // Golden-prismatic crown & flank particles
        double px = dragon.getX() + (rand.nextDouble() * 2.0D - 1.0D) * halfW;
        double py = dragon.getY() + height * (0.55D + rand.nextDouble() * 0.45D);
        double pz = dragon.getZ() + (rand.nextDouble() * 2.0D - 1.0D) * halfW;
        level.addParticle(ParticleTypes.END_ROD, px, py, pz, 0.0D, 0.025D, 0.0D);

        if (rand.nextFloat() < 0.35F) {
            level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, px, dragon.getY() + height * 0.3D, pz, 0.0D, 0.02D, 0.0D);
        }
    }

    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity target = event.getEntity();
        if (!(target.level() instanceof ServerLevel level)) {
            return;
        }

        DamageSource source = event.getSource();
        DragonBase attackerDragon = resolveApexAttacker(source);
        if (attackerDragon == null || attackerDragon == target || target.getVehicle() == attackerDragon || attackerDragon.hasPassenger(target)) {
            return;
        }

        // 1. Apex Elemental Overcharge (+25% bonus damage + elemental proc)
        event.setAmount(event.getAmount() * 1.25F);

        if (level.random.nextFloat() < 0.35F) {
            HybridData data = attackerDragon.getData(HybridAttachments.HYBRID_DATA);
            String elementSpecies = data.isHybrid()
                    ? data.secondarySpecies()
                    : HybridHelper.getSpeciesKey(attackerDragon);
            String norm = HybridData.rawPath(elementSpecies).replace("_", "");

            switch (norm) {
                case "skrill", "nightfury" -> {
                    LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
                    if (bolt != null) {
                        bolt.moveTo(target.getX(), target.getY(), target.getZ());
                        bolt.setVisualOnly(true);
                        level.addFreshEntity(bolt);
                    }
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1), attackerDragon);
                }
                case "monstrousnightmare", "gronckle", "terribleterror", "whisperingdeath" -> {
                    target.igniteForSeconds(5.0F);
                    level.sendParticles(ParticleTypes.FLAME, target.getX(), target.getY() + target.getBbHeight() * 0.5D, target.getZ(), 10, 0.35D, 0.35D, 0.35D, 0.05D);
                }
                case "deadlynadder", "speedstinger", "hideouszippleback" -> {
                    target.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1), attackerDragon);
                    target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0), attackerDragon);
                }
                default -> {
                    Vec3 push = target.position().subtract(attackerDragon.position());
                    Vec3 dir = new Vec3(push.x, 0.0D, push.z).normalize();
                    target.push(dir.x * 0.85D, 0.35D, dir.z * 0.85D);
                    target.hurtMarked = true;
                }
            }
        }
    }

    public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        if (!(event.getEntity() instanceof DragonBase wildDragon)) {
            return;
        }
        // Wild non-Apex dragons bow to the dominance of an Apex Dragon and will not aggro its rider
        if (!wildDragon.isTame() && !isApex(wildDragon) && event.getNewAboutToBeSetTarget() instanceof Player player) {
            if (player.getVehicle() instanceof DragonBase mount && isApex(mount)) {
                event.setCanceled(true);
            }
        }
    }

    private static DragonBase resolveApexAttacker(DamageSource source) {
        Entity direct = source.getDirectEntity();
        if (direct instanceof DragonBase d && isApex(d)) return d;
        Entity owner = source.getEntity();
        if (owner instanceof DragonBase d && isApex(d)) return d;
        if (owner != null && owner.getVehicle() instanceof DragonBase mount && isApex(mount)) return mount;
        return null;
    }

    private static void applyPermanentMod(AttributeInstance inst, ResourceLocation id, double amount, AttributeModifier.Operation op) {
        if (inst == null) return;
        inst.removeModifier(id);
        inst.addPermanentModifier(new AttributeModifier(id, amount, op));
    }

    private static void removeMod(AttributeInstance inst, ResourceLocation id) {
        if (inst != null) {
            inst.removeModifier(id);
        }
    }
}