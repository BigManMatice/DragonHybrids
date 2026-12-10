package com.dragonhybrids.util;

import com.dragonhybrids.config.ModConfig;
import com.dragonhybrids.data.DragonArmorData;
import com.dragonhybrids.data.DragonGeneticsData;
import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import com.dragonhybrids.data.HybridNameRegistry;
import com.dragonhybrids.network.HybridNetwork;
import com.dragonhybrids.network.OpenDragonGeneticsScreenPayload;
import net.dragonbond.data.DragonBondData;
import net.dragonbond.gender.Gender;
import net.dragonbond.gender.Genders;
import net.magister.bookofdragons.entity.ability.GasIgniteAbility;
import net.magister.bookofdragons.entity.ability.LightningShieldAbility;
import net.magister.bookofdragons.entity.ability.LightningStrikeAbility;
import net.magister.bookofdragons.entity.ability.SelfImmolationAbility;
import net.magister.bookofdragons.entity.ability.SpikeBarrageAbility;
import net.magister.bookofdragons.entity.ability.StingAbility;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.magister.bookofdragons.entity.custom.dragon.DeadlynadderEntity;
import net.magister.bookofdragons.entity.custom.dragon.MonstrousnightmareEntity;
import net.magister.liberanimalium.chassis.ability.FaunaAbility;
import net.magister.liberanimalium.chassis.component.ranged.OmniAttackHandler;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.awt.Color;
import java.util.List;
import java.util.Map;

public final class HybridHelper {
    public static final String NBT_HYBRID_ROOT = "DragonHybridsData";
    public static final String NBT_GENETICS_ROOT = "DragonHybridsGenetics";
    public static final String NBT_MOTHER_SPECIES = "MotherSpecies";
    public static final String NBT_FATHER_SPECIES = "FatherSpecies";
    public static final String NBT_RESOLVED_SPECIES = "ResolvedSpecies";
    public static final String NBT_GENERATION = "Generation";

    private static final ResourceLocation HYBRID_HEALTH_MOD =
            ResourceLocation.fromNamespaceAndPath("dragonhybrids", "hybrid_vigor_health");
    private static final ResourceLocation HYBRID_DAMAGE_MOD =
            ResourceLocation.fromNamespaceAndPath("dragonhybrids", "hybrid_vigor_damage");
    private static final ResourceLocation HYBRID_ARMOR_MOD =
            ResourceLocation.fromNamespaceAndPath("dragonhybrids", "hybrid_vigor_armor");
    private static final ResourceLocation HYBRID_SCALE_MOD =
            ResourceLocation.fromNamespaceAndPath("dragonhybrids", "hybrid_scale");

    private static final ResourceLocation GENE_HEALTH_MOD =
            ResourceLocation.fromNamespaceAndPath("dragonhybrids", "gene_vitality_health");
    private static final ResourceLocation GENE_DAMAGE_MOD =
            ResourceLocation.fromNamespaceAndPath("dragonhybrids", "gene_bite_damage");
    private static final ResourceLocation GENE_ARMOR_MOD =
            ResourceLocation.fromNamespaceAndPath("dragonhybrids", "gene_scale_armor");
    private static final ResourceLocation GENE_TOUGHNESS_MOD =
            ResourceLocation.fromNamespaceAndPath("dragonhybrids", "gene_scale_toughness");
    private static final ResourceLocation GENE_SPEED_MOD =
            ResourceLocation.fromNamespaceAndPath("dragonhybrids", "gene_stride_speed");
    private static final ResourceLocation GENE_FLY_SPEED_MOD =
            ResourceLocation.fromNamespaceAndPath("dragonhybrids", "gene_wing_speed");

    private static final ResourceLocation GAS_BREATH_ATTACK_ID =
            ResourceLocation.fromNamespaceAndPath("bookofdragons", "gas_breath");

