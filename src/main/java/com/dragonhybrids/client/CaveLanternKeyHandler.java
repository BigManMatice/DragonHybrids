package com.dragonhybrids.client;

import com.dragonhybrids.DragonHybridsMod;
import com.dragonhybrids.network.ToggleCaveLanternPayload;
import com.mojang.blaze3d.platform.InputConstants;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class CaveLanternKeyHandler {
    public static final KeyMapping GRONCKLE_BORE_KEY = new KeyMapping("key.dragonhybrids.gronckle_bore", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, "key.categories.dragonhybrids");
    public static final KeyMapping CAVE_LANTERN_KEY = new KeyMapping(
            "key.dragonhybrids.cave_lantern",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_V,
            "key.categories.dragonhybrids"
    );

    private CaveLanternKeyHandler() {}

    @EventBusSubscriber(modid = DragonHybridsMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBusEvents {
        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent event) {
            event.register(CAVE_LANTERN_KEY);
            event.register(GRONCKLE_BORE_KEY);
        }
    }

    @EventBusSubscriber(modid = DragonHybridsMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
    public static final class GameBusEvents {
        @SubscribeEvent
        public static void onClientTick(ClientTickEvent.Post event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null) return;

            while (GRONCKLE_BORE_KEY.consumeClick()) { int targetId = -1; if (mc.player.getVehicle() instanceof DragonBase ridden) { targetId = ridden.getId(); } else if (mc.hitResult instanceof EntityHitResult ehr && ehr.getEntity() instanceof DragonBase looked) { targetId = looked.getId(); } PacketDistributor.sendToServer(new com.dragonhybrids.network.ToggleGronckleBorePayload(targetId)); }
            while (CAVE_LANTERN_KEY.consumeClick()) {
                int targetId = -1;
                if (mc.hitResult instanceof EntityHitResult ehr && ehr.getEntity() instanceof DragonBase dragon) {
                    targetId = dragon.getId();
                }
                boolean sneakPerch = mc.player.isShiftKeyDown();
                PacketDistributor.sendToServer(new ToggleCaveLanternPayload(targetId, sneakPerch));
            }
        }
    }
}
