package com.dragonhybrids.mixin;

import com.dragonhybrids.util.HybridHelper;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.magister.bookofdragons.entity.ability.SpikeBarrageAbility;
import net.magister.bookofdragons.entity.custom.dragon.DeadlynadderEntity;
import net.magister.bookofdragons.entity.projectile.SpikeProjectile;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = SpikeBarrageAbility.class, remap = false)
public abstract class SpikeBarrageAbilityMixin {

    @WrapOperation(
            method = "onActivate",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/magister/bookofdragons/entity/projectile/SpikeProjectile;setPos(Lnet/minecraft/world/phys/Vec3;)V"
            )
    )
    private void dragonhybrids$spawnSpikesFromRear(
            SpikeProjectile spike,
            Vec3 pos,
            Operation<Void> original,
            net.magister.liberanimalium.chassis.FaunaBase body
    ) {
        if (body != null && !(body instanceof DeadlynadderEntity) && HybridHelper.isHybrid(body)) {
            Vec3 look = body.getViewVector(1.0f);
            Vec3 backDir = new Vec3(-look.x, 0.0D, -look.z);
            if (backDir.lengthSqr() > 1.0E-4D) {
                backDir = backDir.normalize();
            } else {
                backDir = new Vec3(0.0D, 0.0D, -1.0D);
            }

            Vec3 rearOrigin = body.position()
                    .add(backDir.scale(body.getBbWidth() * 0.9D))
                    .add(0.0D, body.getBbHeight() * 0.55D, 0.0D);

            spike.setPos(rearOrigin.x, rearOrigin.y, rearOrigin.z);

            if (body.level() instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(
                        ParticleTypes.CRIT,
                        rearOrigin.x, rearOrigin.y, rearOrigin.z,
                        4, 0.15D, 0.12D, 0.15D, 0.05D
                );
                serverLevel.sendParticles(
                        ParticleTypes.POOF,
                        rearOrigin.x, rearOrigin.y, rearOrigin.z,
                        2, 0.12D, 0.10D, 0.12D, 0.02D
                );
            }
            return;
        }

        original.call(spike, pos);
    }
}