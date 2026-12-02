package com.dragonhybrids.config;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ModConfig {
    public static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.BooleanValue ENABLE_CROSS_BREEDING;
    public static final ModConfigSpec.BooleanValue ALLOW_HYBRID_OFFSPRING_TO_BREED;
    public static final ModConfigSpec.DoubleValue MOTHER_SPECIES_BIAS;
    public static final ModConfigSpec.DoubleValue GENE_DOMINANCE_EXPONENT;
    public static final ModConfigSpec.DoubleValue HYBRID_STAT_BONUS;
    public static final ModConfigSpec.DoubleValue HYBRID_SCALE_VARIANCE;
    public static final ModConfigSpec.BooleanValue ENABLE_TINT_BLENDING;
    public static final ModConfigSpec.BooleanValue ENABLE_TAIL_GRAFTING;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> BLACKLISTED_SPECIES;

    public static final Map<String, ModConfigSpec.DoubleValue> SPECIES_GENE_WEIGHTS = new LinkedHashMap<>();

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
        defineGeneWeight("nightfury", 1.50D, "Night Fury gene strength (Strike Class dominance)");
        defineGeneWeight("skrill", 1.38D, "Skrill gene strength (Strike Class storm dominance)");
        defineGeneWeight("monstrousnightmare", 1.26D, "Monstrous Nightmare gene strength (Stoker Class alpha dominance)");
        defineGeneWeight("whisperingdeath", 1.18D, "Whispering Death gene strength (Boulder Class subterranean dominance)");
        defineGeneWeight("hideouszippleback", 1.10D, "Hideous Zippleback gene strength (Mystery Class twin-head dominance)");
        defineGeneWeight("deadlynadder", 1.00D, "Deadly Nadder gene strength (Tracker Class baseline)");
        defineGeneWeight("gronckle", 0.92D, "Gronckle gene strength (Boulder Class heavy-plate genes)");
        defineGeneWeight("speedstinger", 0.82D, "Speed Stinger gene strength (Sharp Class pack-runner genes)");
        defineGeneWeight("terribleterror", 0.68D, "Terrible Terror gene strength (recessive small-frame genes)");
        defineGeneWeight("hobgobbler", 0.58D, "Hobgobbler gene strength (most recessive small-frame genes)");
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

        SPEC = BUILDER.build();
    }

    private static void defineGeneWeight(String normalizedKey, double defaultValue, String comment) {
        SPECIES_GENE_WEIGHTS.put(normalizedKey, BUILDER
                .comment(comment)
                .defineInRange(normalizedKey, defaultValue, 0.05D, 20.0D));
    }

    private ModConfig() {}
}