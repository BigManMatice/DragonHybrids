package com.dragonhybrids.mixin;

import com.dragonhybrids.DragonHybridsMod;
import com.dragonhybrids.data.DragonGeneticsData;
import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import com.dragonhybrids.util.HybridHelper;
import net.dragonbond.breed.Breeding;
import net.dragonbond.data.DragonBondData;
import net.dragonbond.egg.DragonEgg;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.magister.liberanimalium.genetics.Genotype;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

@Mixin(value = Breeding.class, remap = false)
public abstract class BreedingMixin {

    @Unique
    private static final ThreadLocal<DragonBase> DRAGONHYBRIDS_PARENT_A = new ThreadLocal<>();

    @Unique
    private static final ThreadLocal<DragonBase> DRAGONHYBRIDS_PARENT_B = new ThreadLocal<>();

    @Unique
    private static final ThreadLocal<String> DRAGONHYBRIDS_RESOLVED_SPECIES = new ThreadLocal<>();

    @Redirect(
            method = "lambda$tick$0",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/magister/bookofdragons/entity/base/dragon/DragonBase;getType()Lnet/minecraft/world/entity/EntityType;",
                    ordinal = 0
            )
    )
    private static EntityType<?> dragonhybrids$allowCrossSpeciesTick(DragonBase candidate, DragonBase self, DragonBase sameCandidate) {
        if (HybridHelper.canCrossBreed(self, candidate)) {
            return self.getType();
        }
        return candidate.getType();
    }

    @Redirect(
            method = "force",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/magister/bookofdragons/entity/base/dragon/DragonBase;getType()Lnet/minecraft/world/entity/EntityType;",
                    ordinal = 1
            )
    )
    private static EntityType<?> dragonhybrids$allowCrossSpeciesForce(DragonBase other, DragonBase a, DragonBase b) {
        if (HybridHelper.canCrossBreed(a, b)) {
            return a.getType();
        }
        return other.getType();
    }

    @Inject(method = "layEgg", at = @At("HEAD"))
    private static void dragonhybrids$captureParents(
            ServerLevel level,
            DragonBase parent1,
            DragonBondData.Bond bond1,
            DragonBase parent2,
            DragonBondData.Bond bond2,
            CallbackInfoReturnable<?> cir
    ) {
        DRAGONHYBRIDS_PARENT_A.set(parent1);
        DRAGONHYBRIDS_PARENT_B.set(parent2);
        DRAGONHYBRIDS_RESOLVED_SPECIES.remove();
    }

    @Inject(method = "layEgg", at = @At("RETURN"))
    private static void dragonhybrids$clearParents(
            ServerLevel level,
            DragonBase parent1,
            DragonBondData.Bond bond1,
            DragonBase parent2,
            DragonBondData.Bond bond2,
            CallbackInfoReturnable<?> cir
    ) {
        DRAGONHYBRIDS_PARENT_A.remove();
        DRAGONHYBRIDS_PARENT_B.remove();
        DRAGONHYBRIDS_RESOLVED_SPECIES.remove();
    }

    @Redirect(
            method = "layEgg",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/dragonbond/egg/DragonEgg;create(Lnet/minecraft/world/level/Level;Ljava/lang/String;)Lnet/dragonbond/egg/DragonEgg;"
            )
    )
    private static DragonEgg dragonhybrids$createGeneticEgg(Level level, String originalSpeciesKey) {
        DragonBase p1 = DRAGONHYBRIDS_PARENT_A.get();
        DragonBase p2 = DRAGONHYBRIDS_PARENT_B.get();

        if (p1 != null && p2 != null) {
            DragonBase mother = HybridHelper.resolveMother(p1, p2);
            DragonBase father = HybridHelper.resolveFather(p1, p2);

            DragonGeneticsData motherGenes = HybridHelper.ensureGenetics(mother);
            DragonGeneticsData fatherGenes = HybridHelper.ensureGenetics(father);

            String motherKey = HybridHelper.getSpeciesKey(mother);
            String fatherKey = HybridHelper.getSpeciesKey(father);
            HybridData mHybrid = mother.getData(HybridAttachments.HYBRID_DATA);
            HybridData fHybrid = father.getData(HybridAttachments.HYBRID_DATA);

            String mBreath = mHybrid.isHybrid() ? mHybrid.effectiveBreathSpecies() : motherKey;
            String fBreath = fHybrid.isHybrid() ? fHybrid.effectiveBreathSpecies() : fatherKey;
            String mAbility = mHybrid.isHybrid() ? mHybrid.effectiveAbilitySpecies() : motherKey;
            String fAbility = fHybrid.isHybrid() ? fHybrid.effectiveAbilitySpecies() : fatherKey;

            boolean cross = HybridHelper.isCrossSpeciesPair(p1, p2) && HybridHelper.canCrossBreed(p1, p2);
            String resolvedKey = originalSpeciesKey;
            if (cross) {
                EntityType<?> chosenType = HybridHelper.chooseOffspringType(mother, father, level.getRandom());
                resolvedKey = BuiltInRegistries.ENTITY_TYPE.getKey(chosenType).toString();
            }

            String resolvedBreath = HybridHelper.rollTraitWithRecessives(
                    mBreath, fBreath, motherGenes.recessiveBreath(), fatherGenes.recessiveBreath(), level.getRandom());
            String resolvedAbility = HybridHelper.rollTraitWithRecessives(
                    mAbility, fAbility, motherGenes.recessiveAbility(), fatherGenes.recessiveAbility(), level.getRandom());

            String motherName = mother.hasCustomName() && mother.getCustomName() != null
                    ? mother.getCustomName().getString()
                    : (mHybrid.isHybrid() ? mHybrid.hybridSpeciesName() : HybridData.shortName(motherKey));
            String fatherName = father.hasCustomName() && father.getCustomName() != null
                    ? father.getCustomName().getString()
                    : (fHybrid.isHybrid() ? fHybrid.hybridSpeciesName() : HybridData.shortName(fatherKey));

            DragonGeneticsData childGenes = DragonGeneticsData.inheritFromParents(
                    motherGenes, mother.getUUID(), motherName, motherKey, mBreath, mAbility,
                    fatherGenes, father.getUUID(), fatherName, fatherKey, fBreath, fAbility,
                    resolvedKey, resolvedBreath, resolvedAbility, level.getRandom()
            );

            DRAGONHYBRIDS_RESOLVED_SPECIES.set(resolvedKey);
            DragonEgg egg = DragonEgg.create(level, resolvedKey);
            if (egg != null) {
                CompoundTag persistent = egg.getPersistentData();
                persistent.put(HybridHelper.NBT_GENETICS_ROOT, childGenes.toTag());

                // Also store hybrid data if cross-species OR if recessive trait expressed
                boolean recessiveExpressed = !HybridData.rawPath(resolvedBreath).replace("_", "").equals(HybridData.rawPath(resolvedKey).replace("_", ""))
                        || !HybridData.rawPath(resolvedAbility).replace("_", "").equals(HybridData.rawPath(resolvedKey).replace("_", ""));

                if (cross || recessiveExpressed) {
                    int generation = childGenes.generation();
                    if (com.dragonhybrids.util.ApexDragonHandler.isApex(DRAGONHYBRIDS_PARENT_A.get()) || com.dragonhybrids.util.ApexDragonHandler.isApex(DRAGONHYBRIDS_PARENT_B.get())) { egg.getPersistentData().putBoolean(com.dragonhybrids.util.ApexDragonHandler.NBT_PARENT_APEX, true); }
        HybridHelper.writeEggHybridTag(persistent, motherKey, fatherKey, resolvedKey, generation);
                    CompoundTag hTag = persistent.getCompound(HybridHelper.NBT_HYBRID_ROOT);
                    hTag.putString("BreathSpecies", resolvedBreath);
                    hTag.putString("AbilitySpecies", resolvedAbility);
                    DragonHybridsMod.LOGGER.info("Created genetic/hybrid egg: {} x {} -> {} (Gen {}, Grade {})",
                            motherKey, fatherKey, resolvedKey, generation, childGenes.bloodlineGrade());
                } else {
                    DragonHybridsMod.LOGGER.info("Created purebred genetic egg: {} (Gen {}, Grade {})",
                            resolvedKey, childGenes.generation(), childGenes.bloodlineGrade());
                }
            }
            return egg;
        }

        return DragonEgg.create(level, originalSpeciesKey);
    }

    @Redirect(
            method = "layEgg",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/dragonbond/egg/DragonEgg;setParents(Lnet/magister/liberanimalium/genetics/Genotype;Lnet/magister/liberanimalium/genetics/Genotype;Ljava/lang/String;Lnet/minecraft/nbt/CompoundTag;Ljava/util/UUID;)V"
            )
    )
    private static void dragonhybrids$setHybridEggParents(
            DragonEgg egg,
            Genotype g1,
            Genotype g2,
            String speciesId,
            CompoundTag lineage,
            UUID ownerUuid
    ) {
        String resolved = DRAGONHYBRIDS_RESOLVED_SPECIES.get();
        String finalSpecies = (resolved != null && !resolved.isEmpty()) ? resolved : speciesId;
        egg.setParents(g1, g2, finalSpecies, lineage, ownerUuid);
    }
}