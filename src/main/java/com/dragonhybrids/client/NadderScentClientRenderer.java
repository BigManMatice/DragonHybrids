package com.dragonhybrids.client;

import com.dragonhybrids.DragonHybridsMod;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@EventBusSubscriber(modid = DragonHybridsMod.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
public final class NadderScentClientRenderer {

    private static final double MAX_RANGE = 512.0D;

    private static final class ClientScentTrail {
        final int dragonId;
        int targetEntityId;
        double targetX;
        double targetY;
        double targetZ;
        String category;
        long startGameTime;
        int durationTicks;

        ClientScentTrail(
                int dragonId,
                int targetEntityId,
                double targetX,
                double targetY,
                double targetZ,
                String category,
                long startGameTime,
                int durationTicks
        ) {
            this.dragonId = dragonId;
            this.targetEntityId = targetEntityId;
            this.targetX = targetX;
            this.targetY = targetY;
            this.targetZ = targetZ;
            this.category = category;
            this.startGameTime = startGameTime;
            this.durationTicks = durationTicks;
        }
    }

    private static final Map<Integer, ClientScentTrail> ACTIVE_TRAILS = new ConcurrentHashMap<>();

    private NadderScentClientRenderer() {}

    public static void onScentTrailUpdate(
            int dragonId,
            int targetEntityId,
            double targetX,
            double targetY,
            double targetZ,
            String category,
            int durationTicks
    ) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;

        long now = level.getGameTime();
        ClientScentTrail existing = ACTIVE_TRAILS.get(dragonId);
        if (existing != null
                && existing.targetEntityId == targetEntityId
                && existing.category.equals(category)
                && (now - existing.startGameTime) < existing.durationTicks) {
            existing.targetX = targetX;
            existing.targetY = targetY;
            existing.targetZ = targetZ;
            existing.durationTicks = Math.max(existing.durationTicks, durationTicks);
            return;
        }

        ACTIVE_TRAILS.put(dragonId, new ClientScentTrail(
                dragonId,
                targetEntityId,
                targetX,
                targetY,
                targetZ,
                category == null ? "item" : category,
                now,
                Math.max(40, durationTicks)
        ));
    }

    public static void clearTrail(int dragonId) {
        ACTIVE_TRAILS.remove(dragonId);
    }

    /**
     * Returns 0.0..1.0 sniff animation intensity for FAUNA bone posing, or -1.0f if inactive.
     */
    public static float getSniffAnimProgress(int dragonId, long gameTime, float partialTick) {
        ClientScentTrail trail = ACTIVE_TRAILS.get(dragonId);
        if (trail == null) return -1.0f;
        double elapsed = (gameTime + partialTick) - trail.startGameTime;
        if (elapsed < 0.0D || elapsed > trail.durationTicks) {
            ACTIVE_TRAILS.remove(dragonId);
            return -1.0f;
        }
        return (float) (elapsed / (double) trail.durationTicks);
    }

    public static float[] getCategoryColor(String category, float closeness) {
        float farR = 0.22f, farG = 0.72f, farB = 0.98f; // Block / Item cyan-blue
        if ("mob".equals(category)) {
            farR = 0.18f; farG = 0.92f; farB = 0.46f;   // Emerald green
        } else if ("dragon".equals(category)) {
            farR = 0.84f; farG = 0.30f; farB = 0.98f;   // Royal purple
        } else if ("player".equals(category)) {
            farR = 0.98f; farG = 0.32f; farB = 0.24f;   // Crimson-orange
        }
        float r = Mth.lerp(closeness, farR, 1.00f);
        float g = Mth.lerp(closeness, farG, 0.86f);
        float b = Mth.lerp(closeness, farB, 0.16f);
        return new float[]{r, g, b};
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            ACTIVE_TRAILS.clear();
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (ACTIVE_TRAILS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.isPaused()) return;

        long now = level.getGameTime();
        RandomSource rand = level.random;
        var it = ACTIVE_TRAILS.entrySet().iterator();

        while (it.hasNext()) {
            Map.Entry<Integer, ClientScentTrail> entry = it.next();
            ClientScentTrail trail = entry.getValue();
            if ((now - trail.startGameTime) > trail.durationTicks) {
                it.remove();
                continue;
            }

            Entity dragonEntity = level.getEntity(trail.dragonId);
            if (!(dragonEntity instanceof DragonBase dragon) || !dragon.isAlive()) {
                it.remove();
                continue;
            }

            Vec3 targetPos = resolveTargetPos(level, trail, 1.0f);
            if (targetPos == null) continue;

            // Spawn delicate floating vanilla glow/end-rod wisps around the Nadder's nostrils & target
            if (now % 4 == 0) {
                Vec3 nose = getNadderNosePos(dragon, 1.0f);
                Vec3 toTarget = targetPos.subtract(nose);
                double len = toTarget.length();
                if (len > 0.25D) {
                    Vec3 dir = toTarget.scale(1.0D / len);
                    level.addParticle(
                            ParticleTypes.END_ROD,
                            nose.x + (rand.nextDouble() - 0.5D) * 0.25D,
                            nose.y + (rand.nextDouble() - 0.5D) * 0.20D,
                            nose.z + (rand.nextDouble() - 0.5D) * 0.25D,
                            dir.x * 0.14D,
                            dir.y * 0.14D + 0.015D,
                            dir.z * 0.14D
                    );
                }
            }

            if (now % 6 == 0) {
                double angle = (now * 0.25D) + rand.nextDouble() * Math.PI;
                double radius = 0.55D + rand.nextDouble() * 0.35D;
                level.addParticle(
                        ParticleTypes.GLOW,
                        targetPos.x + Math.cos(angle) * radius,
                        targetPos.y + (rand.nextDouble() - 0.3D) * 0.75D,
                        targetPos.z + Math.sin(angle) * radius,
                        0.0D,
                        0.03D,
                        0.0D
                );
            }
        }
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        if (ACTIVE_TRAILS.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        Player localPlayer = mc.player;
        if (level == null || localPlayer == null) return;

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

        for (ClientScentTrail trail : ACTIVE_TRAILS.values()) {
            double elapsed = time - trail.startGameTime;
            if (elapsed < 0.0D || elapsed > trail.durationTicks) continue;

            Entity dragonEntity = level.getEntity(trail.dragonId);
            if (!(dragonEntity instanceof DragonBase dragon) || !dragon.isAlive()) continue;

            Vec3 targetPos = resolveTargetPos(level, trail, partialTick);
            if (targetPos == null) continue;

            float fadeIn = Mth.clamp((float) (elapsed / 8.0D), 0.0f, 1.0f);
            float fadeOut = Mth.clamp((float) ((trail.durationTicks - elapsed) / 24.0D), 0.0f, 1.0f);
            float masterAlpha = fadeIn * fadeOut;
            if (masterAlpha <= 0.02f) continue;

            Vec3 nosePos = getNadderNosePos(dragon, partialTick);
            double distance = nosePos.distanceTo(targetPos);
            float closeness = 1.0f - Mth.clamp((float) (distance / MAX_RANGE), 0.0f, 1.0f);
            float[] rgb = getCategoryColor(trail.category, closeness);

            // 1. Primary volumetric multi-strand Bezier scent ribbon from Deadly Nadder's nostrils to target
            renderVolumetricScentStream(
                    poseStack,
                    lineBuffer,
                    nosePos,
                    targetPos,
                    dragon.getLookAngle(),
                    time,
                    rgb[0], rgb[1], rgb[2],
                    masterAlpha,
                    true
            );

            // 2. Subtle personal scent thread from the owner/rider so you can follow it even while mounted or looking away
            LivingEntity owner = dragon.getOwner();
            if (owner != null && owner.isAlive() && owner.distanceToSqr(dragon) <= MAX_RANGE * MAX_RANGE) {
                Vec3 ownerStart = owner.getEyePosition(partialTick)
                        .add(owner.getLookAngle().normalize().scale(0.65D))
                        .add(0.0D, -0.32D, 0.0D);
                renderVolumetricScentStream(
                        poseStack,
                        lineBuffer,
                        ownerStart,
                        targetPos,
                        owner.getLookAngle(),
                        time + 11.0D,
                        rgb[0], rgb[1], rgb[2],
                        masterAlpha * 0.45f,
                        false
                );
            }

            // 3. Target Scent Vortex Beacon (counter-rotating rings + rising scent helix around quarry)
            renderTargetScentVortex(
                    poseStack,
                    lineBuffer,
                    targetPos,
                    time,
                    rgb[0], rgb[1], rgb[2],
                    masterAlpha
            );
        }

        bufferSource.endBatch(RenderType.lines());

        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
        poseStack.popPose();
    }

    private static Vec3 getNadderNosePos(DragonBase dragon, float partialTick) {
        Vec3 look = dragon.getViewVector(partialTick).normalize();
        return dragon.getEyePosition(partialTick)
                .add(look.scale(dragon.getBbWidth() * 0.78D + 0.30D))
                .add(0.0D, -0.10D, 0.0D);
    }

    private static Vec3 resolveTargetPos(ClientLevel level, ClientScentTrail trail, float partialTick) {
        if (trail.targetEntityId >= 0) {
            Entity target = level.getEntity(trail.targetEntityId);
            if (target != null && target.isAlive()) {
                Vec3 pos = target.getPosition(partialTick).add(0.0D, target.getBbHeight() * 0.55D, 0.0D);
                trail.targetX = pos.x;
                trail.targetY = pos.y;
                trail.targetZ = pos.z;
                return pos;
            }
        }
        return new Vec3(trail.targetX, trail.targetY, trail.targetZ);
    }

    private static void renderVolumetricScentStream(
            PoseStack poseStack,
            VertexConsumer buffer,
            Vec3 start,
            Vec3 end,
            Vec3 initialLook,
            double time,
            float r,
            float g,
            float b,
            float alpha,
            boolean primary
    ) {
        Vec3 delta = end.subtract(start);
        double totalDist = delta.length();
        if (totalDist < 0.4D) return;

        Vec3 dir = delta.scale(1.0D / totalDist);
        Vec3 upRef = Math.abs(dir.y) > 0.92D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 right = dir.cross(upRef).normalize();
        Vec3 up = right.cross(dir).normalize();

        // Cubic Bezier control points so the scent stream arcs gracefully out of the nostrils before curving toward the quarry
        double leadDist = Math.min(totalDist * 0.28D, 12.0D);
        Vec3 p0 = start;
        Vec3 p1 = start.add(initialLook.normalize().scale(leadDist)).add(0.0D, 0.45D, 0.0D);
        Vec3 p2 = start.lerp(end, 0.68D).add(0.0D, Math.min(3.5D, totalDist * 0.06D), 0.0D);
        Vec3 p3 = end;

        int segments = Mth.clamp((int) (totalDist * 1.15D), 28, primary ? 180 : 96);
        Matrix4f pose = poseStack.last().pose();

        Vec3 prevCore = null;
        Vec3 prevHelixA = null;
        Vec3 prevHelixB = null;
        Vector3f prevNormal = new Vector3f(0.0f, 1.0f, 0.0f);

        for (int i = 0; i <= segments; i++) {
            float t = (float) i / (float) segments;
            Vec3 base = evalCubicBezier(p0, p1, p2, p3, t);

            // Organic wind drift wave
            double envelope = Math.sin(t * Math.PI);
            double driftPhase = t * Math.PI * 5.0D - time * 0.14D;
            double swayX = Math.sin(driftPhase) * 0.24D * envelope;
            double swayY = Math.cos(driftPhase * 0.85D) * 0.18D * envelope;
            Vec3 core = base.add(right.scale(swayX)).add(up.scale(swayY));

            // Traveling bright scent pulse wave moving from dragon -> target
            double pulseWave = 0.5D + 0.5D * Math.sin(t * Math.PI * 8.0D - time * 0.34D);
            float pulseBoost = (float) Math.pow(pulseWave, 3.0D);

            float pr = Mth.clamp(r + (1.0f - r) * pulseBoost * 0.65f, 0.0f, 1.0f);
            float pg = Mth.clamp(g + (1.0f - g) * pulseBoost * 0.65f, 0.0f, 1.0f);
            float pb = Mth.clamp(b + (1.0f - b) * pulseBoost * 0.65f, 0.0f, 1.0f);
            float segAlpha = Mth.clamp(alpha * (0.42f + 0.55f * pulseBoost) * (1.0f - 0.18f * t), 0.0f, 0.96f);

            // Twin spiraling scent wisps orbiting around the core ribbon
            double helixRadius = (primary ? 0.22D : 0.12D) * (0.35D + 0.65D * envelope);
            double helixAngle = t * Math.PI * 10.0D - time * 0.22D;
            Vec3 offsetA = right.scale(Math.cos(helixAngle) * helixRadius).add(up.scale(Math.sin(helixAngle) * helixRadius));
            Vec3 helixA = core.add(offsetA);
            Vec3 helixB = core.subtract(offsetA);

            if (prevCore != null) {
                Vector3f normal = computeSegmentNormal(prevCore, core, prevNormal);
                prevNormal = normal;

                // Core stream line
                emitLine(buffer, pose, prevCore, core, normal, pr, pg, pb, segAlpha);

                if (primary) {
                    // Twin spiraling scent threads
                    float wispAlpha = segAlpha * 0.68f;
                    emitLine(buffer, pose, prevHelixA, helixA, normal, pr, pg, pb, wispAlpha);
                    emitLine(buffer, pose, prevHelixB, helixB, normal, r, g, b, wispAlpha * 0.85f);
                }
            }

            prevCore = core;
            prevHelixA = helixA;
            prevHelixB = helixB;
        }
    }

    private static void renderTargetScentVortex(
            PoseStack poseStack,
            VertexConsumer buffer,
            Vec3 center,
            double time,
            float r,
            float g,
            float b,
            float alpha
    ) {
        Matrix4f pose = poseStack.last().pose();
        int ringSteps = 28;

        for (int ring = 0; ring < 2; ring++) {
            double dirSign = ring == 0 ? 1.0D : -1.0D;
            double radius = ring == 0 ? 0.75D : 1.05D;
            double yOffset = ring == 0
                    ? Math.sin(time * 0.15D) * 0.25D
                    : -0.20D + ((time * 0.05D) % 1.2D);
            float ringAlpha = Mth.clamp(alpha * (ring == 0 ? 0.88f : 0.55f), 0.0f, 0.95f);

            Vec3 prev = null;
            Vector3f prevNormal = new Vector3f(0.0f, 1.0f, 0.0f);
            for (int i = 0; i <= ringSteps; i++) {
                double theta = ((double) i / (double) ringSteps) * Math.PI * 2.0D + time * 0.16D * dirSign;
                Vec3 pt = new Vec3(
                        center.x + Math.cos(theta) * radius,
                        center.y + yOffset + Math.sin(theta * 2.0D + time * 0.2D) * 0.08D,
                        center.z + Math.sin(theta) * radius
                );
                if (prev != null) {
                    Vector3f normal = computeSegmentNormal(prev, pt, prevNormal);
                    prevNormal = normal;
                    emitLine(buffer, pose, prev, pt, normal, r, g, b, ringAlpha);
                }
                prev = pt;
            }
        }
    }

    private static Vec3 evalCubicBezier(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float t) {
        float u = 1.0f - t;
        float tt = t * t;
        float uu = u * u;
        float uuu = uu * u;
        float ttt = tt * t;

        return p0.scale(uuu)
                .add(p1.scale(3.0f * uu * t))
                .add(p2.scale(3.0f * u * tt))
                .add(p3.scale(ttt));
    }

    private static Vector3f computeSegmentNormal(Vec3 a, Vec3 b, Vector3f fallback) {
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