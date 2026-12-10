package com.dragonhybrids.mixin.client;

import com.dragonhybrids.config.ModConfig;
import net.magister.bookofdragons.client.gui.hud.RiderHud;
import net.magister.liberanimalium.chassis.FaunaBase;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = RiderHud.class, remap = false)
public abstract class RiderHudMixin {

    @Inject(method = "renderHealthBar", at = @At("HEAD"), cancellable = true)
    private static void dragonhybrids$renderTextOnlyHealth(
            GuiGraphics gfx,
            FaunaBase dragon,
            int screenWidth,
            int screenHeight,
            boolean recentlyDamaged,
            boolean recentlyHealed,
            boolean lowHealth,
            long gameTime,
            CallbackInfo ci
    ) {
        if (!ModConfig.COMPACT_MOUNT_HEALTH_BAR.get()) {
            return;
        }

        ci.cancel();

        float maxHp = Math.max(1.0F, dragon.getMaxHealth());
        float curHp = Mth.clamp(dragon.getHealth(), 0.0F, maxHp);
        int maxHpInt = Mth.ceil(maxHp);
        int curHpInt = Mth.ceil(curHp);

        int leftX = screenWidth / 2 - 91;
        int baseY = screenHeight - 59;
        int shakeY = (recentlyDamaged || lowHealth) ? ((int) (gameTime % 2L) == 0 ? -1 : 0) : 0;

        Minecraft mc = Minecraft.getInstance();
        String hpLabel = curHpInt + "/" + maxHpInt + " HP";
        int textWidth = mc.font.width(hpLabel);

        gfx.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        gfx.fill(leftX - 1, baseY + shakeY - 1, leftX + textWidth + 4, baseY + shakeY + 10, 0x8810141C);
        gfx.drawString(mc.font, hpLabel, leftX + 2, baseY + shakeY + 1, dragonhybrids$hpTextColor(curHp / maxHp), true);
    }

    @Unique
    private static int dragonhybrids$hpTextColor(float ratio) {
        if (ratio > 0.60F) return 0xFF86EFAC;
        if (ratio > 0.30F) return 0xFFFDE047;
        return 0xFFFCA5A5;
    }
}