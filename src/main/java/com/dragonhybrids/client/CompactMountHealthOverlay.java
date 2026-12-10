package com.dragonhybrids.client;

import com.dragonhybrids.config.ModConfig;
import com.mojang.blaze3d.systems.RenderSystem;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

public final class CompactMountHealthOverlay {

    private static final ResourceLocation HEART_CONTAINER =
            ResourceLocation.withDefaultNamespace("hud/heart/container");
    private static final ResourceLocation HEART_FULL =
            ResourceLocation.withDefaultNamespace("hud/heart/full");
    private static final ResourceLocation HEART_HALF =
            ResourceLocation.withDefaultNamespace("hud/heart/half");

    // Color tiers for stacked 20-HP (10-heart) layers from 20 HP up to 500 HP
    private static final int[] LAYER_COLORS = {
            0xFFFFFFFF, // Layer 0 (0-20 HP): Classic Crimson
            0xFFFF9E44, // Layer 1 (21-40 HP): Ember Orange
            0xFFFFD84D, // Layer 2 (41-60 HP): Solar Gold
            0xFF7CE868, // Layer 3 (61-80 HP): Emerald Lime
            0xFF38BDF8, // Layer 4 (81-100 HP): Sky Cyan
            0xFF818CF8, // Layer 5 (101-120 HP): Indigo
            0xFFC084FC, // Layer 6 (121-140 HP): Royal Purple
            0xFFF472B6, // Layer 7 (141-160 HP): Rose Pink
            0xFF2DD4BF, // Layer 8 (161-180 HP): Teal
            0xFFFBBF24, // Layer 9 (181-200 HP): Amber
            0xFFFB7185, // Layer 10+ (201-500 HP): Titan tiers
            0xFF60A5FA,
            0xFFA78BFA,
            0xFF34D399,
            0xFFFDE047,
            0xFFFF8A65,
            0xFF4DD0E1,
            0xFFBA68C8,
            0xFFFF5252,
            0xFF69F0AE,
            0xFF40C4FF,
            0xFFFFD740,
            0xFFFF4081,
            0xFFB388FF,
            0xFFF8FAFC  // Layer 24 (481-500 HP): Apex White-Gold
    };

    private CompactMountHealthOverlay() {}

    public static void onRenderGuiLayerPre(RenderGuiLayerEvent.Pre event) {
        if (!ModConfig.COMPACT_MOUNT_HEALTH_BAR.get()) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !(mc.player.getVehicle() instanceof DragonBase dragon)) {
            return;
        }

        ResourceLocation layerId = event.getName();
        String ns = layerId.getNamespace();
        String path = layerId.getPath();

        // Cancel Book of Dragons' custom dragon health/heart HUD layer AND vanilla mount/player health while riding
        boolean isBodHealthLayer = ns.equals("bookofdragons")
                && (path.contains("health") || path.contains("heart") || path.contains("dragon_hp"));
        boolean isVanillaHealthLayer = layerId.equals(VanillaGuiLayers.VEHICLE_HEALTH)
                || layerId.equals(VanillaGuiLayers.PLAYER_HEALTH);

        if (!isBodHealthLayer && !isVanillaHealthLayer) {
            return;
        }

        event.setCanceled(true);

        // Render our squashed 1-row bar once per frame (on Book of Dragons' health layer or VEHICLE_HEALTH fallback)
        if (!isBodHealthLayer && !layerId.equals(VanillaGuiLayers.VEHICLE_HEALTH)) {
            return;
        }

        float maxHp = Math.max(1.0F, dragon.getMaxHealth());
        float curHp = Mth.clamp(dragon.getHealth(), 0.0F, maxHp);
        int maxHpInt = Mth.ceil(maxHp);
        int curHpInt = Mth.ceil(curHp);

        GuiGraphics gfx = event.getGuiGraphics();
        // Match the exact left-side position above the Book of Dragons bar
        int leftX = gfx.guiWidth() / 2 - 91;
        int baseY = gfx.guiHeight() - 39;

        RenderSystem.enableBlend();

        // 1. Single 10-heart container row (81px wide, 9px tall)
        for (int i = 0; i < 10; i++) {
            int hx = leftX + i * 8;
            gfx.blitSprite(HEART_CONTAINER, hx, baseY, 9, 9);
        }

        // 2. Squash all 20-HP layers onto the same 10 hearts
        int topLayer = Math.max(0, (curHpInt - 1) / 20);
        int prevLayer = topLayer - 1;

        if (prevLayer >= 0) {
            setTint(gfx, LAYER_COLORS[Math.min(prevLayer, LAYER_COLORS.length - 1)]);
            for (int i = 0; i < 10; i++) {
                int hx = leftX + i * 8;
                gfx.blitSprite(HEART_FULL, hx, baseY, 9, 9);
            }
        }

        int topLayerHp = curHpInt - (topLayer * 20);
        int topY = prevLayer >= 0 ? baseY - 1 : baseY;
        setTint(gfx, LAYER_COLORS[Math.min(topLayer, LAYER_COLORS.length - 1)]);

        for (int i = 0; i < 10; i++) {
            int heartThreshold = (i + 1) * 2;
            int hx = leftX + i * 8;
            if (topLayerHp >= heartThreshold) {
                gfx.blitSprite(HEART_FULL, hx, topY, 9, 9);
            } else if (topLayerHp == heartThreshold - 1) {
                gfx.blitSprite(HEART_HALF, hx, topY, 9, 9);
            }
        }

        gfx.setColor(1.0F, 1.0F, 1.0F, 1.0F);

        // 3. Compact HP readout directly above the squashed hearts
        String hpLabel = curHpInt + "/" + maxHpInt + " HP";
        int ty = topY - 10;
        gfx.fill(leftX - 1, ty - 1, leftX + mc.font.width(hpLabel) + 2, ty + 8, 0x8810141C);
        gfx.drawString(mc.font, hpLabel, leftX + 1, ty, getHpTextColor(curHp / maxHp), true);
    }

    private static void setTint(GuiGraphics gfx, int argb) {
        float r = ((argb >> 16) & 0xFF) / 255.0F;
        float g = ((argb >> 8) & 0xFF) / 255.0F;
        float b = (argb & 0xFF) / 255.0F;
        gfx.setColor(r, g, b, 1.0F);
    }

    private static int getHpTextColor(float ratio) {
        if (ratio > 0.60F) return 0xFF86EFAC;
        if (ratio > 0.30F) return 0xFFFDE047;
        return 0xFFFCA5A5;
    }
}