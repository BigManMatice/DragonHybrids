package com.dragonhybrids.mixin;

import com.dragonhybrids.util.GronckleUtilityHandler;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = DragonBase.class, remap = false)
public abstract class DragonBaseInteractMixin {

    @Inject(method = "mobInteract", at = @At("HEAD"), cancellable = true)
    private void dragonhybrids$handleGronckleInteract(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        DragonBase self = (DragonBase) (Object) this;
        InteractionResult result = GronckleUtilityHandler.handleDragonInteract(self, player, hand);
        if (result != null) {
            cir.setReturnValue(result);
        }
    }
}