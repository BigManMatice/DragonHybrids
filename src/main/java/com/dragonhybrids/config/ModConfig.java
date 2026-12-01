package com.dragonhybrids.config;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

public final class ModConfig {
    public static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.BooleanValue ENABLE_CROSS_BREEDING;
    public static final ModConfigSpec.BooleanValue ALLOW_HYBRID_OFFSPRING_TO_BREED;
    public static final ModConfigSpec.DoubleValue MOTHER_SPECIES_WEIGHT;
    public static final ModConfigSpec.DoubleValue HYBRID_STAT_BONUS;
    public static final ModConfigSpec.DoubleValue HYBRID_SCALE_VARIANCE;
    public static final ModConfigSpec.BooleanValue ENABLE_TINT_BLENDING;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> BLACKLISTED_SPECIES;

    static {
        BUILDER.push("breeding");
        ENABLE_CROSS_BREEDING = BUILDER
                .comment("Allow cross-species breeding between different Book of Dragons species via DragonBond.")
                .define("enableCrossBreeding", true);
        ALLOW_HYBRID_OFFSPRING_TO_BREED = BUILDER
                .comment("Allow dragons that are already hybrids to produce second-generation hybrids.")
                .define("allowHybridOffspringToBreed", true);
        MOTHER_SPECIES_WEIGHT = BUILDER
                .comment("Probability (0.0 to 1.0) that the hybrid egg inherits the mother's base EntityType/species.")
                .defineInRange("motherSpeciesWeight", 0.50D, 0.0D, 1.0D);
        BLACKLISTED_SPECIES = BUILDER
                .comment("List of entity IDs (e.g. 'bookofdragons:some_dragon') excluded from cross-species breeding.")
                .defineListAllowEmpty("blacklistedSpecies", List.of(), obj -> obj instanceof String);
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
        BUILDER.pop();

        SPEC = BUILDER.build();
    }

    private ModConfig() {}
}
