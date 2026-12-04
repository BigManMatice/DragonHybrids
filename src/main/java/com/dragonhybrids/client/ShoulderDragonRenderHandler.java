package com.dragonhybrids.client;

import com.dragonhybrids.DragonHybridsMod;
import com.dragonhybrids.network.DismountShoulderDragonPayload;
import com.dragonhybrids.util.CaveCompanionHandler;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@EventBusSubscriber(modid = DragonHybridsMod.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class ShoulderDragonRenderHandler {
    private static final Map<String, DragonBase> CACHE = new HashMap<>();

    private ShoulderDragonRenderHandler() {}

    @SubscribeEvent
    public static void onAddLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            PlayerRenderer renderer = event.getSkin(skin);
            if (renderer != null) {
                renderer.addLayer(new ShoulderDragonLayer(renderer));
            }
        }
    }

    @EventBusSubscriber(modid = DragonHybridsMod.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
    public static final class GameEvents {
        @SubscribeEvent
        public static void onRightClickEmpty(PlayerInteractEvent.RightClickEmpty event) {
            if (event.getHand() != InteractionHand.MAIN_HAND) return;
            if (!event.getEntity().isShiftKeyDown() || !event.getItemStack().isEmpty()) return;
            if (CaveCompanionHandler.isShoulderDragonTag(event.getEntity().getShoulderEntityLeft())
                    || CaveCompanionHandler.isShoulderDragonTag(event.getEntity().getShoulderEntityRight())) {
                PacketDistributor.sendToServer(new DismountShoulderDragonPayload());
            }
        }
    }

    private static final class ShoulderDragonLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        public ShoulderDragonLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(
                PoseStack poseStack,
                MultiBufferSource buffer,
                int packedLight,
                AbstractClientPlayer player,
                float limbSwing,
                float limbSwingAmount,
                float partialTick,
                float ageInTicks,
                float netHeadYaw,
                float headPitch
        ) {
            renderShoulder(poseStack, buffer, packedLight, player, partialTick, netHeadYaw, headPitch, true);
            renderShoulder(poseStack, buffer, packedLight, player, partialTick, netHeadYaw, headPitch, false);
        }

        private void renderShoulder(
                PoseStack poseStack,
                MultiBufferSource buffer,
                int packedLight,
                AbstractClientPlayer player,
                float partialTick,
                float netHeadYaw,
                float headPitch,
                boolean leftShoulder
        ) {
            CompoundTag tag = leftShoulder ? player.getShoulderEntityLeft() : player.getShoulderEntityRight();
            if (!CaveCompanionHandler.isShoulderDragonTag(tag)) return;

            Optional<EntityType<?>> typeOpt = EntityType.by(tag);
            if (typeOpt.isEmpty()) return;

            String key = player.getUUID() + (leftShoulder ? "_L" : "_R");
            int virtualEntityId = (player.getId() * 31) + (leftShoulder ? 1 : 2);
            DragonBase cached = CACHE.get(key);
            if (cached == null || cached.level() != player.level() || cached.getType() != typeOpt.get()) {
                Entity created = typeOpt.get().create(player.level());
                if (!(created instanceof DragonBase dragon)) return;
                dragon.setId(virtualEntityId);
                dragon.load(tag);
                CACHE.put(key, dragon);
                cached = dragon;
            } else {
                cached.setId(virtualEntityId);
                cached.load(tag);
            }

            // Force sitting state & sitting pose so FAUNA plays the sitting animation
            cached.setOrderedToSit(true);
            cached.setInSittingPose(true);
            boolean lanternOn = tag.getBoolean("DragonHybridsLanternOn");
            com.dragonhybrids.data.HybridData hd = cached.getData(com.dragonhybrids.data.HybridAttachments.HYBRID_DATA);
            if (hd != null && hd.caveLantern() != lanternOn) {
                cached.setData(com.dragonhybrids.data.HybridAttachments.HYBRID_DATA, hd.withCaveLantern(lanternOn));
            }

            cached.getEntityData().set(net.magister.liberanimalium.chassis.FaunaBase.BREATH_IS_BREATHING, lanternOn);
            cached.getEntityData().set(net.magister.liberanimalium.chassis.FaunaBase.BREATH_WINDUP_TICKS, lanternOn ? 2 : 0);
            cached.getEntityData().set(net.magister.liberanimalium.chassis.FaunaBase.PROJ_IS_CHARGING, lanternOn);
            cached.setSprinting(false);
            cached.setSpeed(0.0f);
            cached.walkAnimation.setSpeed(0.0f);
            cached.tickCount = player.tickCount;
            cached.yBodyRot = 0.0f;
            cached.yBodyRotO = 0.0f;
            cached.setYRot(0.0f);
            cached.yRotO = 0.0f;
            cached.yHeadRot = 0.0f;
            cached.yHeadRotO = 0.0f;
            cached.setXRot(0.0f);
            cached.xRotO = 0.0f;

            poseStack.pushPose();
            // Anchor to the player's head pivot (neck/collar height) so it turns naturally with the head
            // and never swings wildly with the walking/sprinting arms
            getParentModel().head.translateAndRotate(poseStack);
            poseStack.translate(leftShoulder ? 0.36F : -0.36F, 0.02F, 0.02F);
            poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));
            poseStack.scale(0.62F, 0.62F, 0.62F);

            EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
            dispatcher.setRenderShadow(false);
            dispatcher.render(cached, 0.0D, 0.0D, 0.0D, 0.0F, partialTick, poseStack, buffer, packedLight);
            dispatcher.setRenderShadow(true);
            poseStack.popPose();

            if (lanternOn && player.tickCount % 4 == 0 && player.level().getRandom().nextInt(2) == 0) {
                player.level().addParticle(
                        net.minecraft.core.particles.ParticleTypes.SMALL_FLAME,
                        player.getX() + (leftShoulder ? -0.34D : 0.34D),
                        player.getEyeY() - 0.16D,
                        player.getZ(),
                        0.0D, 0.015D, 0.0D
                );
            }
        }
    }
}
