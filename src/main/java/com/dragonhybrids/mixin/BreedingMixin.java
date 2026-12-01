package com.dragonhybrids.mixin;

import com.dragonhybrids.DragonHybridsMod;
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

    /**
     * Unlocks the same-species gate inside Breeding.lambda$tick$0(DragonBase self, DragonBase candidate)
     * so opposite-sex dragons of different species enter courtship, pathfind together, and lay eggs.
     * Bytecode: ordinal 0 is candidate.getType(), ordinal 1 is self.getType().
     */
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

    /**
     * Redirects the partner type check in Breeding.force(DragonBase, DragonBase)
     * so cross-species pairs pass DragonBond's force-breed command check.
     */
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

    /**
     * Captures both parents entering Breeding.layEgg so the DragonEgg creation redirect
     * knows both parent species and genotypes.
     */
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

    /**
     * Intercepts DragonEgg.create(Level, String) inside Breeding.layEgg to pick the
     * offspring species and stamp hybrid parent species IDs into the egg's persistent NBT.
     */
    @Redirect(
            method = "layEgg",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/dragonbond/egg/DragonEgg;create(Lnet/minecraft/world/level/Level;Ljava/lang/String;)Lnet/dragonbond/egg/DragonEgg;"
            )
    )
    private static DragonEgg dragonhybrids$createHybridEgg(Level level, String originalSpeciesKey) {
        DragonBase p1 = DRAGONHYBRIDS_PARENT_A.get();
        DragonBase p2 = DRAGONHYBRIDS_PARENT_B.get();

        if (p1 != null && p2 != null && HybridHelper.isCrossSpeciesPair(p1, p2) && HybridHelper.canCrossBreed(p1, p2)) {
            DragonBase mother = HybridHelper.resolveMother(p1, p2);
            DragonBase father = HybridHelper.resolveFather(p1, p2);

            EntityType<?> chosenType = HybridHelper.chooseOffspringType(mother, father, level.getRandom());
            String resolvedKey = BuiltInRegistries.ENTITY_TYPE.getKey(chosenType).toString();
            String motherKey = HybridHelper.getSpeciesKey(mother);
            String fatherKey = HybridHelper.getSpeciesKey(father);
            int generation = HybridHelper.computeNextGeneration(mother, father);

            DRAGONHYBRIDS_RESOLVED_SPECIES.set(resolvedKey);

            DragonEgg egg = DragonEgg.create(level, resolvedKey);
            if (egg != null) {
                CompoundTag persistent = egg.getPersistentData();
                HybridHelper.writeEggHybridTag(persistent, motherKey, fatherKey, resolvedKey, generation);
                DragonHybridsMod.LOGGER.info("Created hybrid egg: {} x {} -> {} (Gen {})",
                        motherKey, fatherKey, resolvedKey, generation);
            }
            return egg;
        }

        return DragonEgg.create(level, originalSpeciesKey);
    }

    /**
     * Ensures DragonEgg.setParents receives the resolved offspring species ID rather than always
     * defaulting to parent1.speciesId().
     */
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