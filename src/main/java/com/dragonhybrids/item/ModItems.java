package com.dragonhybrids.item;

import com.dragonhybrids.DragonHybridsMod;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(DragonHybridsMod.MOD_ID);

    public static final DeferredItem<ScentSwabItem> SCENT_SWAB = ITEMS.register(
            "scent_swab",
            () -> new ScentSwabItem(new Item.Properties().stacksTo(64))
    );

    private ModItems() {}

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
        modEventBus.addListener(ModItems::addCreative);
    }

    private static void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES
                || event.getTabKey() == CreativeModeTabs.INGREDIENTS) {
            event.accept(SCENT_SWAB);
        }
    }
}