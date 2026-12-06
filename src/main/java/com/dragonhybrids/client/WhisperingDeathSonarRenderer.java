package com.dragonhybrids.client;

import com.dragonhybrids.DragonHybridsMod;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import com.dragonhybrids.network.WhisperingDeathSonarPayload.SonarNode;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@EventBusSubscriber(modid = DragonHybridsMod.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
public final class WhisperingDeathSonarRenderer {

    private record ActiveSonarPulse(
            int dragonId,
            String modeKey,
            long startGameTime,
            int durationTicks,
            List<SonarNode> nodes
    ) {}

    private static final Map<Integer, ActiveSonarPulse> ACTIVE_PULSES = new ConcurrentHashMap<>();

    private WhisperingDeathSonarRenderer() {}

    public static void onSonarPulse(int dragonId, String modeKey, int durationTicks, List<SonarNode> nodes) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        if (nodes == null || nodes.isEmpty() || durationTicks <= 0) {
            ACTIVE_PULSES.remove(dragonId);
            return;
        }
        ACTIVE_PULSES.put(dragonId, new ActiveSonarPulse(
                dragonId,
                modeKey == null ? "ores" : modeKey,
                level.getGameTime(),
                durationTicks,
                List.copyOf(nodes)
        ));
    }

    public static float getSeismicAnimProgress(int dragonId, long gameTime, float partialTick) {
        ActiveSonarPulse pulse = ACTIVE_PULSES.get(dragonId);
        if (pulse == null) return -1.0f;
        double elapsed = (gameTime + partialTick) - pulse.startGameTime();
        if (elapsed < 0.0D || elapsed > pulse.durationTicks()) {
            ACTIVE_PULSES.remove(dragonId);
            return -1.0f;
        }
        return (float) (elapsed / (double) pulse.durationTicks());
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            ACTIVE_PULSES.clear();
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (ACTIVE_PULSES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.isPaused()) return;

        long now = level.getGameTime();
        RandomSource rand = level.random;
        var it = ACTIVE_PULSES.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            ActiveSonarPulse pulse = entry.getValue();
            long elapsed = now - pulse.startGameTime();
            if (elapsed > pulse.durationTicks()) {
                it.remove();
                continue;
            }
            Entity ent = level.getEntity(pulse.dragonId());
            if (!(ent instanceof DragonBase dragon) || !dragon.isAlive()) {
                it.remove();
                continue;
            }

            if (elapsed < 50 && now % 2 == 0) {
                Vec3 look = dragon.getLookAngle().normalize();
                Vec3 snout = dragon.getEyePosition().add(look.scale(dragon.getBbWidth() * 0.8D)).add(0.0D, -0.25D, 0.0D);
                level.addParticle(
                        ParticleTypes.CAMPFIRE_COSY_SMOKE,
                        snout.x + (rand.nextDouble() - 0.5D) * 0.55D,
                        snout.y + (rand.nextDouble() - 0.5D) * 0.35D,
                        snout.z + (rand.nextDouble() - 0.5D) * 0.55D,
                        0.0D,
                        0.02D,
                        0.0D
                );
            }
        }
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        if (ACTIVE_PULSES.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) return;

        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        long gameTime = level.getGameTime();
        double time = gameTime + partialTick;

        Camera camera = event.getCamera();
        Vec3 camPos = camera.getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();

        poseStack.pushPose();
        poseStack.translate(-camPos.x, -camPos.y, -camPos.z);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();

        VertexConsumer lineBuffer = bufferSource.getBuffer(RenderType.lines());

        for (ActiveSonarPulse pulse : ACTIVE_PULSES.values()) {
            double elapsed = time - pulse.startGameTime();
            if (elapsed < 0.0D || elapsed > pulse.durationTicks()) continue;

            Entity ent = level.getEntity(pulse.dragonId());
            if (!(ent instanceof DragonBase dragon) || !dragon.isAlive()) continue;

            float fadeIn = Mth.clamp((float) (elapsed / 10.0D), 0.0f, 1.0f);
            float fadeOut = Mth.clamp((float) ((pulse.durationTicks() - elapsed) / 30.0D), 0.0f, 1.0f);
            float masterAlpha = fadeIn * fadeOut;
            if (masterAlpha <= 0.02f) continue;

            Vec3 snout = dragon.getEyePosition(partialTick)
                    .add(dragon.getViewVector(partialTick).normalize().scale(dragon.getBbWidth() * 0.8D))
                    .add(0.0D, -0.15D, 0.0D);

            renderSeismicShockwave(poseStack, lineBuffer, dragon.getPosition(partialTick).add(0.0D, 0.08D, 0.0D), elapsed, masterAlpha);

            for (int idx = 0; idx < pulse.nodes().size(); idx++) {
                SonarNode node = pulse.nodes().get(idx);
                BlockPos pos = node.pos();
                Vec3 center = Vec3.atCenterOf(pos);
                double dist = snout.distanceTo(center);

                double waveArrival = dist * 0.45D;
                if (elapsed < waveArrival) continue;

                float nodeFade = Mth.clamp((float) ((elapsed - waveArrival) / 10.0D), 0.0f, 1.0f) * masterAlpha;
                float heartbeat = 0.65f + 0.35f * Mth.sin((float) (time * 0.22D - idx * 0.8D));

                float r = ((node.colorRgb() >> 16) & 0xFF) / 255.0f;
                float g = ((node.colorRgb() >> 8) & 0xFF) / 255.0f;
                float b = (node.colorRgb() & 0xFF) / 255.0f;

                double halfExtent = "cavern".equals(pulse.modeKey())
                        ? Mth.clamp(0.75D + node.sizeHint() * 0.02D, 0.85D, 2.25D)
                        : ("dungeon".equals(pulse.modeKey()) ? 0.72D : Mth.clamp(0.50D + (node.sizeHint() - 1) * 0.08D, 0.50D, 1.15D));

                AABB outerBox = new AABB(
                        center.x - halfExtent, center.y - halfExtent, center.z - halfExtent,
                        center.x + halfExtent, center.y + halfExtent, center.z + halfExtent
                );
                LevelRenderer.renderLineBox(
                        poseStack,
                        lineBuffer,
                        outerBox,
                        r, g, b,
                        Mth.clamp(nodeFade * heartbeat * 0.92f, 0.0f, 0.95f)
                );

                double innerScale = 0.24D + 0.08D * Mth.sin((float) (time * 0.30D + idx));
                AABB innerBox = new AABB(
                        center.x - innerScale, center.y - innerScale, center.z - innerScale,
                        center.x + innerScale, center.y + innerScale, center.z + innerScale
                );
                LevelRenderer.renderLineBox(
                        poseStack,
                        lineBuffer,
                        innerBox,
                        Mth.lerp(0.45f, r, 1.0f),
                        Mth.lerp(0.45f, g, 1.0f),
                        Mth.lerp(0.45f, b, 1.0f),
                        Mth.clamp(nodeFade * 0.85f, 0.0f, 0.95f)
                );

                renderTremorThread(poseStack, lineBuffer, snout, center, time + idx * 5.0D, r, g, b, nodeFade * 0.42f);
            }
        }

        bufferSource.endBatch(RenderType.lines());

        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
        poseStack.popPose();
    }

    private static void renderSeismicShockwave(
            PoseStack poseStack,
            VertexConsumer buffer,
            Vec3 origin,
            double elapsed,
            float masterAlpha
    ) {
        Matrix4f pose = poseStack.last().pose();
        int segments = 48;
        for (int wave = 0; wave < 3; wave++) {
            double cycle = ((elapsed * 0.55D) + wave * 8.0D) % 24.0D;
            double radius = 0.8D + cycle * 1.45D;
            float waveAlpha = Mth.clamp((float) (1.0D - (cycle / 24.0D)) * masterAlpha * 0.72f, 0.0f, 0.85f);
            if (waveAlpha <= 0.02f) continue;

            Vec3 prev = null;
            Vector3f prevNormal = new Vector3f(0.0f, 1.0f, 0.0f);
            for (int i = 0; i <= segments; i++) {
                double theta = ((double) i / (double) segments) * Math.PI * 2.0D;
                double rippleY = Math.sin(theta * 6.0D - elapsed * 0.35D) * 0.06D;
                Vec3 pt = new Vec3(
                        origin.x + Math.cos(theta) * radius,
                        origin.y + rippleY,
                        origin.z + Math.sin(theta) * radius
                );
                if (prev != null) {
                    Vector3f normal = computeNormal(prev, pt, prevNormal);
                    prevNormal = normal;
                    emitLine(buffer, pose, prev, pt, normal, 0.86f, 0.62f, 0.24f, waveAlpha);
                }
                prev = pt;
            }
        }
    }

    private static void renderTremorThread(
            PoseStack poseStack,
            VertexConsumer buffer,
            Vec3 start,
            Vec3 end,
            double time,
            float r,
            float g,
            float b,
            float alpha
    ) {
        Vec3 delta = end.subtract(start);
        double dist = delta.length();
        if (dist < 0.5D) return;

        Vec3 dir = delta.scale(1.0D / dist);
        Vec3 upRef = Math.abs(dir.y) > 0.92D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 right = dir.cross(upRef).normalize();
        Vec3 up = right.cross(dir).normalize();

        int steps = Mth.clamp((int) (dist * 0.9D), 12, 48);
        Matrix4f pose = poseStack.last().pose();
        Vec3 prev = null;
        Vector3f prevNormal = new Vector3f(0.0f, 1.0f, 0.0f);

        for (int i = 0; i <= steps; i++) {
            float t = (float) i / (float) steps;
            double env = Math.sin(t * Math.PI);
            double jitter = Math.sin(t * Math.PI * 9.0D - time * 0.35D) * 0.14D * env;
            double lift = Math.cos(t * Math.PI * 7.0D - time * 0.28D) * 0.10D * env;
            Vec3 pt = start.lerp(end, t).add(right.scale(jitter)).add(up.scale(lift));

            double pulse = 0.4D + 0.6D * Math.pow(0.5D + 0.5D * Math.sin(t * Math.PI * 6.0D - time * 0.40D), 3.0D);
            float segAlpha = Mth.clamp(alpha * (float) pulse, 0.0f, 0.85f);

            if (prev != null) {
                Vector3f normal = computeNormal(prev, pt, prevNormal);
                prevNormal = normal;
                emitLine(buffer, pose, prev, pt, normal, r, g, b, segAlpha);
            }
            prev = pt;
        }
    }

    private static Vector3f computeNormal(Vec3 a, Vec3 b, Vector3f fallback) {
        float dx = (float) (b.x - a.x);
        float dy = (float) (b.y - a.y);
        float dz = (float) (b.z - a.z);
        float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1.0e-5f) return fallback;
        return new Vector3f(dx / len, dy / len, dz / len);
    }

    private static void emitLine(
            VertexConsumer buffer,
            Matrix4f pose,
            Vec3 a,
            Vec3 b,
            Vector3f normal,
            float r,
            float g,
            float bCol,
            float alpha
    ) {
        buffer.addVertex(pose, (float) a.x, (float) a.y, (float) a.z)
                .setColor(r, g, bCol, alpha)
                .setNormal(normal.x, normal.y, normal.z);
        buffer.addVertex(pose, (float) b.x, (float) b.y, (float) b.z)
                .setColor(r, g, bCol, alpha)
                .setNormal(normal.x, normal.y, normal.z);
    }
}