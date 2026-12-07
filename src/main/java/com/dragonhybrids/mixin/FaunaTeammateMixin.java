package com.dragonhybrids.mixin;

import com.dragonhybrids.util.DragonTeammateHandler;
import net.magister.liberanimalium.chassis.FaunaBase;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = FaunaBase.class, remap = false)
public abstract class FaunaTeammateMixin {

    @Inject(method = "isFriendlyTarget", at = @At("HEAD"), cancellable = true, require = 0)
    private void dragonhybrids$treatTeammateAsFriendlyTarget(Entity target, CallbackInfoReturnable<Boolean> cir) {
        if (DragonTeammateHandler.isProtectedTeammate((Entity) (Object) this, target)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "isFriendlyFire", at = @At("HEAD"), cancellable = true, require = 0)
    private static void dragonhybrids$treatTeammateAsFriendlyFire(Entity attacker, Entity target, CallbackInfoReturnable<Boolean> cir) {
        if (DragonTeammateHandler.isProtectedTeammate(attacker, target)) {
            cir.setReturnValue(true);
        }
    }
}