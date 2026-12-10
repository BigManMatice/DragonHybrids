package com.dragonhybrids.config;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;


public final class ModConfig {
    public static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue ENABLE_STAGE_SCALING;
    public static final ModConfigSpec.DoubleValue STAGE_1_MAX_HP;
    public static final ModConfigSpec.DoubleValue STAGE_2_MAX_HP;
    public static final ModConfigSpec.DoubleValue STAGE_3_MAX_HP;
    public static final ModConfigSpec.DoubleValue STAGE_4_MAX_HP;
    public static final ModConfigSpec.DoubleValue STAGE_5_MAX_HP;
    public static final ModConfigSpec.DoubleValue STAGE_1_ABILITY_MULT;
    public static final ModConfigSpec.DoubleValue STAGE_5_ABILITY_MULT;
    public static final ModConfigSpec.DoubleValue STAGE_5_ARMOR_BONUS;
    public static final ModConfigSpec.DoubleValue STAGE_5_TOUGHNESS_BONUS;
    public static final ModConfigSpec.DoubleValue STAGE_5_SCALE_MULT;
    public static final ModConfigSpec.DoubleValue STAGE_5_COOLDOWN_REDUCTION;
    public static final ModConfigSpec.DoubleValue STAGE_5_REGEN_PER_SECOND;
    public static final ModConfigSpec.BooleanValue SCALE_SMALL_COMPANION_DRAGONS;
    public static final ModConfigSpec.BooleanValue SHOW_DRAGON_STAGE_HUD;
    public static final ModConfigSpec.BooleanValue COMPACT_MOUNT_HEALTH_BAR;
    public static final ModConfigSpec.BooleanValue ENABLE_APEX_DRAGONS;
    public static final ModConfigSpec.DoubleValue WILD_APEX_SPAWN_CHANCE;
    public static final ModConfigSpec.DoubleValue HATCH_APEX_BASE_CHANCE;
    public static final ModConfigSpec.DoubleValue APEX_PARENT_INHERIT_CHANCE;
    public static final ModConfigSpec.DoubleValue APEX_HEALTH_BONUS;
    public static final ModConfigSpec.DoubleValue APEX_DAMAGE_BONUS;
    public static final ModConfigSpec.DoubleValue APEX_ARMOR_BONUS;
    public static final ModConfigSpec.DoubleValue APEX_SCALE_BONUS;
    public static final ModConfigSpec.DoubleValue APEX_AURA_RADIUS;
    private static final java.util.List<Double> ASSIGNED_WEIGHTS = new java.util.ArrayList<>();
    public static final ModConfigSpec.BooleanValue ENABLE_CROSS_BREEDING;
    public static final ModConfigSpec.BooleanValue ALLOW_HYBRID_OFFSPRING_TO_BREED;
    public static final ModConfigSpec.DoubleValue MOTHER_SPECIES_BIAS;
    public static final ModConfigSpec.DoubleValue GENE_DOMINANCE_EXPONENT;
    public static final ModConfigSpec.DoubleValue HYBRID_STAT_BONUS;
    public static final ModConfigSpec.DoubleValue HYBRID_SCALE_VARIANCE;
    public static final ModConfigSpec.BooleanValue ENABLE_TINT_BLENDING;
    public static final ModConfigSpec.BooleanValue ENABLE_TAIL_GRAFTING;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> BLACKLISTED_SPECIES;
    private static final Random RANDOM = new Random();
    public static final Map<String, ModConfigSpec.DoubleValue> SPECIES_GENE_WEIGHTS = new LinkedHashMap<>();

