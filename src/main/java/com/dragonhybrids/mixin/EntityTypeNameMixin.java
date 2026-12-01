package com.dragonhybrids.mixin;

import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityTypeNameMixin {

    @Inject(method = "getTypeName", at = @At("RETURN"), cancellable = true)
    private void dragonhybrids$usePortmanteauSpeciesName(CallbackInfoReturnable<Component> cir) {
        if ((Object) this instanceof DragonBase dragon) {
            HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
            if (data.isHybrid()) {
                cir.setReturnValue(Component.literal(data.hybridSpeciesName()));
            }
        }
    }
}