    private static final Map<String, Integer> SPECIES_COLORS = Map.ofEntries(
            Map.entry("nightfury", 0x6E7385),
            Map.entry("deadlynadder", 0x6FA8A6),
            Map.entry("monstrousnightmare", 0xB86B58),
            Map.entry("gronckle", 0xA68D6A),
            Map.entry("hideouszippleback", 0x6E9674),
            Map.entry("skrill", 0x6C89A8),
            Map.entry("whisperingdeath", 0x9E686E),
            Map.entry("speedstinger", 0x739E8C),
            Map.entry("terribleterror", 0xB58267),
            Map.entry("hobgobbler", 0x8B759C)
    );

    private static final Map<String, ResourceLocation> SPECIES_BREATH_ATTACKS = Map.ofEntries(
            Map.entry("nightfury", ResourceLocation.fromNamespaceAndPath("bookofdragons", "fury_bolt")),
            Map.entry("deadlynadder", ResourceLocation.fromNamespaceAndPath("bookofdragons", "precise_beam")),
            Map.entry("monstrousnightmare", ResourceLocation.fromNamespaceAndPath("bookofdragons", "standard_flame")),
            Map.entry("gronckle", ResourceLocation.fromNamespaceAndPath("bookofdragons", "magmaball")),
            Map.entry("hideouszippleback", GAS_BREATH_ATTACK_ID),
            Map.entry("skrill", ResourceLocation.fromNamespaceAndPath("bookofdragons", "lightning_beam")),
            Map.entry("whisperingdeath", ResourceLocation.fromNamespaceAndPath("bookofdragons", "whispering_fire")),
            Map.entry("speedstinger", ResourceLocation.fromNamespaceAndPath("bookofdragons", "melee_only")),
            Map.entry("terribleterror", ResourceLocation.fromNamespaceAndPath("bookofdragons", "terror_flame")),
            Map.entry("hobgobbler", ResourceLocation.fromNamespaceAndPath("bookofdragons", "flaming_drool"))
    );

    private HybridHelper() {}

    public static DragonGeneticsData ensureGenetics(DragonBase dragon) {
        DragonGeneticsData current = dragon.getData(HybridAttachments.DRAGON_GENETICS);
        if (!current.initialized()) {
            current = DragonGeneticsData.rollWild(getSpeciesKey(dragon), dragon.getRandom());
            dragon.setData(HybridAttachments.DRAGON_GENETICS, current);
        }
        return current;
    }

