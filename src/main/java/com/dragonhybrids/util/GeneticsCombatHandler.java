package com.dragonhybrids.util;

import com.dragonhybrids.data.DragonGeneticsData;
import com.dragonhybrids.data.HybridAttachments;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

public final class GeneticsCombatHandler {
    private GeneticsCombatHandler() {}

    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        DamageSource source = event.getSource();
        if (source == null) return;

        Entity attacker = source.getEntity();
        if (!(attacker instanceof DragonBase dragon)) return;
        if (event.getEntity() == dragon) return;

        DragonGeneticsData genes = dragon.getData(HybridAttachments.DRAGON_GENETICS);
        if (!genes.initialized()) return;

        // Scale non-direct / projectile / fire / lightning / breath damage by Fire Power gene!
        boolean isRangedOrElemental = source.getDirectEntity() != dragon
                || source.is(DamageTypeTags.IS_FIRE)
                || source.is(DamageTypeTags.IS_LIGHTNING)
                || source.is(DamageTypeTags.IS_PROJECTILE)
                || source.is(DamageTypeTags.IS_EXPLOSION);

        if (isRangedOrElemental) {
            float mult = genes.firePowerMultiplier();
            if (Math.abs(mult - 1.0f) > 0.01f) {
                event.setAmount(event.getAmount() * mult);
            }
        }
    }
}