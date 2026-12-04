package com.dragonhybrids.mixin;

import com.dragonhybrids.util.GronckleUtilityHandler;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.magister.bookofdragons.item.custom.RattlestaffItem;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = RattlestaffItem.class, remap = false)
public abstract class RattlestaffBoreMixin {

    @Inject(method = "interactLivingEntity", at = @At("HEAD"), cancellable = true)
    private void dragonhybrids$cycleGronckleBoreWithRattlestaff(
            ItemStack stack,
            Player player,
            LivingEntity target,
            InteractionHand hand,
            CallbackInfoReturnable<InteractionResult> cir
    ) {
        if (hand != InteractionHand.MAIN_HAND) return;
        if (!player.isShiftKeyDown()) return;
        if (!(target instanceof DragonBase dragon)) return;

        InteractionResult result = GronckleUtilityHandler.handleRattlestaffCycle(dragon, player);
        if (result != null) {
            cir.setReturnValue(result);
        }
    }
}