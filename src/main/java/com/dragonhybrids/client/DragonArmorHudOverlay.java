package com.dragonhybrids.client;

import com.dragonhybrids.DragonHybridsMod;
import com.dragonhybrids.data.DragonArmorData;
import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.item.DragonScaleArmorItem;
import com.mojang.blaze3d.systems.RenderSystem;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

@EventBusSubscriber(modid = DragonHybridsMod.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class DragonArmorHudOverlay {
    private static final ResourceLocation ARMOR_EMPTY_SPRITE = ResourceLocation.withDefaultNamespace("hud/armor_empty");
    private static final ResourceLocation ARMOR_HALF_SPRITE = ResourceLocation.withDefaultNamespace("hud/armor_half");
    private static final ResourceLocation ARMOR_FULL_SPRITE = ResourceLocation.withDefaultNamespace("hud/armor_full");

    private DragonArmorHudOverlay() {}

    @SubscribeEvent
    public static void onRegisterGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAbove(
                VanillaGuiLayers.VEHICLE_HEALTH,
                ResourceLocation.fromNamespaceAndPath(DragonHybridsMod.MOD_ID, "dragon_armor_bar"),
                DragonArmorHudOverlay::render
        );
    }

    private static int getEquippedArmorPoints(DragonBase dragon) {
        DragonArmorData data = dragon.getData(HybridAttachments.DRAGON_ARMOR);
        if (data == null || data.isEmpty()) {
            return 0;
        }
        int points = 0;
        if (data.hasHead()) points += (int) Math.round(DragonScaleArmorItem.Slot.HEAD.armorBonus());
        if (data.hasChest()) points += (int) Math.round(DragonScaleArmorItem.Slot.CHEST.armorBonus());
        if (data.hasTail()) points += (int) Math.round(DragonScaleArmorItem.Slot.TAIL.armorBonus());
        return Mth.clamp(points, 0, 20);
    }

    private static void render(GuiGraphics guiGraphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;

        // 1. Riding a dragon: render the dragon's armor bar directly above its mount health bar ONLY when armor is equipped
        if (mc.player.getVehicle() instanceof DragonBase mount) {
            int armor = getEquippedArmorPoints(mount);
            if (armor <= 0) return;

            int screenWidth = guiGraphics.guiWidth();
            int screenHeight = guiGraphics.guiHeight();

            int maxHearts = Math.max(1, Mth.ceil(mount.getMaxHealth() / 2.0f));
            int healthRows = Math.min(3, Mth.ceil(maxHearts / 10.0f));
            int y = screenHeight - 39 - (healthRows * 10);
            int rightX = screenWidth / 2 + 91;

            drawArmorIconsRightAligned(guiGraphics, rightX, y, armor);
            return;
        }

        // 2. Looking directly at an armored dragon within 8 blocks: show armor bar ONLY when armor is equipped
        if (mc.crosshairPickEntity instanceof DragonBase target && target.isAlive() && target.distanceToSqr(mc.player) <= 64.0D) {
            int armor = getEquippedArmorPoints(target);
            if (armor <= 0) return;

            int screenWidth = guiGraphics.guiWidth();
            int screenHeight = guiGraphics.guiHeight();
            int leftX = screenWidth / 2 - 40;
            int y = screenHeight - 54;

            drawArmorIconsLeftAligned(guiGraphics, leftX, y, armor);
        }
    }

    private static void drawArmorIconsRightAligned(GuiGraphics guiGraphics, int rightX, int y, int armor) {
        RenderSystem.enableBlend();
        RenderSystem.texParameter(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, org.lwjgl.opengl.GL11.GL_TEXTURE_MIN_FILTER, org.lwjgl.opengl.GL11.GL_NEAREST);
        RenderSystem.texParameter(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, org.lwjgl.opengl.GL11.GL_TEXTURE_MAG_FILTER, org.lwjgl.opengl.GL11.GL_NEAREST);
        for (int i = 0; i < 10; i++) {
            int x = rightX - (i + 1) * 8 - 1;
            int threshold = i * 2 + 1;
            if (threshold < armor) {
                guiGraphics.blitSprite(ARMOR_FULL_SPRITE, x, y, 9, 9);
            } else if (threshold == armor) {
                guiGraphics.blitSprite(ARMOR_HALF_SPRITE, x, y, 9, 9);
            } else {
                guiGraphics.blitSprite(ARMOR_EMPTY_SPRITE, x, y, 9, 9);
            }
        }
        RenderSystem.disableBlend();
    }

    private static void drawArmorIconsLeftAligned(GuiGraphics guiGraphics, int leftX, int y, int armor) {
        RenderSystem.enableBlend();
        RenderSystem.texParameter(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, org.lwjgl.opengl.GL11.GL_TEXTURE_MIN_FILTER, org.lwjgl.opengl.GL11.GL_NEAREST);
        RenderSystem.texParameter(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, org.lwjgl.opengl.GL11.GL_TEXTURE_MAG_FILTER, org.lwjgl.opengl.GL11.GL_NEAREST);
        for (int i = 0; i < 10; i++) {
            int x = leftX + i * 8;
            int threshold = i * 2 + 1;
            if (threshold < armor) {
                guiGraphics.blitSprite(ARMOR_FULL_SPRITE, x, y, 9, 9);
            } else if (threshold == armor) {
                guiGraphics.blitSprite(ARMOR_HALF_SPRITE, x, y, 9, 9);
            } else {
                guiGraphics.blitSprite(ARMOR_EMPTY_SPRITE, x, y, 9, 9);
            }
        }
        RenderSystem.disableBlend();
    }
}