    private static double uniqueRandomWeight(double min, double max) {
        double lo = Math.min(min, max);
        double hi = Math.max(min, max);
        for (int attempt = 0; attempt < 64; attempt++) {
            double candidate = lo + (RANDOM.nextDouble() * (hi - lo));
            boolean tooClose = false;
            for (double existing : ASSIGNED_WEIGHTS) {
                if (Math.abs(existing - candidate) < 0.01D) {
                    tooClose = true;
                    break;
                }
            }
            if (!tooClose) {
                ASSIGNED_WEIGHTS.add(candidate);
                return candidate;
            }
        }
        double fallback = lo + ((hi - lo) * ((ASSIGNED_WEIGHTS.size() + 1) / 16.0D));
        ASSIGNED_WEIGHTS.add(fallback);
        return fallback;
    }

    static {
        BUILDER.push("breeding");
        ENABLE_CROSS_BREEDING = BUILDER
                .comment("Allow cross-species breeding between different Book of Dragons species via DragonBond.")
                .define("enableCrossBreeding", true);
        ALLOW_HYBRID_OFFSPRING_TO_BREED = BUILDER
                .comment("Allow dragons that are already hybrids to produce second-generation hybrids.")
                .define("allowHybridOffspringToBreed", true);
        MOTHER_SPECIES_BIAS = BUILDER
                .comment("Multiplier applied to the mother's gene weight when rolling body build (1.0 = unbiased, >1.0 favors mother, <1.0 favors father).")
                .defineInRange("motherSpeciesBias", 1.05D, 0.10D, 10.0D);
        GENE_DOMINANCE_EXPONENT = BUILDER
                .comment("Exponent applied to species gene strength weights when rolling body, breath, and special moves (1.0 = linear ratio, >1.0 = stronger dominance).")
                .defineInRange("geneDominanceExponent", 1.25D, 0.0D, 5.0D);
        BLACKLISTED_SPECIES = BUILDER
                .comment("List of entity IDs (e.g. 'bookofdragons:some_dragon') excluded from cross-species breeding.")
                .defineListAllowEmpty("blacklistedSpecies", List.of(), obj -> obj instanceof String);
        BUILDER.pop();

        BUILDER.push("gene_dominance_weights");
        BUILDER.comment("Unique relative gene strength for each dragon species. Higher values give a higher probability of passing down body build, fire breath, and special abilities.");
        defineGeneWeight("nightfury", uniqueRandomWeight(1.45D, 1.85D), "Night Fury gene strength (Strike Class apex dominance [1.45 - 1.85])");
        defineGeneWeight("skrill", uniqueRandomWeight(1.32D, 1.65D), "Skrill gene strength (Strike Class storm dominance [1.32 - 1.65])");
        defineGeneWeight("monstrousnightmare", uniqueRandomWeight(1.20D, 1.48D), "Monstrous Nightmare gene strength (Stoker Class alpha dominance [1.20 - 1.48])");
        defineGeneWeight("whisperingdeath", uniqueRandomWeight(1.12D, 1.36D), "Whispering Death gene strength (Boulder Class subterranean dominance [1.12 - 1.36])");
        defineGeneWeight("hideouszippleback", uniqueRandomWeight(1.04D, 1.24D), "Hideous Zippleback gene strength (Mystery Class twin-head dominance [1.04 - 1.24])");
        defineGeneWeight("deadlynadder", uniqueRandomWeight(0.95D, 1.12D), "Deadly Nadder gene strength (Tracker Class baseline [0.95 - 1.12])");
        defineGeneWeight("gronckle", uniqueRandomWeight(0.86D, 1.02D), "Gronckle gene strength (Boulder Class heavy-plate genes [0.86 - 1.02])");
        defineGeneWeight("speedstinger", uniqueRandomWeight(0.76D, 0.90D), "Speed Stinger gene strength (Sharp Class pack-runner genes [0.76 - 0.90])");
        defineGeneWeight("terribleterror", uniqueRandomWeight(0.64D, 0.78D), "Terrible Terror gene strength (recessive small-frame genes [0.64 - 0.78])");
        defineGeneWeight("hobgobbler", uniqueRandomWeight(0.54D, 0.66D), "Hobgobbler gene strength (most recessive small-frame genes [0.54 - 0.66])");
        BUILDER.pop();

        BUILDER.push("traits_and_visuals");
        HYBRID_STAT_BONUS = BUILDER
                .comment("Multiplicative hybrid vigor bonus applied to blended Max Health, Attack Damage, and Armor (e.g., 0.08 = +8%).")
                .defineInRange("hybridStatBonus", 0.08D, -0.50D, 1.0D);
        HYBRID_SCALE_VARIANCE = BUILDER
                .comment("Max random scale variance (+/-) applied on top of blended parent scale.")
                .defineInRange("hybridScaleVariance", 0.06D, 0.0D, 0.35D);
        ENABLE_TINT_BLENDING = BUILDER
                .comment("Apply subtle RGB tint blending on client render when parent species differ.")
                .define("enableTintBlending", true);
        ENABLE_TAIL_GRAFTING = BUILDER
                .comment("Visually replace a hybrid dragon's tail with its secondary parent's tail in FaunaRenderer.")
                .define("enableTailGrafting", true);
        BUILDER.pop();

                BUILDER.comment("Ice & Fire-tier Stage 1 (20 HP) to Stage 5 (500 HP) dragon & ability scaling").push("stage_scaling");
        ENABLE_STAGE_SCALING = BUILDER.comment("Enable Stage 1 to Stage 5 scaling for dragons and their abilities.").define("enableStageScaling", true);
        STAGE_1_MAX_HP = BUILDER.comment("Base Max HP at Stage 1 (Hatchling). Default: 20.0").defineInRange("stage1MaxHp", 20.0D, 1.0D, 10000.0D);
        STAGE_2_MAX_HP = BUILDER.comment("Base Max HP at Stage 2 (Juvenile). Default: 95.0").defineInRange("stage2MaxHp", 95.0D, 1.0D, 10000.0D);
        STAGE_3_MAX_HP = BUILDER.comment("Base Max HP at Stage 3 (Sub-Adult). Default: 210.0").defineInRange("stage3MaxHp", 210.0D, 1.0D, 10000.0D);
        STAGE_4_MAX_HP = BUILDER.comment("Base Max HP at Stage 4 (Adult). Default: 350.0").defineInRange("stage4MaxHp", 350.0D, 1.0D, 10000.0D);
        STAGE_5_MAX_HP = BUILDER.comment("Base Max HP at Stage 5 (Ancient / Titan). Default: 500.0").defineInRange("stage5MaxHp", 500.0D, 1.0D, 50000.0D);
        STAGE_1_ABILITY_MULT = BUILDER.comment("Breath & special ability damage multiplier at Stage 1. Default: 1.0").defineInRange("stage1AbilityMultiplier", 1.0D, 0.1D, 100.0D);
        STAGE_5_ABILITY_MULT = BUILDER.comment("Breath & special ability damage multiplier at Stage 5. Default: 5.0").defineInRange("stage5AbilityMultiplier", 5.0D, 0.5D, 100.0D);
        STAGE_5_ARMOR_BONUS = BUILDER.comment("Flat Armor bonus at Stage 5. Default: 22.0").defineInRange("stage5ArmorBonus", 22.0D, 0.0D, 200.0D);
        STAGE_5_TOUGHNESS_BONUS = BUILDER.comment("Flat Armor Toughness bonus at Stage 5. Default: 10.0").defineInRange("stage5ToughnessBonus", 10.0D, 0.0D, 100.0D);
        STAGE_5_SCALE_MULT = BUILDER.comment("Physical scale multiplier at Stage 5. Default: 1.55").defineInRange("stage5ScaleMultiplier", 1.55D, 0.5D, 4.0D);
        STAGE_5_COOLDOWN_REDUCTION = BUILDER.comment("Ability & breath cooldown reduction at Stage 5. Default: 0.45").defineInRange("stage5CooldownReduction", 0.45D, 0.0D, 0.85D);
        STAGE_5_REGEN_PER_SECOND = BUILDER.comment("Passive HP regenerated per second at Stage 5. Default: 2.5").defineInRange("stage5RegenPerSecond", 2.5D, 0.0D, 100.0D);
        SCALE_SMALL_COMPANION_DRAGONS = BUILDER.comment("If false, tiny shoulder/pack species scale at 50% of full dragon HP/size.").define("scaleSmallCompanionDragonsFull", false);
        SHOW_DRAGON_STAGE_HUD = BUILDER.comment("Show a crisp HUD overlay with Dragon Stage (1-5) and Growth % when looking at a dragon. Default: false").define("showDragonStageHud", false);
        COMPACT_MOUNT_HEALTH_BAR = BUILDER.comment("Squash high-HP dragon mount hearts onto 1 color-layered row instead of filling the screen in first-person. Default: true").define("compactMountHealthBar", true);
        BUILDER.pop();
        BUILDER.comment("Wild & Bred Apex Dragons (rare boss-tier purebreds & hybrids)").push("apex_dragons");
        ENABLE_APEX_DRAGONS = BUILDER
                .comment("Enable rare Apex Dragons in the wild and via selective breeding/hatching.")
                .define("enableApexDragons", true);
        WILD_APEX_SPAWN_CHANCE = BUILDER
                .comment("Chance (0.0 - 1.0) for a naturally spawned wild dragon to be a true Wild Apex Dragon. Default: 0.045 (4.5%)")
                .defineInRange("wildApexSpawnChance", 0.045D, 0.0D, 1.0D);
        HATCH_APEX_BASE_CHANCE = BUILDER
                .comment("Base chance (0.0 - 1.0) for an egg to hatch as an Apex Dragon (boosted by high Bloodline Grade and Generation). Default: 0.08 (8%)")
                .defineInRange("hatchApexBaseChance", 0.08D, 0.0D, 1.0D);
        APEX_PARENT_INHERIT_CHANCE = BUILDER
                .comment("Chance (0.0 - 1.0) for an offspring to inherit Apex status when at least one parent is an Apex Dragon. Default: 0.45 (45%)")
                .defineInRange("apexParentInheritChance", 0.45D, 0.0D, 1.0D);
        APEX_HEALTH_BONUS = BUILDER
                .comment("Multiplicative Max Health bonus on Apex Dragons (0.35 = +35%).")
                .defineInRange("apexHealthBonus", 0.35D, 0.0D, 5.0D);
        APEX_DAMAGE_BONUS = BUILDER
                .comment("Multiplicative Melee & Elemental Overcharge damage bonus on Apex Dragons (0.35 = +35%).")
                .defineInRange("apexDamageBonus", 0.35D, 0.0D, 5.0D);
        APEX_ARMOR_BONUS = BUILDER
                .comment("Multiplicative Armor bonus on Apex Dragons (0.25 = +25%).")
                .defineInRange("apexArmorBonus", 0.25D, 0.0D, 5.0D);
        APEX_SCALE_BONUS = BUILDER
                .comment("Multiplicative physical size bonus on Apex Dragons (0.24 = +24% larger Titan frame).")
                .defineInRange("apexScaleBonus", 0.24D, 0.0D, 1.5D);
        APEX_AURA_RADIUS = BUILDER
                .comment("Radius in blocks for the Apex Alpha Pack Rally aura. Default: 24.0")
                .defineInRange("apexAuraRadius", 24.0D, 4.0D, 64.0D);
        BUILDER.pop();

        SPEC = BUILDER.build();
    }

    private static void defineGeneWeight(String normalizedKey, double defaultValue, String comment) {
        SPECIES_GENE_WEIGHTS.put(normalizedKey, BUILDER
                .comment(comment)
                .defineInRange(normalizedKey, defaultValue, 0.05D, 20.0D));
    }

    private ModConfig() {}
}