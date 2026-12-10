package com.dragonhybrids.mixin;

import com.dragonhybrids.DragonHybridsMod;
import com.dragonhybrids.data.DragonGeneticsData;
import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import com.dragonhybrids.util.ApexDragonHandler;
import com.dragonhybrids.util.HybridHelper;
import net.dragonbond.egg.DragonEgg;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = DragonEgg.class, remap = false)
public abstract class DragonEggMixin {

    @Redirect(
            method = "*",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ServerLevel;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"
            ),
            require = 0
    )
    private boolean dragonhybrids$transferGeneticsAndHybridLineageOnHatch(ServerLevel level, Entity spawnedEntity) {
        DragonEgg self = (DragonEgg) (Object) this;
        CompoundTag persistent = self.getPersistentData();

        if (spawnedEntity instanceof DragonBase dragon) {
            if (persistent.contains(HybridHelper.NBT_GENETICS_ROOT)) {
                DragonGeneticsData genes = DragonGeneticsData.fromTag(persistent.getCompound(HybridHelper.NBT_GENETICS_ROOT));
                if (genes.initialized()) {
                    dragon.setData(HybridAttachments.DRAGON_GENETICS, genes);
                    HybridHelper.applyGeneticAttributes(dragon);
                    DragonHybridsMod.LOGGER.info("Hatched dragon {} with Gen {} genetics (Grade {})",
                            dragon.getUUID(), genes.generation(), genes.bloodlineGrade());
                }
            } else {
                HybridHelper.applyGeneticAttributes(dragon);
            }

            if (persistent.contains(HybridHelper.NBT_HYBRID_ROOT)) {
                CompoundTag hybridTag = persistent.getCompound(HybridHelper.NBT_HYBRID_ROOT);
                String motherSpecies = hybridTag.getString(HybridHelper.NBT_MOTHER_SPECIES);
                String fatherSpecies = hybridTag.getString(HybridHelper.NBT_FATHER_SPECIES);
                String resolvedSpecies = hybridTag.getString(HybridHelper.NBT_RESOLVED_SPECIES);
                String forcedBreath = hybridTag.getString("BreathSpecies");
                String forcedAbility = hybridTag.getString("AbilitySpecies");
                int generation = Math.max(1, hybridTag.getInt(HybridHelper.NBT_GENERATION));

                HybridData data = HybridHelper.createHybridData(
                        motherSpecies,
                        fatherSpecies,
                        resolvedSpecies,
                        forcedBreath,
                        forcedAbility,
                        generation,
                        level.getRandom()
                );
                HybridHelper.applyHybridTraits(dragon, data);

                DragonHybridsMod.LOGGER.info("Hatched hybrid dragon {} ({})",
                        dragon.getUUID(), data.displayLineage());
            }

            ApexDragonHandler.rollApexOnHatch(dragon, persistent, level.getRandom());
        }

        return level.addFreshEntity(spawnedEntity);
    }
}