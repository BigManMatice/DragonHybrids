package com.dragonhybrids.client;

import com.dragonhybrids.DragonHybridsMod;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

import java.util.ArrayList;
import java.util.List;

@EventBusSubscriber(modid = DragonHybridsMod.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class NightFuryArmorBrightness {

    // Higher brightness multiplier for Night Fury armor items in inventories/item frames
    private static final float BRIGHTNESS_SCALE = 1.75f;

    private static final String[] TARGET_PATHS = {
            "nightfury_helm",
            "nightfury_chestplate",
            "nightfury_tailguard",
            "nightfury_dragon_helm",
            "nightfury_dragon_chestplate",
            "nightfury_dragon_tailguard"
    };

    private NightFuryArmorBrightness() {}

    @SubscribeEvent
    public static void onRegisterItemColors(RegisterColorHandlersEvent.Item event) {
        List<Item> matched = new ArrayList<>();
        for (String path : TARGET_PATHS) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(DragonHybridsMod.MOD_ID, path);
            BuiltInRegistries.ITEM.getOptional(id).ifPresent(matched::add);
        }
        if (matched.isEmpty()) {
            return;
        }

        int tintRgb = boostDarkPixelsTint(BRIGHTNESS_SCALE);
        event.register((stack, tintIndex) -> tintIndex == 0 ? tintRgb : -1, matched.toArray(new Item[0]));
    }

    private static int boostDarkPixelsTint(float scale) {
        float extra = Math.max(0.0f, scale - 1.0f);
        int r = Math.min(255, Math.round(240.0f + extra * 18.0f));
        int g = Math.min(255, Math.round(246.0f + extra * 14.0f));
        int b = Math.min(255, 255);
        return (0xFF << 24) | (r << 16) | (g << 8) | b;
    }
}