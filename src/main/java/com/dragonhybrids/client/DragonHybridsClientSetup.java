package com.dragonhybrids.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

@EventBusSubscriber(modid = "dragonhybrids", bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class DragonHybridsClientSetup {

    private DragonHybridsClientSetup() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        ModLoadingContext.get().getActiveContainer().registerExtensionPoint(
                IConfigScreenFactory.class,
                ConfigurationScreen::new
        );
        NeoForge.EVENT_BUS.addListener(DragonStageHudOverlay::onRenderGuiLayer);
        NeoForge.EVENT_BUS.addListener(CompactMountHealthOverlay::onRenderGuiLayerPre);
    }
}