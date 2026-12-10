package com.dragonhybrids.compat;

import com.dragonhybrids.client.ClientDragonStageCache;
import com.dragonhybrids.config.ModConfig;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IEntityComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

@WailaPlugin
public class DragonHybridsJadePlugin implements IWailaPlugin {

    public static final ResourceLocation UID = ResourceLocation.fromNamespaceAndPath("dragonhybrids", "dragon_stage");

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerEntityComponent(DragonStageComponentProvider.INSTANCE, DragonBase.class);
    }

    public enum DragonStageComponentProvider implements IEntityComponentProvider {
        INSTANCE;

        @Override
        public void appendTooltip(ITooltip tooltip, EntityAccessor accessor, IPluginConfig config) {
            if (!ModConfig.ENABLE_STAGE_SCALING.get()) {
                return;
            }
            if (accessor.getEntity() instanceof DragonBase dragon) {
                int stage = ClientDragonStageCache.getStage(dragon);
                int growthPct = ClientDragonStageCache.getGrowthPercent(dragon);
                tooltip.add(Component.literal("Dragon Stage: ")
                        .withStyle(ChatFormatting.GRAY)
                        .append(Component.literal("Stage " + ClientDragonStageCache.getStageRoman(stage))
                                .withStyle(ChatFormatting.GOLD)));
                tooltip.add(Component.literal("Growth Progress: ")
                        .withStyle(ChatFormatting.GRAY)
                        .append(Component.literal(growthPct + "%")
                                .withStyle(ChatFormatting.AQUA)));
            }
        }

        @Override
        public ResourceLocation getUid() {
            return UID;
        }
    }
}