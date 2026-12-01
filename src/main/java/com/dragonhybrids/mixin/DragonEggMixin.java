package com.dragonhybrids.mixin;

import com.dragonhybrids.DragonHybridsMod;
import com.dragonhybrids.data.HybridData;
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

    /**
     * When DragonEgg spawns the hatched dragon into the ServerLevel via addFreshEntity,
     * propagate any hybrid parent lineage stored on the egg onto the DragonBase entity.
     */
    @Redirect(
            method = "*",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ServerLevel;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"
            ),
            require = 0
    )
    private boolean dragonhybrids$transferHybridLineageOnHatch(ServerLevel level, Entity spawnedEntity) {
        DragonEgg self = (DragonEgg) (Object) this;
        CompoundTag persistent = self.getPersistentData();

        if (spawnedEntity instanceof DragonBase dragon && persistent.contains(HybridHelper.NBT_HYBRID_ROOT)) {
            CompoundTag hybridTag = persistent.getCompound(HybridHelper.NBT_HYBRID_ROOT);
            String motherSpecies = hybridTag.getString(HybridHelper.NBT_MOTHER_SPECIES);
            String fatherSpecies = hybridTag.getString(HybridHelper.NBT_FATHER_SPECIES);
            String resolvedSpecies = hybridTag.getString(HybridHelper.NBT_RESOLVED_SPECIES);
            int generation = Math.max(1, hybridTag.getInt(HybridHelper.NBT_GENERATION));

            HybridData data = HybridHelper.createHybridData(
                    motherSpecies,
                    fatherSpecies,
                    resolvedSpecies,
                    generation,
                    level.getRandom()
            );
            HybridHelper.applyHybridTraits(dragon, data);

            DragonHybridsMod.LOGGER.info("Hatched hybrid dragon {} ({})",
                    dragon.getUUID(), data.displayLineage());
        }

        return level.addFreshEntity(spawnedEntity);
    }
}
