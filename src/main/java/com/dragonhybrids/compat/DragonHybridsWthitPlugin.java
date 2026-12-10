package com.dragonhybrids.compat;

import com.dragonhybrids.client.ClientDragonStageCache;
import com.dragonhybrids.config.ModConfig;
import mcp.mobius.waila.api.IEntityAccessor;
import mcp.mobius.waila.api.IEntityComponentProvider;
import mcp.mobius.waila.api.IPluginConfig;
import mcp.mobius.waila.api.IRegistrar;
import mcp.mobius.waila.api.ITooltip;
import mcp.mobius.waila.api.IWailaPlugin;
import mcp.mobius.waila.api.TooltipPosition;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public class DragonHybridsWthitPlugin implements IWailaPlugin {

    public static final ResourceLocation UID = ResourceLocation.fromNamespaceAndPath("dragonhybrids", "dragon_stage");

    @Override
    public void register(IRegistrar registrar) {
        registrar.addComponent(new IEntityComponentProvider() {
            @Override
            public void appendBody(ITooltip tooltip, IEntityAccessor accessor, IPluginConfig config) {
                if (!ModConfig.ENABLE_STAGE_SCALING.get()) {
                    return;
                }
                if (accessor.getEntity() instanceof DragonBase dragon) {
                    int stage = ClientDragonStageCache.getStage(dragon);
                    int growthPct = ClientDragonStageCache.getGrowthPercent(dragon);
                    tooltip.addLine(Component.literal("Dragon Stage: ")
                            .withStyle(ChatFormatting.GRAY)
                            .append(Component.literal("Stage " + ClientDragonStageCache.getStageRoman(stage))
                                    .withStyle(ChatFormatting.GOLD)));
                    tooltip.addLine(Component.literal("Growth Progress: ")
                            .withStyle(ChatFormatting.GRAY)
                            .append(Component.literal(growthPct + "%")
                                    .withStyle(ChatFormatting.AQUA)));
                }
            }
        }, TooltipPosition.BODY, DragonBase.class);
    }
}