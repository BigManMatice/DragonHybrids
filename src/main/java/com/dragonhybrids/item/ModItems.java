package com.dragonhybrids.item;

import com.dragonhybrids.DragonHybridsMod;
import com.dragonhybrids.data.DragonArmorData;
import com.dragonhybrids.registry.DragonFeederRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;

public final class ModItems {

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(DragonHybridsMod.MOD_ID);
    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, DragonHybridsMod.MOD_ID);

    public static final List<DeferredItem<DragonScaleArmorItem>> ALL_SPECIES_ARMOR = new ArrayList<>();

    public static final DeferredItem<GeneticLensItem> GENETIC_LENS = ITEMS.register(
            "genetic_lens",
            () -> new GeneticLensItem(new Item.Properties().stacksTo(1))
    );

    public static final DeferredItem<Item> HEATED_SCALE_CORE = ITEMS.register(
            "heated_scale_core",
            () -> new Item(new Item.Properties().stacksTo(16).fireResistant())
    );
    public static final DeferredItem<Item> PRESSED_DRAGON_HELM_PLATE = ITEMS.register(
            "pressed_dragon_helm_plate",
            () -> new Item(new Item.Properties().stacksTo(16).fireResistant())
    );
    public static final DeferredItem<Item> PRESSED_DRAGON_CHEST_PLATE = ITEMS.register(
            "pressed_dragon_chest_plate",
            () -> new Item(new Item.Properties().stacksTo(16).fireResistant())
    );
    public static final DeferredItem<Item> PRESSED_DRAGON_TAIL_PLATE = ITEMS.register(
            "pressed_dragon_tail_plate",
            () -> new Item(new Item.Properties().stacksTo(16).fireResistant())
    );
    public static final DeferredItem<ScentSwabItem> SCENT_SWAB = ITEMS.register(
            "scent_swab",
            () -> new ScentSwabItem(new Item.Properties().stacksTo(64))
    );

    public static final DeferredItem<DragonScaleArmorItem> DRAGON_SCALE_HELM = ITEMS.register(
            "dragon_scale_helm",
            () -> new DragonScaleArmorItem(DragonScaleArmorItem.Slot.HEAD, new Item.Properties().stacksTo(1).fireResistant())
    );
    public static final DeferredItem<DragonScaleArmorItem> DRAGON_SCALE_CHESTPLATE = ITEMS.register(
            "dragon_scale_chestplate",
            () -> new DragonScaleArmorItem(DragonScaleArmorItem.Slot.CHEST, new Item.Properties().stacksTo(1).fireResistant())
    );
    public static final DeferredItem<DragonScaleArmorItem> DRAGON_SCALE_TAILGUARD = ITEMS.register(
            "dragon_scale_tailguard",
            () -> new DragonScaleArmorItem(DragonScaleArmorItem.Slot.TAIL, new Item.Properties().stacksTo(1).fireResistant())
    );

    public static final DeferredItem<DragonScaleArmorItem> NIGHTFURY_HELM = registerArmor("nightfury_dragon_helm", DragonScaleArmorItem.Slot.HEAD, "nightfury", "Night Fury Scales + Echo Shard");
    public static final DeferredItem<DragonScaleArmorItem> NIGHTFURY_CHEST = registerArmor("nightfury_dragon_chestplate", DragonScaleArmorItem.Slot.CHEST, "nightfury", "Night Fury Scales + Echo Shard");
    public static final DeferredItem<DragonScaleArmorItem> NIGHTFURY_TAIL = registerArmor("nightfury_dragon_tailguard", DragonScaleArmorItem.Slot.TAIL, "nightfury", "Night Fury Scales + Echo Shard");

    public static final DeferredItem<DragonScaleArmorItem> NIGHTMARE_HELM = registerArmor("monstrousnightmare_dragon_helm", DragonScaleArmorItem.Slot.HEAD, "monstrousnightmare", "Nightmare Scales + Magma Cream");
    public static final DeferredItem<DragonScaleArmorItem> NIGHTMARE_CHEST = registerArmor("monstrousnightmare_dragon_chestplate", DragonScaleArmorItem.Slot.CHEST, "monstrousnightmare", "Nightmare Scales + Magma Cream");
    public static final DeferredItem<DragonScaleArmorItem> NIGHTMARE_TAIL = registerArmor("monstrousnightmare_dragon_tailguard", DragonScaleArmorItem.Slot.TAIL, "monstrousnightmare", "Nightmare Scales + Magma Cream");

    public static final DeferredItem<DragonScaleArmorItem> NADDER_HELM = registerArmor("deadlynadder_dragon_helm", DragonScaleArmorItem.Slot.HEAD, "deadlynadder", "Nadder Scales + Prismarine Shard");
    public static final DeferredItem<DragonScaleArmorItem> NADDER_CHEST = registerArmor("deadlynadder_dragon_chestplate", DragonScaleArmorItem.Slot.CHEST, "deadlynadder", "Nadder Scales + Prismarine Shard");
    public static final DeferredItem<DragonScaleArmorItem> NADDER_TAIL = registerArmor("deadlynadder_dragon_tailguard", DragonScaleArmorItem.Slot.TAIL, "deadlynadder", "Nadder Scales + Prismarine Shard");

    public static final DeferredItem<DragonScaleArmorItem> GRONCKLE_HELM = registerArmor("gronckle_dragon_helm", DragonScaleArmorItem.Slot.HEAD, "gronckle", "Gronckle Scales + Gronckle Iron");
    public static final DeferredItem<DragonScaleArmorItem> GRONCKLE_CHEST = registerArmor("gronckle_dragon_chestplate", DragonScaleArmorItem.Slot.CHEST, "gronckle", "Gronckle Scales + Gronckle Iron");
    public static final DeferredItem<DragonScaleArmorItem> GRONCKLE_TAIL = registerArmor("gronckle_dragon_tailguard", DragonScaleArmorItem.Slot.TAIL, "gronckle", "Gronckle Scales + Gronckle Iron");

    public static final DeferredItem<DragonScaleArmorItem> SKRILL_HELM = registerArmor("skrill_dragon_helm", DragonScaleArmorItem.Slot.HEAD, "skrill", "Skrill Scales + Lightning Rod");
    public static final DeferredItem<DragonScaleArmorItem> SKRILL_CHEST = registerArmor("skrill_dragon_chestplate", DragonScaleArmorItem.Slot.CHEST, "skrill", "Skrill Scales + Lightning Rod");
    public static final DeferredItem<DragonScaleArmorItem> SKRILL_TAIL = registerArmor("skrill_dragon_tailguard", DragonScaleArmorItem.Slot.TAIL, "skrill", "Skrill Scales + Lightning Rod");

    public static final DeferredItem<DragonScaleArmorItem> ZIPPLEBACK_HELM = registerArmor("hideouszippleback_dragon_helm", DragonScaleArmorItem.Slot.HEAD, "hideouszippleback", "Zippleback Scales + Gunpowder");
    public static final DeferredItem<DragonScaleArmorItem> ZIPPLEBACK_CHEST = registerArmor("hideouszippleback_dragon_chestplate", DragonScaleArmorItem.Slot.CHEST, "hideouszippleback", "Zippleback Scales + Gunpowder");
    public static final DeferredItem<DragonScaleArmorItem> ZIPPLEBACK_TAIL = registerArmor("hideouszippleback_dragon_tailguard", DragonScaleArmorItem.Slot.TAIL, "hideouszippleback", "Zippleback Scales + Gunpowder");

    public static final DeferredItem<DragonScaleArmorItem> WHISPERING_HELM = registerArmor("whisperingdeath_dragon_helm", DragonScaleArmorItem.Slot.HEAD, "whisperingdeath", "Whispering Death Scales + Crying Obsidian");
    public static final DeferredItem<DragonScaleArmorItem> WHISPERING_CHEST = registerArmor("whisperingdeath_dragon_chestplate", DragonScaleArmorItem.Slot.CHEST, "whisperingdeath", "Whispering Death Scales + Crying Obsidian");
    public static final DeferredItem<DragonScaleArmorItem> WHISPERING_TAIL = registerArmor("whisperingdeath_dragon_tailguard", DragonScaleArmorItem.Slot.TAIL, "whisperingdeath", "Whispering Death Scales + Crying Obsidian");

    public static final DeferredItem<DragonScaleArmorItem> SPEEDSTINGER_HELM = registerArmor("speedstinger_dragon_helm", DragonScaleArmorItem.Slot.HEAD, "speedstinger", "Speed Stinger Scales + Phantom Membrane");
    public static final DeferredItem<DragonScaleArmorItem> SPEEDSTINGER_CHEST = registerArmor("speedstinger_dragon_chestplate", DragonScaleArmorItem.Slot.CHEST, "speedstinger", "Speed Stinger Scales + Phantom Membrane");
    public static final DeferredItem<DragonScaleArmorItem> SPEEDSTINGER_TAIL = registerArmor("speedstinger_dragon_tailguard", DragonScaleArmorItem.Slot.TAIL, "speedstinger", "Speed Stinger Scales + Phantom Membrane");

    public static final DeferredItem<DragonScaleArmorItem> TERROR_HELM = registerArmor("terribleterror_dragon_helm", DragonScaleArmorItem.Slot.HEAD, "terribleterror", "Terrible Terror Scales + Blaze Powder");
    public static final DeferredItem<DragonScaleArmorItem> TERROR_CHEST = registerArmor("terribleterror_dragon_chestplate", DragonScaleArmorItem.Slot.CHEST, "terribleterror", "Terrible Terror Scales + Blaze Powder");
    public static final DeferredItem<DragonScaleArmorItem> TERROR_TAIL = registerArmor("terribleterror_dragon_tailguard", DragonScaleArmorItem.Slot.TAIL, "terribleterror", "Terrible Terror Scales + Blaze Powder");

    public static final DeferredItem<DragonScaleArmorItem> HOBGOBBLER_HELM = registerArmor("hobgobbler_dragon_helm", DragonScaleArmorItem.Slot.HEAD, "hobgobbler", "Hobgobbler Scales + Amethyst Shard");
    public static final DeferredItem<DragonScaleArmorItem> HOBGOBBLER_CHEST = registerArmor("hobgobbler_dragon_chestplate", DragonScaleArmorItem.Slot.CHEST, "hobgobbler", "Hobgobbler Scales + Amethyst Shard");
    public static final DeferredItem<DragonScaleArmorItem> HOBGOBBLER_TAIL = registerArmor("hobgobbler_dragon_tailguard", DragonScaleArmorItem.Slot.TAIL, "hobgobbler", "Hobgobbler Scales + Amethyst Shard");

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> DRAGON_HYBRIDS_TAB = CREATIVE_TABS.register(
            "dragon_hybrids_tab",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.dragonhybrids.main"))
                    .icon(() -> new ItemStack(GENETIC_LENS.get()))
                    .displayItems((params, output) -> {
                        output.accept(GENETIC_LENS.get());
                        output.accept(DragonFeederRegistry.DRAGON_FEEDER_ITEM.get());
                        output.accept(SCENT_SWAB.get());
                        for (DeferredItem<DragonScaleArmorItem> armor : ALL_SPECIES_ARMOR) {
                            output.accept(armor.get());
                        }
                    })
                    .build()
    );

    private static DeferredItem<DragonScaleArmorItem> registerArmor(
            String id,
            DragonScaleArmorItem.Slot slot,
            String species,
            String craftIngredientDesc
    ) {
        DeferredItem<DragonScaleArmorItem> reg = ITEMS.register(
                id,
                () -> new DragonScaleArmorItem(slot, species, craftIngredientDesc, new Item.Properties().stacksTo(1).fireResistant())
        );
        ALL_SPECIES_ARMOR.add(reg);
        return reg;
    }

    private ModItems() {}

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
        CREATIVE_TABS.register(modEventBus);
    }

    @EventBusSubscriber(modid = DragonHybridsMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ClientColors {
        private ClientColors() {}

        @SubscribeEvent
        public static void onItemColors(RegisterColorHandlersEvent.Item event) {
            Item[] armorItems = ALL_SPECIES_ARMOR.stream().map(DeferredItem::get).toArray(Item[]::new);
            event.register((stack, tintIndex) -> {
                if (stack.getItem() instanceof DragonScaleArmorItem armorItem) {
                    String sp = armorItem.getEffectiveSpecies(stack);
                    if (!sp.isEmpty()) {
                        return 0xFF000000 | DragonArmorData.speciesArmorRgb(sp);
                    }
                }
                return 0xFFFFFFFF;
            }, armorItems);
        }
    }
}