    public static void applyGeneticAttributes(DragonBase dragon) {
        if (dragon == null) return;
        DragonGeneticsData genes = ensureGenetics(dragon);

        double prevRatio = dragon.getMaxHealth() > 0.0f ? (dragon.getHealth() / dragon.getMaxHealth()) : 1.0D;

        applyOrReplaceModifier(dragon.getAttribute(Attributes.MAX_HEALTH), GENE_HEALTH_MOD, genes.healthBonusRatio(), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        applyOrReplaceModifier(dragon.getAttribute(Attributes.ATTACK_DAMAGE), GENE_DAMAGE_MOD, genes.biteBonusRatio(), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        applyOrReplaceModifier(dragon.getAttribute(Attributes.ARMOR), GENE_ARMOR_MOD, genes.bonusBaseArmor(), AttributeModifier.Operation.ADD_VALUE);
        applyOrReplaceModifier(dragon.getAttribute(Attributes.ARMOR_TOUGHNESS), GENE_TOUGHNESS_MOD, genes.bonusArmorToughness(), AttributeModifier.Operation.ADD_VALUE);
        applyOrReplaceModifier(dragon.getAttribute(Attributes.MOVEMENT_SPEED), GENE_SPEED_MOD, genes.speedBonusRatio(), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        applyOrReplaceModifier(dragon.getAttribute(Attributes.FLYING_SPEED), GENE_FLY_SPEED_MOD, genes.speedBonusRatio(), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

        if (prevRatio >= 0.99D || dragon.tickCount <= 5) {
            dragon.setHealth(dragon.getMaxHealth());
        }
    }

    public static boolean canCrossBreed(DragonBase a, DragonBase b) {
        if (!ModConfig.ENABLE_CROSS_BREEDING.get()) {
            return false;
        }
        if (a == null || b == null || a == b) {
            return false;
        }
        String keyA = getSpeciesKey(a);
        String keyB = getSpeciesKey(b);
        List<? extends String> blacklist = ModConfig.BLACKLISTED_SPECIES.get();
        if (blacklist.contains(keyA) || blacklist.contains(keyB)) {
            return false;
        }
        if (!ModConfig.ALLOW_HYBRID_OFFSPRING_TO_BREED.get()) {
            if (isHybrid(a) || isHybrid(b)) {
                return false;
            }
        }
        return Genders.opposite(a, b);
    }

    public static boolean isCrossSpeciesPair(DragonBase a, DragonBase b) {
        if (a == null || b == null) {
            return false;
        }
        if (a.getType() != b.getType()) {
            return true;
        }
        HybridData dataA = a.getData(HybridAttachments.HYBRID_DATA);
        HybridData dataB = b.getData(HybridAttachments.HYBRID_DATA);
        return dataA.isHybrid() || dataB.isHybrid();
    }

    public static String getSpeciesKey(Entity entity) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
    }

    public static boolean isHybrid(Entity entity) {
        return entity != null && entity.getData(HybridAttachments.HYBRID_DATA).isHybrid();
    }

    public static DragonBase resolveMother(DragonBase a, DragonBase b) {
        Gender ga = Genders.of(a);
        if (ga == Gender.FEMALE) {
            return a;
        }
        Gender gb = Genders.of(b);
        if (gb == Gender.FEMALE) {
            return b;
        }
        return a;
    }

    public static DragonBase resolveFather(DragonBase a, DragonBase b) {
        DragonBase mother = resolveMother(a, b);
        return mother == a ? b : a;
    }

    public static double getGeneWeight(String speciesKey) {
        String normalized = HybridData.rawPath(speciesKey).replace("_", "");
        ModConfigSpec.DoubleValue configured = ModConfig.SPECIES_GENE_WEIGHTS.get(normalized);
        double base = configured != null ? configured.get() : 1.0D;
        double exp = ModConfig.GENE_DOMINANCE_EXPONENT.get();
        return Math.pow(Math.max(0.01D, base), exp);
    }

    public static String rollWeightedSpecies(String motherKey, String fatherKey, RandomSource random, boolean applyMotherBias) {
        double wMother = getGeneWeight(motherKey) * (applyMotherBias ? ModConfig.MOTHER_SPECIES_BIAS.get() : 1.0D);
        double wFather = getGeneWeight(fatherKey);
        double total = wMother + wFather;
        if (total <= 0.0D) {
            return random.nextBoolean() ? motherKey : fatherKey;
        }
        return (random.nextDouble() * total) < wMother ? motherKey : fatherKey;
    }

    public static String rollTraitWithRecessives(
            String motherActive, String fatherActive,
            String motherRecessive, String fatherRecessive,
            RandomSource random
    ) {
        // Mendelian recessive expressivity: if both parents carry the same hidden recessive gene, 35% chance to express it!
        if (motherRecessive != null && !motherRecessive.isEmpty() && fatherRecessive != null && !fatherRecessive.isEmpty()) {
            String mRecNorm = HybridData.rawPath(motherRecessive).replace("_", "");
            String fRecNorm = HybridData.rawPath(fatherRecessive).replace("_", "");
            if (mRecNorm.equals(fRecNorm) && random.nextFloat() < 0.35f) {
                return motherRecessive;
            }
        }
        // 15% chance for a single parent's recessive carrier allele to express
        if (motherRecessive != null && !motherRecessive.isEmpty() && random.nextFloat() < 0.12f) {
            return motherRecessive;
        }
        if (fatherRecessive != null && !fatherRecessive.isEmpty() && random.nextFloat() < 0.12f) {
            return fatherRecessive;
        }
        return rollWeightedSpecies(motherActive, fatherActive, random, false);
    }

    public static EntityType<?> chooseOffspringType(DragonBase mother, DragonBase father, RandomSource random) {
        String motherKey = getSpeciesKey(mother);
        String fatherKey = getSpeciesKey(father);
        String chosenKey = rollWeightedSpecies(motherKey, fatherKey, random, true);
        return chosenKey.equals(motherKey) ? mother.getType() : father.getType();
    }

    public static int computeNextGeneration(DragonBase mother, DragonBase father) {
        int genM = Math.max(mother.getData(HybridAttachments.HYBRID_DATA).generation(), mother.getData(HybridAttachments.DRAGON_GENETICS).generation());
        int genF = Math.max(father.getData(HybridAttachments.HYBRID_DATA).generation(), father.getData(HybridAttachments.DRAGON_GENETICS).generation());
        return Math.max(genM, genF) + 1;
    }

    public static void writeEggHybridTag(CompoundTag eggTag, String motherSpecies, String fatherSpecies, String resolvedSpecies, int generation) {
        CompoundTag hybridTag = new CompoundTag();
        hybridTag.putString(NBT_MOTHER_SPECIES, motherSpecies);
        hybridTag.putString(NBT_FATHER_SPECIES, fatherSpecies);
        hybridTag.putString(NBT_RESOLVED_SPECIES, resolvedSpecies);
        hybridTag.putInt(NBT_GENERATION, generation);
        eggTag.put(NBT_HYBRID_ROOT, hybridTag);
    }

    public static HybridData createHybridData(
            String motherSpecies,
            String fatherSpecies,
            String resolvedSpecies,
            int generation,
            RandomSource random
    ) {
        return createHybridData(motherSpecies, fatherSpecies, resolvedSpecies, null, null, generation, random);
    }

    public static HybridData createHybridData(
            String motherSpecies,
            String fatherSpecies,
            String resolvedSpecies,
            String forcedBreathSpecies,
            String forcedAbilitySpecies,
            int generation,
            RandomSource random
    ) {
        String breathSpecies = (forcedBreathSpecies != null && !forcedBreathSpecies.isEmpty())
                ? forcedBreathSpecies
                : rollWeightedSpecies(motherSpecies, fatherSpecies, random, false);

        String abilitySpecies = (forcedAbilitySpecies != null && !forcedAbilitySpecies.isEmpty())
                ? forcedAbilitySpecies
                : rollWeightedSpecies(motherSpecies, fatherSpecies, random, false);

        double variance = ModConfig.HYBRID_SCALE_VARIANCE.get();
        float scale = 1.0f + (float) ((random.nextDouble() * 2.0 - 1.0) * variance);
        int rgb = computeBlendTint(motherSpecies, fatherSpecies, random);

        return new HybridData(
                true,
                motherSpecies,
                fatherSpecies,
                resolvedSpecies,
                breathSpecies,
                abilitySpecies,
                generation,
                scale,
                rgb,
                HybridData.VISUAL_NONE
        );
    }

    public static ResourceLocation getBreathAttackId(String speciesKey) {
        String normalized = HybridData.rawPath(speciesKey).replace("_", "");
        return SPECIES_BREATH_ATTACKS.get(normalized);
    }

    public static String describeBreathForSpecies(String speciesKey) {
        String normalized = HybridData.rawPath(speciesKey).replace("_", "");
        return switch (normalized) {
            case "nightfury" -> "Plasma Fury Bolt";
            case "deadlynadder" -> "Magnesium Precision Beam";
            case "monstrousnightmare" -> "Kerosene Gel Flame";
            case "gronckle" -> "Molten Lava Blast";
            case "hideouszippleback" -> "Twin-Head Explosive Gas";
            case "skrill" -> "Directed Lightning Beam";
            case "whisperingdeath" -> "Concentric Fire Rings";
            case "speedstinger" -> "None (Pure Melee Striker)";
            case "terribleterror" -> "Propane Fire Dart";
            case "hobgobbler" -> "Flaming Acid Drool";
            default -> HybridData.shortName(speciesKey) + " Breath";
        };
    }

    public static FaunaAbility createAbilityForSpecies(DragonBase dragon, String speciesKey) {
        String normalized = HybridData.rawPath(speciesKey).replace("_", "");
        return switch (normalized) {
            case "nightfury" -> new LightningStrikeAbility();
            case "deadlynadder" -> (dragon instanceof DeadlynadderEntity) ? new SpikeBarrageAbility() : null;
            case "monstrousnightmare" -> new SelfImmolationAbility();
            case "hideouszippleback" -> null;
            case "skrill" -> new LightningShieldAbility();
            case "speedstinger" -> new StingAbility();
            default -> null;
        };
    }

    public static String describeAbilityForSpecies(String speciesKey) {
        String normalized = HybridData.rawPath(speciesKey).replace("_", "");
        return switch (normalized) {
            case "nightfury" -> "Lightning Strike (Cloak & Bolt)";
            case "deadlynadder" -> "Spike Barrage";
            case "monstrousnightmare" -> "Self-Immolation (Fire Coat)";
            case "hideouszippleback" -> "Gas Ignite";
            case "skrill" -> "Lightning Shield";
            case "speedstinger" -> "Paralytic Sting";
            default -> "Passive / Utility Trait";
        };
    }

    public static int speciesColor(String speciesKey) {
        String path = HybridData.rawPath(speciesKey).replace("_", "");
        Integer preset = SPECIES_COLORS.get(path);
        if (preset != null) {
            return preset;
        }
        int hash = path.hashCode();
        float hue = ((hash & 0xFFFF) / 65535.0f);
        return Color.HSBtoRGB(hue, 0.32f, 0.82f) & 0xFFFFFF;
    }

    public static int computeBlendTint(String motherKey, String fatherKey, RandomSource random) {
        int c1 = speciesColor(motherKey);
        int c2 = speciesColor(fatherKey);

        float mix = 0.45f + random.nextFloat() * 0.20f;
        int r = Math.round(((c1 >> 16) & 0xFF) * (1.0f - mix) + ((c2 >> 16) & 0xFF) * mix);
        int g = Math.round(((c1 >> 8) & 0xFF) * (1.0f - mix) + ((c2 >> 8) & 0xFF) * mix);
        int b = Math.round((c1 & 0xFF) * (1.0f - mix) + (c2 & 0xFF) * mix);

        float[] hsb = Color.RGBtoHSB(
                Math.min(255, Math.max(0, r)),
                Math.min(255, Math.max(0, g)),
                Math.min(255, Math.max(0, b)),
                null
        );
        float sat = Math.min(0.38f, Math.max(0.22f, hsb[1]));
        float bri = Math.min(0.92f, Math.max(0.76f, hsb[2]));
        return Color.HSBtoRGB(hsb[0], sat, bri) & 0xFFFFFF;
    }

    public static void applyInheritedBreathAndAbility(DragonBase dragon, HybridData data) {
        if (dragon == null || !data.isHybrid()) {
            return;
        }

        String breathSource = data.effectiveBreathSpecies();
        ResourceLocation targetAttackId = getBreathAttackId(breathSource);
        if (targetAttackId != null && dragon.componentRegistry != null) {
            OmniAttackHandler rangedHandler = dragon.componentRegistry.get(OmniAttackHandler.class);
            if (rangedHandler != null) {
                boolean changed = !targetAttackId.equals(rangedHandler.getAttackId());
                if (changed) {
                    resetActiveBreathState(rangedHandler);
                    rangedHandler.setAttackId(targetAttackId);
                    rangedHandler.onAttach(dragon);
                    if (rangedHandler.isStream() && rangedHandler.getCurrentFuel() <= 0) {
                        int maxFuel = rangedHandler.fuelTicksRemaining();
                        if (maxFuel > 0 && maxFuel < Integer.MAX_VALUE) {
                            rangedHandler.setCurrentFuel(maxFuel);
                        }
                    }
                }
            }
        }

        FaunaAbility desiredAbility;
        if (GAS_BREATH_ATTACK_ID.equals(targetAttackId)) {
            desiredAbility = new GasIgniteAbility();
        } else {
            String primaryAbilitySpecies = data.effectiveAbilitySpecies();
            desiredAbility = createAbilityForSpecies(dragon, primaryAbilitySpecies);

            if (desiredAbility == null && HybridData.rawPath(primaryAbilitySpecies).replace("_", "").equals("deadlynadder")) {
                String fallbackSpecies = primaryAbilitySpecies.equals(data.motherSpecies())
                        ? data.fatherSpecies()
                        : data.motherSpecies();
                desiredAbility = createAbilityForSpecies(dragon, fallbackSpecies);
            }
        }

        FaunaAbility currentAbility = dragon.getSecondaryAbility();
        boolean alreadyMatches = (desiredAbility == null && currentAbility == null)
                || (desiredAbility != null && currentAbility != null && desiredAbility.getClass() == currentAbility.getClass());

        if (!alreadyMatches) {
            if (currentAbility != null && currentAbility.isActive()) {
                currentAbility.onDeactivate(dragon);
            }
            dragon.setSecondaryAbility(desiredAbility);
        }

        if (dragon instanceof MonstrousnightmareEntity nightmare) {
            boolean immolationActive = dragon.getSecondaryAbility() instanceof SelfImmolationAbility act && act.isActive();
            if (nightmare.isSelfImmolating() != immolationActive) {
                nightmare.setSelfImmolating(immolationActive);
            }
        }
    }

    private static void resetActiveBreathState(OmniAttackHandler rangedHandler) {
        rangedHandler.stopBreathing();
        rangedHandler.cancelCharge();
        rangedHandler.setBreathing(false);
        rangedHandler.setCharging(false);
        rangedHandler.setFiringTicks(0);
        rangedHandler.setWindupTicks(0);
        try {
            var field = OmniAttackHandler.class.getDeclaredField("newAttackState");
            field.setAccessible(true);
            field.set(rangedHandler, null);
        } catch (ReflectiveOperationException ignored) {
        }
    }

    public static void applyHybridTraits(DragonBase dragon, HybridData data) {
        if (dragon == null || !data.isHybrid()) {
            return;
        }
        dragon.setData(HybridAttachments.HYBRID_DATA, data);
        DragonGeneticsData genes = ensureGenetics(dragon);

        double bonus = ModConfig.HYBRID_STAT_BONUS.get() * Math.max(0.25D, 1.0D - genes.inbreedingCoeff());
        if (bonus != 0.0D) {
            applyOrReplaceModifier(dragon.getAttribute(Attributes.MAX_HEALTH), HYBRID_HEALTH_MOD, bonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            applyOrReplaceModifier(dragon.getAttribute(Attributes.ATTACK_DAMAGE), HYBRID_DAMAGE_MOD, bonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            applyOrReplaceModifier(dragon.getAttribute(Attributes.ARMOR), HYBRID_ARMOR_MOD, bonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        }

        applyGeneticAttributes(dragon);

        double scaleDelta = data.scaleMultiplier() - 1.0D;
        if (Math.abs(scaleDelta) > 0.001D) {
            applyOrReplaceModifier(dragon.getAttribute(Attributes.SCALE), HYBRID_SCALE_MOD, scaleDelta, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        }

        applyInheritedBreathAndAbility(dragon, data);

        if (dragon.level() instanceof ServerLevel serverLevel) {
            HybridNameRegistry.register(
                    serverLevel.getServer(),
                    dragon.getUUID(),
                    data.hybridSpeciesName(),
                    data.blendTintRgb()
            );
        }

        HybridNetwork.syncToTracking(dragon, data);
    }

    public static OpenDragonGeneticsScreenPayload buildGeneticsSnapshot(ServerLevel level, DragonBase dragon) {
        applyGeneticAttributes(dragon);
        DragonGeneticsData genes = ensureGenetics(dragon);
        HybridData hybrid = dragon.getData(HybridAttachments.HYBRID_DATA);
        DragonArmorData armorData = dragon.getData(HybridAttachments.DRAGON_ARMOR);

        String speciesKey = getSpeciesKey(dragon);
        String displayName = dragon.hasCustomName() && dragon.getCustomName() != null
                ? dragon.getCustomName().getString()
                : (hybrid.isHybrid() ? hybrid.hybridSpeciesName() : HybridData.shortName(speciesKey));

        String speciesLabel = hybrid.isHybrid()
                ? hybrid.hybridSpeciesName() + " (" + HybridData.shortName(hybrid.motherSpecies()) + " x " + HybridData.shortName(hybrid.fatherSpecies()) + ")"
                : HybridData.shortName(speciesKey) + " (Purebred)";

        String gender = String.valueOf(Genders.of(dragon));
        var bond = DragonBondData.get(level.getServer()).bond(dragon.getUUID());
        int bondLevel = bond != null ? bond.level : 0;

        String breathSrc = hybrid.isHybrid() ? hybrid.effectiveBreathSpecies() : speciesKey;
        String abilitySrc = hybrid.isHybrid() ? hybrid.effectiveAbilitySpecies() : speciesKey;

        String breathDesc = describeBreathForSpecies(breathSrc) + " [" + HybridData.shortName(breathSrc) + "]";
        String abilityDesc = describeAbilityForSpecies(abilitySrc) + " [" + HybridData.shortName(abilitySrc) + "]";

        String recBreathDesc = genes.recessiveBreath().isEmpty()
                ? "None"
                : describeBreathForSpecies(genes.recessiveBreath()) + " [" + HybridData.shortName(genes.recessiveBreath()) + "]";
        String recAbilityDesc = genes.recessiveAbility().isEmpty()
                ? "None"
                : describeAbilityForSpecies(genes.recessiveAbility()) + " [" + HybridData.shortName(genes.recessiveAbility()) + "]";
        String recSpeciesDesc = genes.recessiveSpecies().isEmpty()
                ? "Pure Line"
                : HybridData.shortName(genes.recessiveSpecies());

        double currentHp = dragon.getHealth();
        double maxHp = dragon.getMaxHealth();
        double biteDmg = dragon.getAttributeValue(Attributes.ATTACK_DAMAGE);
        double totalArmor = dragon.getAttributeValue(Attributes.ARMOR);
        double toughness = dragon.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
        float scale = dragon.getScale();
        int tintRgb = hybrid.isHybrid() ? hybrid.blendTintRgb() : speciesColor(speciesKey);

        int effectiveGen = Math.max(genes.generation(), hybrid.generation());
        DragonGeneticsData syncedGenes = new DragonGeneticsData(
                true, effectiveGen,
                genes.hpA(), genes.hpB(),
                genes.biteA(), genes.biteB(),
                genes.fireA(), genes.fireB(),
                genes.armorA(), genes.armorB(),
                genes.speedA(), genes.speedB(),
                genes.staminaA(), genes.staminaB(),
                genes.recessiveSpecies(), genes.recessiveBreath(), genes.recessiveAbility(),
                genes.motherUuid(), genes.fatherUuid(),
                genes.motherName(), genes.fatherName(),
                genes.inbreedingCoeff()
        );

        return new OpenDragonGeneticsScreenPayload(
                dragon.getId(),
                displayName,
                speciesLabel,
                gender,
                bondLevel,
                hybrid.isHybrid(),
                HybridData.shortName(speciesKey),
                hybrid.isHybrid() ? HybridData.shortName(hybrid.secondarySpecies()) : "None",
                breathDesc,
                abilityDesc,
                recSpeciesDesc,
                recBreathDesc,
                recAbilityDesc,
                (float) currentHp,
                (float) maxHp,
                (float) biteDmg,
                (float) totalArmor,
                (float) toughness,
                scale,
                tintRgb,
                armorData != null && !com.dragonhybrids.data.DragonArmorData.EMPTY.equals(armorData),
                syncedGenes
        );
    }

    private static void applyOrReplaceModifier(AttributeInstance instance, ResourceLocation id, double amount, AttributeModifier.Operation op) {
        if (instance == null) {
            return;
        }
        instance.removeModifier(id);
        instance.addPermanentModifier(new AttributeModifier(id, amount, op));
    }
}