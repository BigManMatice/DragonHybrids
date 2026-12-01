package com.dragonhybrids.mixin;

import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import com.dragonhybrids.util.HybridHelper;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.magister.liberanimalium.chassis.FaunaBase;
import net.magister.liberanimalium.chassis.component.ranged.OmniAttackHandler;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = OmniAttackHandler.class, remap = false)
public abstract class OmniAttackHandlerMixin {

    @Shadow
    private FaunaBase body;

    @Inject(method = "setAttackId", at = @At("HEAD"), cancellable = true)
    private void dragonhybrids$lockHybridBreathAttackId(ResourceLocation incomingId, CallbackInfo ci) {
        if (!(this.body instanceof DragonBase dragon)) {
            return;
        }
        HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
        if (!data.isHybrid()) {
            return;
        }
        ResourceLocation expectedId = HybridHelper.getBreathAttackId(data.effectiveBreathSpecies());
        if (expectedId != null && !expectedId.equals(incomingId)) {
            ci.cancel();
        }
    }
}