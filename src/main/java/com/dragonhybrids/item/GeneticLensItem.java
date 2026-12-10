package com.dragonhybrids.item;

import com.dragonhybrids.network.OpenDragonGeneticsScreenPayload;
import com.dragonhybrids.util.HybridHelper;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

public class GeneticLensItem extends Item {
    public GeneticLensItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand usedHand) {
        if (target instanceof DragonBase dragon) {
            if (!player.level().isClientSide() && player instanceof ServerPlayer serverPlayer && player.level() instanceof ServerLevel serverLevel) {
                openInspector(serverPlayer, serverLevel, dragon);
            }
            return InteractionResult.sidedSuccess(player.level().isClientSide());
        }
        return InteractionResult.PASS;
    }

    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        Player player = event.getEntity();
        Entity target = event.getTarget();
        if (!(target instanceof DragonBase dragon)) return;
        ItemStack held = player.getItemInHand(event.getHand());
        if (!(held.getItem() instanceof GeneticLensItem)) return;

        if (!player.level().isClientSide() && player instanceof ServerPlayer serverPlayer && player.level() instanceof ServerLevel serverLevel) {
            openInspector(serverPlayer, serverLevel, dragon);
        }
        event.setCancellationResult(InteractionResult.sidedSuccess(player.level().isClientSide()));
        event.setCanceled(true);
    }

    public static void openInspector(ServerPlayer player, ServerLevel level, DragonBase dragon) {
        OpenDragonGeneticsScreenPayload payload = HybridHelper.buildGeneticsSnapshot(level, dragon);
        PacketDistributor.sendToPlayer(player, payload);
        level.playSound(null, dragon.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.7F, 1.35F);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Right-click any dragon to inspect its full").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("genetic alleles, HP, bite, fire power, armor & carriers.").withStyle(ChatFormatting.AQUA));
    }
}