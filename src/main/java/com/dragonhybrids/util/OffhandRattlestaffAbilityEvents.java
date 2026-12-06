package com.dragonhybrids.util;

import com.dragonhybrids.DragonHybridsMod;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import com.dragonhybrids.item.ScentSwabItem;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

@EventBusSubscriber(modid = DragonHybridsMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class OffhandRattlestaffAbilityEvents {

    private OffhandRattlestaffAbilityEvents() {}

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        Player player = event.getEntity();
        InteractionHand hand = event.getHand();
        if (player == null) return;

        Entity target = event.getTarget();
        boolean holdingSwab = player.getItemInHand(hand).getItem() instanceof ScentSwabItem;

        // Scent Swabs work on any entity even without Shift or without a Rattle-Staff
        if (holdingSwab) {
            InteractionResult swabRes = DeadlynadderUtilityHandler.handleInteract(target, player, hand);
            if (swabRes != null && swabRes.consumesAction()) {
                event.setCancellationResult(swabRes);
                event.setCanceled(true);
                return;
            }
        }

        if (!player.isShiftKeyDown()) return;
        if (player.getOffhandItem().isEmpty()) return;

        InteractionResult dn = DeadlynadderUtilityHandler.handleInteract(target, player, hand);
        if (dn != null && dn.consumesAction()) {
            event.setCancellationResult(dn);
            event.setCanceled(true);
            return;
        }

        if (hand == InteractionHand.MAIN_HAND && !player.getMainHandItem().isEmpty()) return;

        InteractionResult wd = WhisperingDeathUtilityHandler.handleInteract(target, player, hand);
        if (wd != null && wd.consumesAction()) { event.setCancellationResult(wd); event.setCanceled(true); return; }

        InteractionResult nf = NightFuryUtilityHandler.handleInteract(target, player, hand);
        if (nf != null && nf.consumesAction()) {
            event.setCancellationResult(nf);
            event.setCanceled(true);
            return;
        }

        InteractionResult zb = ZipplebackUtilityHandler.handleInteract(target, player, hand);
        if (zb != null && zb.consumesAction()) {
            event.setCancellationResult(zb);
            event.setCanceled(true);
            return;
        }

        if (target instanceof DragonBase dragon) {
            InteractionResult nm = NightmareUtilityHandler.handleDragonInteract(dragon, player, hand);
            if (nm != null && nm.consumesAction()) {
                event.setCancellationResult(nm);
                event.setCanceled(true);
                return;
            }

            InteractionResult gr = GronckleUtilityHandler.handleDragonInteract(dragon, player, hand);
            if (gr != null && gr.consumesAction()) {
                event.setCancellationResult(gr);
                event.setCanceled(true);
                return;
            }
        }
    }
}