package com.dragonhybrids.mixin;

import com.dragonhybrids.util.CaveCompanionHandler;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
public abstract class PlayerShoulderDragonMixin {

    @Inject(method = "tick", at = @At("TAIL"))
    private void dragonhybrids$tickShoulderDragons(CallbackInfo ci) {
        CaveCompanionHandler.tickPlayerShoulderDragons((Player) (Object) this);
    }

    @Inject(method = "removeEntitiesOnShoulder", at = @At("HEAD"), cancellable = true)
    private void dragonhybrids$keepDragonOnShoulderWhenJumping(CallbackInfo ci) {
        Player self = (Player) (Object) this;
        if (CaveCompanionHandler.isShoulderDragonTag(self.getShoulderEntityLeft())
                || CaveCompanionHandler.isShoulderDragonTag(self.getShoulderEntityRight())) {
            ci.cancel();
        }
    }

    @Inject(method = "respawnEntityOnShoulder", at = @At("HEAD"))
    private void dragonhybrids$restoreSittingStateOnRespawn(CompoundTag tag, CallbackInfo ci) {
        if (CaveCompanionHandler.isShoulderDragonTag(tag)) {
            tag.putBoolean("Sitting", false);
        }
    }
}