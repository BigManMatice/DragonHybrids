package com.dragonhybrids.util;

import com.dragonhybrids.config.ModConfig;
import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import com.dragonhybrids.data.HybridNameRegistry;
import com.dragonhybrids.network.HybridNetwork;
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

    public static EntityType<?> chooseOffspringType(DragonBase mother, DragonBase father, RandomSource random) {
        String motherKey = getSpeciesKey(mother);
        String fatherKey = getSpeciesKey(father);
        String chosenKey = rollWeightedSpecies(motherKey, fatherKey, random, true);
        return chosenKey.equals(motherKey) ? mother.getType() : father.getType();
    }

    public static int computeNextGeneration(DragonBase mother, DragonBase father) {
        int genM = mother.getData(HybridAttachments.HYBRID_DATA).generation();
        int genF = father.getData(HybridAttachments.HYBRID_DATA).generation();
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

    public static FaunaAbility createAbilityForSpecies(DragonBase dragon, String speciesKey) {
        String normalized = HybridData.rawPath(speciesKey).replace("_", "");
        return switch (normalized) {
            case "nightfury" -> new LightningStrikeAbility();
            case "deadlynadder" -> (dragon instanceof DeadlynadderEntity) ? new SpikeBarrageAbility() : null;
            case "monstrousnightmare" -> new SelfImmolationAbility();
            case "hideouszippleback" -> null; // Only granted when breath is gas_breath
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
            default -> "None (Passive / Melee)";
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

        // 1. Apply inherited ranged breath attack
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

        // 2. Enforce pairing rules:
        //    - gas_breath ALWAYS pairs with GasIgniteAbility
        //    - SpikeBarrageAbility ONLY works on a DeadlynadderEntity body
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

        // 3. Keep Nightmare immolation flag synced with active SelfImmolationAbility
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

        double bonus = ModConfig.HYBRID_STAT_BONUS.get();
        if (bonus != 0.0D) {
            applyOrReplaceModifier(dragon.getAttribute(Attributes.MAX_HEALTH), HYBRID_HEALTH_MOD, bonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            applyOrReplaceModifier(dragon.getAttribute(Attributes.ATTACK_DAMAGE), HYBRID_DAMAGE_MOD, bonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            applyOrReplaceModifier(dragon.getAttribute(Attributes.ARMOR), HYBRID_ARMOR_MOD, bonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            dragon.setHealth(dragon.getMaxHealth());
        }

        double scaleDelta = data.scaleMultiplier() - 1.0D;
        if (Math.abs(scaleDelta) > 0.001D) {
            applyOrReplaceModifier(dragon.getAttribute(Attributes.SCALE), HYBRID_SCALE_MOD, scaleDelta, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        }

        applyInheritedBreathAndAbility(dragon, data);

        // Register UUID -> hybrid species name & tint so Dragon Bonds and Book of Dragons show both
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

    private static void applyOrReplaceModifier(AttributeInstance instance, ResourceLocation id, double amount, AttributeModifier.Operation op) {
        if (instance == null) {
            return;
        }
        instance.removeModifier(id);
        instance.addPermanentModifier(new AttributeModifier(id, amount, op));
    }
}