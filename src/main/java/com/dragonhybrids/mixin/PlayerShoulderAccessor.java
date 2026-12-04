package com.dragonhybrids.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Player.class)
public interface PlayerShoulderAccessor {
    @Invoker("setShoulderEntityLeft")
    void dragonhybrids$setShoulderEntityLeft(CompoundTag tag);

    @Invoker("setShoulderEntityRight")
    void dragonhybrids$setShoulderEntityRight(CompoundTag tag);
}