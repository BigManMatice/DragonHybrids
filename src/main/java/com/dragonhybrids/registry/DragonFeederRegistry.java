package com.dragonhybrids.registry;

import com.dragonhybrids.block.DragonFeederBlock;
import com.dragonhybrids.block.entity.DragonFeederBlockEntity;
import com.dragonhybrids.client.render.DragonFeederRenderer;
import com.dragonhybrids.client.screen.DragonFeederScreen;
import com.dragonhybrids.menu.DragonFeederMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class DragonFeederRegistry {
    public static final String MODID = "dragonhybrids";

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, MODID);

    public static final DeferredBlock<Block> DRAGON_FEEDER = BLOCKS.register("dragon_feeder",
            () -> new DragonFeederBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.0F, 3.0F)
                    .sound(SoundType.WOOD)
                    .noOcclusion()));

    public static final DeferredItem<BlockItem> DRAGON_FEEDER_ITEM =
            ITEMS.registerSimpleBlockItem("dragon_feeder", DRAGON_FEEDER);

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DragonFeederBlockEntity>> DRAGON_FEEDER_BE =
            BLOCK_ENTITIES.register("dragon_feeder",
                    () -> BlockEntityType.Builder.of(DragonFeederBlockEntity::new, DRAGON_FEEDER.get()).build(null));

    public static final DeferredHolder<MenuType<?>, MenuType<DragonFeederMenu>> DRAGON_FEEDER_MENU =
            MENUS.register("dragon_feeder", () -> IMenuTypeExtension.create(DragonFeederMenu::new));

    private DragonFeederRegistry() {}

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
        MENUS.register(modEventBus);
        modEventBus.addListener(DragonFeederRegistry::onRegisterCapabilities);
        modEventBus.addListener(DragonFeederRegistry::onBuildCreativeTab);
    }

    private static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, DRAGON_FEEDER_BE.get(),
                (be, side) -> new InvWrapper(be));
    }

    private static void onBuildCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(DRAGON_FEEDER_ITEM.get());
        }
    }

    @EventBusSubscriber(modid = MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ClientSetup {
        private ClientSetup() {}

        @SubscribeEvent
        public static void onRegisterScreens(RegisterMenuScreensEvent event) {
            event.register(DRAGON_FEEDER_MENU.get(), DragonFeederScreen::new);
        }

        @SubscribeEvent
        public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(DRAGON_FEEDER_BE.get(), DragonFeederRenderer::new);
        }
    }
}