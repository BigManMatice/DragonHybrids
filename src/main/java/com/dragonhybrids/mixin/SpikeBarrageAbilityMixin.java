package com.dragonhybrids.mixin;

import com.dragonhybrids.data.HybridData;
import com.dragonhybrids.util.HybridHelper;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.magister.bookofdragons.entity.ability.SpikeBarrageAbility;
import net.magister.bookofdragons.entity.custom.dragon.DeadlynadderEntity;
import net.magister.bookofdragons.entity.projectile.SpikeProjectile;
import net.magister.liberanimalium.chassis.FaunaBase;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = SpikeBarrageAbility.class, remap = false)
public abstract class SpikeBarrageAbilityMixin {

    @Unique
    private static final ThreadLocal<FaunaBase> DRAGONHYBRIDS_ACTIVATING_BODY = new ThreadLocal<>();

    @Unique
    private static final ThreadLocal<Integer> DRAGONHYBRIDS_SPIKE_INDEX = ThreadLocal.withInitial(() -> 0);

    @Inject(method = "onActivate", at = @At("HEAD"))
    private void dragonhybrids$captureActivatingBody(FaunaBase body, Player player, CallbackInfo ci) {
        DRAGONHYBRIDS_ACTIVATING_BODY.set(body);
        DRAGONHYBRIDS_SPIKE_INDEX.set(0);
    }

    @Inject(method = "onActivate", at = @At("RETURN"))
    private void dragonhybrids$clearActivatingBody(FaunaBase body, Player player, CallbackInfo ci) {
        DRAGONHYBRIDS_ACTIVATING_BODY.remove();
        DRAGONHYBRIDS_SPIKE_INDEX.remove();
    }

    /**
     * Maps the hardcoded "animation.deadlynadder.tailshot" clip to a valid species animation
     * on non-Deadly Nadder hybrids so the dragon physically animates during the spike volley.
     */
    @Inject(method = "getActivationAnimation", at = @At("HEAD"), cancellable = true)
    private void dragonhybrids$mapActivationAnimation(CallbackInfoReturnable<String> cir) {
        FaunaBase body = DRAGONHYBRIDS_ACTIVATING_BODY.get();
        if (body != null && !(body instanceof DeadlynadderEntity) && HybridHelper.isHybrid(body)) {
            String species = HybridData.rawPath(body.speciesId()).replace("_", "");
            if (!species.isEmpty()) {
                cir.setReturnValue("animation." + species + ".bite");
            }
        }
    }

    /**
     * Repositions and fans out spikes cleanly from the host dragon's rear tail tip
     * on non-Deadly Nadder hybrids, with tail-whip audio and particle feedback.
     */
    @WrapOperation(
            method = "onActivate",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/magister/bookofdragons/entity/projectile/SpikeProjectile;setPos(Lnet/minecraft/world/phys/Vec3;)V"
            )
    )
    private void dragonhybrids$launchSpikesFromRearTailTip(
            SpikeProjectile spike,
            Vec3 pos,
            Operation<Void> original,
            FaunaBase body
    ) {
        if (body != null && !(body instanceof DeadlynadderEntity) && HybridHelper.isHybrid(body)) {
            int spikeIdx = DRAGONHYBRIDS_SPIKE_INDEX.get();
            DRAGONHYBRIDS_SPIKE_INDEX.set(spikeIdx + 1);

            Vec3 look = body.getViewVector(1.0f);
            Vec3 backDir = new Vec3(-look.x, 0.0D, -look.z);
            if (backDir.lengthSqr() > 1.0E-4D) {
                backDir = backDir.normalize();
            } else {
                backDir = new Vec3(0.0D, 0.0D, -1.0D);
            }
            Vec3 sideDir = new Vec3(-backDir.z, 0.0D, backDir.x);

            double fanSpread = (spikeIdx - 2) * 0.16D;
            Vec3 tailOrigin = body.position()
                    .add(backDir.scale(body.getBbWidth() * 0.95D))
                    .add(sideDir.scale(fanSpread))
                    .add(0.0D, body.getBbHeight() * 0.55D + ((spikeIdx % 2 == 0) ? 0.08D : -0.04D), 0.0D);

            spike.setPos(tailOrigin.x, tailOrigin.y, tailOrigin.z);

            if (spikeIdx == 0 && body.level() instanceof ServerLevel serverLevel) {
                serverLevel.playSound(
                        null,
                        tailOrigin.x, tailOrigin.y, tailOrigin.z,
                        SoundEvents.PLAYER_ATTACK_SWEEP,
                        SoundSource.NEUTRAL,
                        1.0f,
                        1.25f
                );
                serverLevel.sendParticles(
                        ParticleTypes.CRIT,
                        tailOrigin.x, tailOrigin.y, tailOrigin.z,
                        10, 0.22D, 0.16D, 0.22D, 0.08D
                );
                serverLevel.sendParticles(
                        ParticleTypes.CLOUD,
                        tailOrigin.x, tailOrigin.y, tailOrigin.z,
                        5, 0.18D, 0.12D, 0.18D, 0.03D
                );
            }
            return;
        }

        original.call(spike, pos);
    }
}