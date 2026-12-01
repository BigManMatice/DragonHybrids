package com.dragonhybrids.util;

import com.dragonhybrids.config.ModConfig;
import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import com.dragonhybrids.network.HybridNetwork;
import net.dragonbond.gender.Gender;
import net.dragonbond.gender.Genders;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.List;
import java.util.Objects;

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
        // Require opposite genders using DragonBond's native Genders helper
        return Genders.opposite(a, b);
    }

    public static boolean isCrossSpeciesPair(DragonBase a, DragonBase b) {
        if (a == null || b == null) {
            return false;
        }
        if (a.getType() != b.getType()) {
            return true;
        }
        // Also treat as hybrid cross if either parent already carries a different hybrid lineage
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

    public static EntityType<?> chooseOffspringType(DragonBase mother, DragonBase father, RandomSource random) {
        double motherWeight = ModConfig.MOTHER_SPECIES_WEIGHT.get();
        return random.nextDouble() < motherWeight ? mother.getType() : father.getType();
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

    public static HybridData createHybridData(String motherSpecies, String fatherSpecies, String resolvedSpecies, int generation, RandomSource random) {
        double variance = ModConfig.HYBRID_SCALE_VARIANCE.get();
        float scale = 1.0f + (float) ((random.nextDouble() * 2.0 - 1.0) * variance);
        int rgb = computeSpeciesTintRgb(motherSpecies, fatherSpecies);
        return new HybridData(true, motherSpecies, fatherSpecies, resolvedSpecies, generation, scale, rgb);
    }

    public static int computeSpeciesTintRgb(String motherSpecies, String fatherSpecies) {
        int hashA = Objects.hashCode(motherSpecies);
        int hashB = Objects.hashCode(fatherSpecies);
        int r = (((hashA >> 16) & 0xFF) + ((hashB >> 16) & 0xFF)) / 2;
        int g = (((hashA >> 8) & 0xFF) + ((hashB >> 8) & 0xFF)) / 2;
        int b = ((hashA & 0xFF) + (hashB & 0xFF)) / 2;
        // Keep tint subtle so native Book of Dragons textures remain vivid
        r = 192 + (r / 4);
        g = 192 + (g / 4);
        b = 192 + (b / 4);
        return (r << 16) | (g << 8) | b;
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
