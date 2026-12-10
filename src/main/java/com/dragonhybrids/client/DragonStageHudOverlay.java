package com.dragonhybrids.client;

import com.dragonhybrids.config.ModConfig;
import com.mojang.blaze3d.systems.RenderSystem;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.lwjgl.opengl.GL11;

public final class DragonStageHudOverlay {

    private DragonStageHudOverlay() {}

    public static void onRenderGuiLayer(RenderGuiLayerEvent.Post event) {
        if (!event.getName().equals(VanillaGuiLayers.CROSSHAIR)) {
            return;
        }
        if (!ModConfig.ENABLE_STAGE_SCALING.get() || !ModConfig.SHOW_DRAGON_STAGE_HUD.get()) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui) {
            return;
        }

        DragonBase target = raycastDragon(mc, 32.0D);
        if (target == null) {
            return;
        }

        int stage = ClientDragonStageCache.getStage(target);
        int growthPct = ClientDragonStageCache.getGrowthPercent(target);
        String name = target.getDisplayName().getString();
        String stageText = "Stage " + ClientDragonStageCache.getStageRoman(stage);
        String statsText = String.format("HP: %d/%d  |  Growth: %d%%",
                (int) Math.ceil(target.getHealth()), (int) Math.ceil(target.getMaxHealth()), growthPct);

        GuiGraphics gfx = event.getGuiGraphics();
        Font font = mc.font;

        int boxWidth = Math.max(font.width(name), Math.max(font.width(stageText), font.width(statsText))) + 14;
        int boxHeight = 38;
        // Snap strictly to integer screen pixels so text & borders are 100% sharp (never blurry)
        int x = (gfx.guiWidth() - boxWidth) / 2;
        int y = (gfx.guiHeight() / 2) + 14;

        RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);

        int borderColor = switch (stage) {
            case 1 -> 0xFF8ECAE6;
            case 2 -> 0xFF52B788;
            case 3 -> 0xFFE9C46A;
            case 4 -> 0xFFF4A261;
            default -> 0xFFE63946;
        };

        gfx.fill(x, y, x + boxWidth, y + boxHeight, 0xCC12141A);
        gfx.renderOutline(x, y, boxWidth, boxHeight, borderColor);

        gfx.drawString(font, name, x + 7, y + 5, 0xFFFFFFFF, true);
        gfx.drawString(font, stageText, x + 7, y + 16, borderColor, true);
        gfx.drawString(font, statsText, x + 7, y + 26, 0xFFD8DEE9, true);
    }

    private static DragonBase raycastDragon(Minecraft mc, double range) {
        Entity camera = mc.getCameraEntity();
        if (camera == null) return null;
        Vec3 eyePos = camera.getEyePosition(1.0F);
        Vec3 lookVec = camera.getViewVector(1.0F);
        Vec3 endPos = eyePos.add(lookVec.scale(range));
        AABB searchBox = camera.getBoundingBox().expandTowards(lookVec.scale(range)).inflate(1.5D);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(
                camera, eyePos, endPos, searchBox,
                e -> e instanceof DragonBase && e.isAlive() && !e.isSpectator(),
                range * range
        );
        return hit != null && hit.getEntity() instanceof DragonBase dragon ? dragon : null;
    }
}