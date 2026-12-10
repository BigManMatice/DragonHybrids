package com.dragonhybrids.mixin;

import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import com.dragonhybrids.network.HybridNetwork;
import com.dragonhybrids.util.ApexDragonHandler;
import com.dragonhybrids.util.CaveCompanionHandler;
import com.dragonhybrids.util.HybridHelper;
import net.magister.bookofdragons.entity.ability.LightningShieldAbility;
import net.magister.bookofdragons.entity.ability.SelfImmolationAbility;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.magister.bookofdragons.entity.custom.dragon.MonstrousnightmareEntity;
import net.magister.bookofdragons.entity.custom.dragon.SkrillEntity;
import net.magister.liberanimalium.chassis.ability.FaunaAbility;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = DragonBase.class, remap = false)
public abstract class DragonBaseTickMixin {

    @Inject(method = "tickHost", at = @At("TAIL"))
    private void dragonhybrids$tickHybridAndCaveCompanion(CallbackInfo ci) {
        DragonBase self = (DragonBase) (Object) this;
        if (!self.level().isClientSide()) {
            com.dragonhybrids.util.DragonStageScalingHandler.tickStageScaling(self);
            ApexDragonHandler.tickServer(self);
        } else {
            ApexDragonHandler.tickClient(self, self.level());
        }

        HybridData data = self.getData(HybridAttachments.HYBRID_DATA);
        Level level = self.level();

        if (!level.isClientSide()) {
            CaveCompanionHandler.tickServer(self, data);
            com.dragonhybrids.util.GronckleUtilityHandler.tickServer(self, data);
            com.dragonhybrids.util.WhisperingDeathUtilityHandler.tickServer(self, data);
            com.dragonhybrids.util.DeadlynadderUtilityHandler.tickServer(self, data);
            com.dragonhybrids.util.NightmareUtilityHandler.tickServer(self, data);
            com.dragonhybrids.util.ZipplebackUtilityHandler.tickServer(self, data);
            com.dragonhybrids.util.NightFuryUtilityHandler.tickServer(self, data);
        } else {
            CaveCompanionHandler.tickClient(self, data);
        }

        int apexBit = ApexDragonHandler.isApex(self) ? 0x10 : 0;

        if (!data.isHybrid()) {
            if (!level.isClientSide() && (data.activeVisualState() & 0x10) != apexBit) {
                HybridData updated = data.withActiveVisualState((data.activeVisualState() & 0x0F) | apexBit);
                self.setData(HybridAttachments.HYBRID_DATA, updated);
                HybridNetwork.syncToTracking(self, updated);
            }
            return;
        }

        if (!level.isClientSide()) {
            if (self.tickCount <= 5 || self.tickCount % 40 == 0) {
                HybridHelper.applyInheritedBreathAndAbility(self, data);
                data = self.getData(HybridAttachments.HYBRID_DATA);
            }

            FaunaAbility ability = self.getSecondaryAbility();

            if (ability instanceof SelfImmolationAbility && ability.isActive()) {
                boolean noRiderOrTarget = self.getControllingPassenger() == null && self.engagedTarget() == null;
                if (self.isIncapacitated() || noRiderOrTarget) {
                    ability.onDeactivate(self);
                }
            }

            boolean immolationActive = ability instanceof SelfImmolationAbility act && act.isActive();
            if (self instanceof MonstrousnightmareEntity nightmare && nightmare.isSelfImmolating() != immolationActive) {
                nightmare.setSelfImmolating(immolationActive);
            }

            int desiredVisual = HybridData.VISUAL_NONE;
            if (ability != null && ability.isActive()) {
                if (immolationActive) {
                    desiredVisual = HybridData.VISUAL_IMMOLATION;
                } else if (ability instanceof LightningShieldAbility) {
                    desiredVisual = HybridData.VISUAL_LIGHTNING_SHIELD;
                }
            }
            desiredVisual |= apexBit;

            if (data.activeVisualState() != desiredVisual) {
                HybridData updated = data.withActiveVisualState(desiredVisual);
                self.setData(HybridAttachments.HYBRID_DATA, updated);
                HybridNetwork.syncToTracking(self, updated);
            }
        } else {
            if ((data.activeVisualState() & 0x0F) == HybridData.VISUAL_LIGHTNING_SHIELD && !(self instanceof SkrillEntity)) {
                spawnAuraParticles(self, level, ParticleTypes.ELECTRIC_SPARK, 4);
            }
        }
    }

    private static void spawnAuraParticles(DragonBase dragon, Level level, ParticleOptions particle, int count) {
        RandomSource rand = level.getRandom();
        double halfW = dragon.getBbWidth() * 0.55D;
        double height = dragon.getBbHeight();

        for (int i = 0; i < count; i++) {
            double px = dragon.getX() + (rand.nextDouble() * 2.0D - 1.0D) * halfW;
            double py = dragon.getY() + rand.nextDouble() * height;
            double pz = dragon.getZ() + (rand.nextDouble() * 2.0D - 1.0D) * halfW;
            double vy = 0.02D + rand.nextDouble() * 0.04D;
            level.addParticle(particle, px, py, pz, 0.0D, vy, 0.0D);
        }
    }
}