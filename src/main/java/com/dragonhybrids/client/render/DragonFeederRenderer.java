package com.dragonhybrids.client.render;

import com.dragonhybrids.block.entity.DragonFeederBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public class DragonFeederRenderer implements BlockEntityRenderer<DragonFeederBlockEntity> {
    private final ItemRenderer itemRenderer;

    public DragonFeederRenderer(BlockEntityRendererProvider.Context context) {
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(
            DragonFeederBlockEntity feeder,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight,
            int packedOverlay
    ) {
        for (int slot = 0; slot < feeder.getContainerSize(); slot++) {
            ItemStack stack = feeder.getItem(slot);
            if (stack.isEmpty()) continue;

            int row = slot / 3;
            int col = slot % 3;
            float offsetX = 0.30F + col * 0.20F;
            float offsetZ = 0.30F + row * 0.20F;

            int layers = Math.min(3, 1 + (stack.getCount() - 1) / 21);
            for (int layer = 0; layer < layers; layer++) {
                poseStack.pushPose();
                float jitterX = ((slot * 17 + layer * 31) % 5 - 2) * 0.008F;
                float jitterZ = ((slot * 23 + layer * 13) % 5 - 2) * 0.008F;
                float y = 0.145F + layer * 0.038F + (slot % 2) * 0.006F;

                poseStack.translate(offsetX + jitterX, y, offsetZ + jitterZ);
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
                float yaw = (slot * 53.0F) + (layer * 37.0F);
                poseStack.mulPose(Axis.ZP.rotationDegrees(yaw));
                poseStack.scale(0.28F, 0.28F, 0.28F);

                this.itemRenderer.renderStatic(
                        stack,
                        ItemDisplayContext.FIXED,
                        packedLight,
                        packedOverlay,
                        poseStack,
                        bufferSource,
                        feeder.getLevel(),
                        slot + layer * 16
                );
                poseStack.popPose();
            }
        }
    }
}