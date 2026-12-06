package com.dragonhybrids.client;

import com.dragonhybrids.DragonHybridsMod;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import it.unimi.dsi.fastutil.bytes.ByteArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;

@EventBusSubscriber(modid = DragonHybridsMod.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
public final class CaveEchoClientRenderer {

    private static final double PROXIMITY_RADIUS = 64.0D;
    private static final int MAX_CAVE_AIR_NODES = 400000;
    private static final long FRAME_SCAN_BUDGET_NANOS = 1_500_000L; // 1.5 ms max per frame -> zero freeze frame
    private static final float SURFACE_EPS = 0.006f;
    private static final float MAX_SILHOUETTE_CAMERA_DIST = 22.0f;

    private static final class EchoRenderTypes extends RenderStateShard {
        private EchoRenderTypes(String name, Runnable setup, Runnable clear) {
            super(name, setup, clear);
        }

        static final RenderType OCCLUDED_SILHOUETTE_LINES = RenderType.create(
                "dragonhybrids_echo_silhouette_lines",
                DefaultVertexFormat.POSITION_COLOR_NORMAL,
                VertexFormat.Mode.LINES,
                1536,
                false,
                false,
                RenderType.CompositeState.builder()
                        .setShaderState(RENDERTYPE_LINES_SHADER)
                        .setLineState(new LineStateShard(OptionalDouble.of(1.0D)))
                        .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setOutputState(MAIN_TARGET)
                        .setWriteMaskState(COLOR_WRITE)
                        .setCullState(NO_CULL)
                        .setDepthTestState(new DepthTestStateShard("greater", GL11.GL_GREATER))
                        .createCompositeState(false)
        );
    }

    private record ConnectedLine(
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float distance,
            boolean cornerOrTurn
    ) {}

    /**
     * Incremental, time-sliced BFS scanner that expands shell-by-shell across frames
     * so large caves never cause a single-frame freeze.
     */
    private static final class IncrementalCaveScanner {
        final BlockPos origin;
        LongOpenHashSet visitedAir = new LongOpenHashSet(16384);
        LongArrayFIFOQueue queue = new LongArrayFIFOQueue(8192);
        Long2ByteOpenHashMap exposedFaceMasks = new Long2ByteOpenHashMap(16384);
        final List<LongArrayList> shellBlockKeys = new ArrayList<>(128);
        final List<ByteArrayList> shellFaceOrds = new ArrayList<>(128);

        int finalizedShell = -1;
        int highestShellSeen = 0;
        float maxFoundDistance = 16.0f;
        boolean scanComplete = false;

        private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        private final BlockPos.MutableBlockPos neighbor = new BlockPos.MutableBlockPos();
        private final BlockPos.MutableBlockPos airPos = new BlockPos.MutableBlockPos();
        private final BlockPos.MutableBlockPos adjAir = new BlockPos.MutableBlockPos();
        private final BlockPos.MutableBlockPos adjSolid = new BlockPos.MutableBlockPos();
        private final BlockPos.MutableBlockPos deepTurnAir = new BlockPos.MutableBlockPos();

        IncrementalCaveScanner(ClientLevel level, BlockPos startPos) {
            this.origin = isPassable(level, startPos) ? startPos : findNearestPassable(level, startPos);
            this.exposedFaceMasks.defaultReturnValue((byte) 0);
            long startKey = this.origin.asLong();
            this.visitedAir.add(startKey);
            this.queue.enqueue(startKey);
        }

        private void recordFace(int shell, long blockKey, byte faceOrd) {
            while (shellBlockKeys.size() <= shell) {
                shellBlockKeys.add(null);
                shellFaceOrds.add(null);
            }
            LongArrayList keys = shellBlockKeys.get(shell);
            ByteArrayList ords = shellFaceOrds.get(shell);
            if (keys == null) {
                keys = new LongArrayList(256);
                ords = new ByteArrayList(256);
                shellBlockKeys.set(shell, keys);
                shellFaceOrds.set(shell, ords);
            }
            keys.add(blockKey);
            ords.add(faceOrd);
        }

        void step(ClientLevel level, long budgetNanos, List<ConnectedLine> outSurfaceLines, List<ConnectedLine> outSilhouetteLines) {
            if (scanComplete) return;

            long deadline = System.nanoTime() + budgetNanos;
            int opsSinceClockCheck = 0;

            while (!queue.isEmpty() && visitedAir.size() < MAX_CAVE_AIR_NODES) {
                if ((++opsSinceClockCheck & 127) == 0 && System.nanoTime() >= deadline) {
                    break;
                }

                long packed = queue.dequeueLong();
                cursor.set(packed);

                int dx0 = cursor.getX() - origin.getX();
                int dy0 = cursor.getY() - origin.getY();
                int dz0 = cursor.getZ() - origin.getZ();
                int shell = Math.abs(dx0) + Math.abs(dy0) + Math.abs(dz0);
                if (shell > highestShellSeen) {
                    highestShellSeen = shell;
                }

                float dist = (float) Math.sqrt(dx0 * dx0 + dy0 * dy0 + dz0 * dz0);
                if (dist > maxFoundDistance) {
                    maxFoundDistance = dist;
                }

                // Every shell <= shell - 3 now has all neighboring solid faces discovered
                while (finalizedShell < shell - 3) {
                    finalizedShell++;
                    flushShell(level, finalizedShell, outSurfaceLines, outSilhouetteLines);
                }

                for (Direction dirToSolid : Direction.values()) {
                    neighbor.setWithOffset(cursor, dirToSolid);
                    if (!level.isLoaded(neighbor)) continue;

                    if (isPassable(level, neighbor)) {
                        if (!isOpenSurfaceSky(level, neighbor)) {
                            long nKey = neighbor.asLong();
                            if (visitedAir.add(nKey)) {
                                queue.enqueue(nKey);
                            }
                        }
                    } else {
                        Direction faceToAir = dirToSolid.getOpposite();
                        byte faceOrd = (byte) faceToAir.ordinal();
                        long blockKey = neighbor.asLong();
                        byte currentMask = exposedFaceMasks.get(blockKey);
                        byte bit = (byte) (1 << faceOrd);
                        if ((currentMask & bit) == 0) {
                            exposedFaceMasks.put(blockKey, (byte) (currentMask | bit));
                            recordFace(shell, blockKey, faceOrd);
                        }
                    }
                }
            }

            if (queue.isEmpty() || visitedAir.size() >= MAX_CAVE_AIR_NODES) {
                while (finalizedShell + 1 < shellBlockKeys.size()) {
                    if (System.nanoTime() >= deadline && finalizedShell >= 0) {
                        return;
                    }
                    finalizedShell++;
                    flushShell(level, finalizedShell, outSurfaceLines, outSilhouetteLines);
                }
                scanComplete = true;
                visitedAir = null;
                queue = null;
                exposedFaceMasks = null;
                shellBlockKeys.clear();
                shellFaceOrds.clear();
            }
        }

        private void flushShell(
                ClientLevel level,
                int shellIndex,
                List<ConnectedLine> outSurfaceLines,
                List<ConnectedLine> outSilhouetteLines
        ) {
            if (shellIndex < 0 || shellIndex >= shellBlockKeys.size()) return;
            LongArrayList keys = shellBlockKeys.get(shellIndex);
            ByteArrayList ords = shellFaceOrds.get(shellIndex);
            if (keys == null || keys.isEmpty()) return;

            Long2ObjectOpenHashMap<IntArrayList> surfaceGroups = new Long2ObjectOpenHashMap<>(256);
            Long2ObjectOpenHashMap<IntArrayList> silhouetteGroups = new Long2ObjectOpenHashMap<>(64);
            Direction[] dirs = Direction.values();

            for (int i = 0; i < keys.size(); i++) {
                long blockKey = keys.getLong(i);
                Direction faceNormal = dirs[ords.getByte(i)];
                int bx = BlockPos.getX(blockKey);
                int by = BlockPos.getY(blockKey);
                int bz = BlockPos.getZ(blockKey);

                Direction dirToSolid = faceNormal.getOpposite();
                airPos.set(bx + faceNormal.getStepX(), by + faceNormal.getStepY(), bz + faceNormal.getStepZ());
                boolean holeOrTurn = isHoleOrTurnCorner(level, airPos, dirToSolid);

                for (Direction edgeSide : dirs) {
                    if (edgeSide.getAxis() == faceNormal.getAxis()) continue;

                    int nx = bx + edgeSide.getStepX();
                    int ny = by + edgeSide.getStepY();
                    int nz = bz + edgeSide.getStepZ();

                    if (hasExposedFace(exposedFaceMasks, nx, ny, nz, faceNormal)) {
                        continue;
                    }

                    int perpSolidX = bx + faceNormal.getStepX() + edgeSide.getStepX();
                    int perpSolidY = by + faceNormal.getStepY() + edgeSide.getStepY();
                    int perpSolidZ = bz + faceNormal.getStepZ() + edgeSide.getStepZ();
                    Direction perpFaceNormal = edgeSide.getOpposite();
                    boolean isConcaveCrease = hasExposedFace(exposedFaceMasks, perpSolidX, perpSolidY, perpSolidZ, perpFaceNormal);

                    if (isConcaveCrease && faceNormal.ordinal() > perpFaceNormal.ordinal()) {
                        continue;
                    }

                    Direction.Axis lineAxis = remainingAxis(faceNormal.getAxis(), edgeSide.getAxis());
                    int planeFaceCoord = coordAlong(bx, by, bz, faceNormal.getAxis());
                    int planeSideCoord = coordAlong(bx, by, bz, edgeSide.getAxis());
                    int startCoord = coordAlong(bx, by, bz, lineAxis);

                    long groupKey = packGroupKey(faceNormal, edgeSide, planeFaceCoord, planeSideCoord, isConcaveCrease);

                    adjAir.setWithOffset(airPos, edgeSide);
                    adjSolid.set(nx, ny, nz);
                    boolean airContinues = level.isLoaded(adjAir) && isPassable(level, adjAir);
                    boolean solidContinues = level.isLoaded(adjSolid) && !isPassable(level, adjSolid);
                    boolean isConvexEdge = airContinues && !solidContinues;

                    int packedSeg = (startCoord << 1) | ((isConvexEdge || holeOrTurn) ? 1 : 0);
                    IntArrayList list = surfaceGroups.get(groupKey);
                    if (list == null) {
                        list = new IntArrayList(4);
                        surfaceGroups.put(groupKey, list);
                    }
                    list.add(packedSeg);

                    if (isConvexEdge) {
                        deepTurnAir.setWithOffset(adjSolid, edgeSide);
                        boolean opensAroundCorner = level.isLoaded(deepTurnAir) && isPassable(level, deepTurnAir);
                        if (opensAroundCorner || holeOrTurn) {
                            IntArrayList silList = silhouetteGroups.get(groupKey);
                            if (silList == null) {
                                silList = new IntArrayList(4);
                                silhouetteGroups.put(groupKey, silList);
                            }
                            silList.add((startCoord << 1) | 1);
                        }
                    }
                }
            }

            mergeGroupsIntoLines(surfaceGroups, origin, outSurfaceLines);
            mergeGroupsIntoLines(silhouetteGroups, origin, outSilhouetteLines);

            shellBlockKeys.set(shellIndex, null);
            shellFaceOrds.set(shellIndex, null);
        }
    }

    private static volatile ActiveEcho activeEcho = null;

    private static final class ActiveEcho {
        final int dragonId;
        final Vec3 origin;
        final long startGameTime;
        final int durationTicks;
        final IncrementalCaveScanner scanner;
        final List<ConnectedLine> surfaceLines = new ArrayList<>(4096);
        final List<ConnectedLine> silhouetteLines = new ArrayList<>(1024);

        ActiveEcho(
                int dragonId,
                Vec3 origin,
                long startGameTime,
                int durationTicks,
                IncrementalCaveScanner scanner
        ) {
            this.dragonId = dragonId;
            this.origin = origin;
            this.startGameTime = startGameTime;
            this.durationTicks = durationTicks;
            this.scanner = scanner;
        }
    }

    private CaveEchoClientRenderer() {}

    public static void onEchoPulse(
            int dragonId,
            double originX,
            double originY,
            double originZ,
            long serverGameTime,
            int durationTicks
    ) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        Player player = mc.player;
        if (level == null || player == null) return;

        Vec3 origin = new Vec3(originX, originY, originZ);
        if (player.position().distanceToSqr(origin) > PROXIMITY_RADIUS * PROXIMITY_RADIUS) {
            return;
        }

        BlockPos startPos = BlockPos.containing(origin);
        IncrementalCaveScanner scanner = new IncrementalCaveScanner(level, startPos);
        ActiveEcho echo = new ActiveEcho(
                dragonId,
                origin,
                level.getGameTime(),
                Math.max(60, durationTicks),
                scanner
        );

        // Prime the immediate surroundings within a strict 1.5 ms budget so there is zero freeze frame
        scanner.step(level, FRAME_SCAN_BUDGET_NANOS, echo.surfaceLines, echo.silhouetteLines);
        activeEcho = echo;
    }

    public static float getReverseBlindnessStrength(float partialTick) {
        ActiveEcho echo = activeEcho;
        if (echo == null) return 0.0f;

        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        Player player = mc.player;
        if (level == null || player == null) {
            activeEcho = null;
            return 0.0f;
        }

        double elapsed = (level.getGameTime() + partialTick) - echo.startGameTime;
        if (elapsed < 0.0D || elapsed > echo.durationTicks) {
            activeEcho = null;
            return 0.0f;
        }

        Vec3 dragonPos = echo.origin;
        Entity dragon = level.getEntity(echo.dragonId);
        if (dragon != null && dragon.isAlive()) {
            dragonPos = dragon.getEyePosition(partialTick);
        }

        double distSq = player.position().distanceToSqr(dragonPos);
        if (distSq > PROXIMITY_RADIUS * PROXIMITY_RADIUS) {
            return 0.0f;
        }

        float proximityFactor = 1.0f - (float) (Math.sqrt(distSq) / PROXIMITY_RADIUS) * 0.20f;
        float fadeIn = Mth.clamp((float) (elapsed / 8.0D), 0.0f, 1.0f);
        float fadeOut = Mth.clamp((float) ((echo.durationTicks - elapsed) / 30.0D), 0.0f, 1.0f);
        return Mth.clamp(fadeIn * fadeOut * proximityFactor, 0.0f, 1.0f);
    }

    private static boolean hasExposedFace(Long2ByteOpenHashMap faceMasks, int x, int y, int z, Direction faceNormal) {
        if (faceMasks == null) return false;
        byte mask = faceMasks.get(BlockPos.asLong(x, y, z));
        return (mask & (1 << faceNormal.ordinal())) != 0;
    }

    private static long packGroupKey(
            Direction faceNormal,
            Direction edgeSide,
            int planeFaceCoord,
            int planeSideCoord,
            boolean isConcaveCrease
    ) {
        long meta = (faceNormal.ordinal() & 7L)
                | ((edgeSide.ordinal() & 7L) << 3)
                | (isConcaveCrease ? (1L << 6) : 0L);
        long faceBits = (planeFaceCoord & 0xFFFFFFFL);
        long sideBits = (planeSideCoord & 0xFFFFFFFL);
        return (meta << 56) | (faceBits << 28) | sideBits;
    }

    private static void mergeGroupsIntoLines(
            Long2ObjectOpenHashMap<IntArrayList> groups,
            BlockPos origin,
            List<ConnectedLine> outLines
    ) {
        Direction[] dirs = Direction.values();
        for (var entry : groups.long2ObjectEntrySet()) {
            long key = entry.getLongKey();
            IntArrayList segments = entry.getValue();
            if (segments.isEmpty()) continue;

            segments.sort(null);

            int meta = (int) (key >>> 56);
            Direction faceNormal = dirs[meta & 7];
            Direction edgeSide = dirs[(meta >>> 3) & 7];
            boolean isConcaveCrease = ((meta >>> 6) & 1) != 0;

            int rawFace = (int) ((key >>> 28) & 0xFFFFFFFL);
            int planeFaceCoord = (rawFace << 4) >> 4;
            int rawSide = (int) (key & 0xFFFFFFFL);
            int planeSideCoord = (rawSide << 4) >> 4;

            int first = segments.getInt(0);
            int runStart = first >> 1;
            int runEnd = runStart + 1;
            boolean runTurn = (first & 1) != 0;

            for (int i = 1; i < segments.size(); i++) {
                int packed = segments.getInt(i);
                int coord = packed >> 1;
                boolean turn = (packed & 1) != 0;
                if (coord == runEnd) {
                    runEnd = coord + 1;
                    runTurn = runTurn || turn;
                } else if (coord > runEnd) {
                    outLines.add(buildLineSegment(faceNormal, edgeSide, planeFaceCoord, planeSideCoord, isConcaveCrease, runStart, runEnd, origin, runTurn));
                    runStart = coord;
                    runEnd = runStart + 1;
                    runTurn = turn;
                }
            }
            outLines.add(buildLineSegment(faceNormal, edgeSide, planeFaceCoord, planeSideCoord, isConcaveCrease, runStart, runEnd, origin, runTurn));
        }
    }

    private static ConnectedLine buildLineSegment(
            Direction faceNormal,
            Direction edgeSide,
            int planeFaceCoord,
            int planeSideCoord,
            boolean isConcaveCrease,
            int runStart,
            int runEnd,
            BlockPos origin,
            boolean cornerOrTurn
    ) {
        Direction.Axis lineAxis = remainingAxis(faceNormal.getAxis(), edgeSide.getAxis());

        float facePos = planeFaceCoord
                + (faceNormal.getAxisDirection() == Direction.AxisDirection.POSITIVE ? (1.0f + SURFACE_EPS) : -SURFACE_EPS);

        float sideOffset = isConcaveCrease
                ? (edgeSide.getAxisDirection() == Direction.AxisDirection.POSITIVE ? -SURFACE_EPS : SURFACE_EPS)
                : 0.0f;
        float sidePos = planeSideCoord
                + (edgeSide.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1.0f : 0.0f)
                + sideOffset;

        float x1 = 0, y1 = 0, z1 = 0;
        float x2 = 0, y2 = 0, z2 = 0;

        switch (faceNormal.getAxis()) {
            case X -> x1 = x2 = facePos;
            case Y -> y1 = y2 = facePos;
            case Z -> z1 = z2 = facePos;
        }
        switch (edgeSide.getAxis()) {
            case X -> x1 = x2 = sidePos;
            case Y -> y1 = y2 = sidePos;
            case Z -> z1 = z2 = sidePos;
        }
        switch (lineAxis) {
            case X -> { x1 = runStart; x2 = runEnd; }
            case Y -> { y1 = runStart; y2 = runEnd; }
            case Z -> { z1 = runStart; z2 = runEnd; }
        }

        float dist = distancePointToSegment(
                origin.getX() + 0.5f,
                origin.getY() + 0.5f,
                origin.getZ() + 0.5f,
                x1, y1, z1, x2, y2, z2
        );

        return new ConnectedLine(x1, y1, z1, x2, y2, z2, dist, cornerOrTurn);
    }

    private static float distancePointToSegment(
            float px, float py, float pz,
            float ax, float ay, float az,
            float bx, float by, float bz
    ) {
        float vx = bx - ax;
        float vy = by - ay;
        float vz = bz - az;
        float wx = px - ax;
        float wy = py - ay;
        float wz = pz - az;

        float c1 = wx * vx + wy * vy + wz * vz;
        if (c1 <= 0.0f) {
            return (float) Math.sqrt(wx * wx + wy * wy + wz * wz);
        }
        float c2 = vx * vx + vy * vy + vz * vz;
        if (c2 <= c1) {
            float dx = px - bx;
            float dy = py - by;
            float dz = pz - bz;
            return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
        float t = c1 / c2;
        float dx = px - (ax + t * vx);
        float dy = py - (ay + t * vy);
        float dz = pz - (az + t * vz);
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static Direction.Axis remainingAxis(Direction.Axis a, Direction.Axis b) {
        for (Direction.Axis axis : Direction.Axis.values()) {
            if (axis != a && axis != b) return axis;
        }
        return Direction.Axis.Y;
    }

    private static int coordAlong(int x, int y, int z, Direction.Axis axis) {
        return switch (axis) {
            case X -> x;
            case Y -> y;
            case Z -> z;
        };
    }

    private static boolean isHoleOrTurnCorner(ClientLevel level, BlockPos airPos, Direction wallDir) {
        if (wallDir == Direction.DOWN) {
            for (Direction horiz : Direction.Plane.HORIZONTAL) {
                BlockPos side = airPos.relative(horiz);
                if (isPassable(level, side) && isPassable(level, side.below()) && isPassable(level, side.below(2))) {
                    return true;
                }
            }
        } else if (wallDir == Direction.UP) {
            for (Direction horiz : Direction.Plane.HORIZONTAL) {
                BlockPos side = airPos.relative(horiz);
                if (isPassable(level, side) && isPassable(level, side.above()) && isPassable(level, side.above(2))) {
                    return true;
                }
            }
        } else {
            Direction left = wallDir.getCounterClockWise();
            Direction right = wallDir.getClockWise();
            BlockPos forward = airPos.relative(wallDir);
            if ((isPassable(level, airPos.relative(left)) && isPassable(level, forward.relative(left)))
                    || (isPassable(level, airPos.relative(right)) && isPassable(level, forward.relative(right)))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isOpenSurfaceSky(ClientLevel level, BlockPos pos) {
        return pos.getY() >= level.getSeaLevel() - 4
                && level.canSeeSky(pos)
                && level.getBrightness(LightLayer.SKY, pos) >= 12;
    }

    private static BlockPos findNearestPassable(ClientLevel level, BlockPos center) {
        for (int r = 1; r <= 3; r++) {
            for (BlockPos pos : BlockPos.betweenClosed(center.offset(-r, -r, -r), center.offset(r, r, r))) {
                if (isPassable(level, pos)) {
                    return pos.immutable();
                }
            }
        }
        return center;
    }

    private static boolean isPassable(ClientLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) return true;
        return !state.isSolidRender(level, pos) && state.getCollisionShape(level, pos).isEmpty();
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            activeEcho = null;
        }
    }

    @SubscribeEvent
    public static void onRenderFog(ViewportEvent.RenderFog event) {
        float strength = getReverseBlindnessStrength((float) event.getPartialTick());
        ActiveEcho echo = activeEcho;
        if (strength <= 0.01f || echo == null) return;

        float maxView = Math.max(256.0f, echo.scanner.maxFoundDistance + 48.0f);
        float targetNear = Mth.lerp(strength, event.getNearPlaneDistance(), maxView * 0.5f);
        float targetFar = Mth.lerp(strength, event.getFarPlaneDistance(), maxView);
        event.setNearPlaneDistance(Math.max(event.getNearPlaneDistance(), targetNear));
        event.setFarPlaneDistance(Math.max(event.getFarPlaneDistance(), targetFar));
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onComputeFogColor(ViewportEvent.ComputeFogColor event) {
        float strength = getReverseBlindnessStrength((float) event.getPartialTick());
        if (strength <= 0.01f) return;

        Minecraft mc = Minecraft.getInstance();
        float time = mc.level != null ? (mc.level.getGameTime() + (float) event.getPartialTick()) * 0.06f : 0.0f;
        float cyanness = 0.5f + 0.5f * Mth.sin(time);

        float targetR = Mth.lerp(cyanness, 0.42f, 0.12f);
        float targetG = Mth.lerp(cyanness, 0.18f, 0.58f);
        float targetB = Mth.lerp(cyanness, 0.68f, 0.72f);

        float blend = strength * 0.55f;
        event.setRed(Mth.lerp(blend, event.getRed(), targetR));
        event.setGreen(Mth.lerp(blend, event.getGreen(), targetG));
        event.setBlue(Mth.lerp(blend, event.getBlue(), targetB));
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;

        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float strength = getReverseBlindnessStrength(partialTick);
        ActiveEcho echo = activeEcho;
        if (strength <= 0.01f || echo == null) return;

        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;

        // Advance background cave scan up to 1.5 ms per frame so there is zero frame hitch
        if (!echo.scanner.scanComplete) {
            echo.scanner.step(level, FRAME_SCAN_BUDGET_NANOS, echo.surfaceLines, echo.silhouetteLines);
        }

        if (echo.surfaceLines.isEmpty()) return;

        double elapsed = (level.getGameTime() + partialTick) - echo.startGameTime;
        float waveSpeed = Math.max(4.0f, echo.scanner.maxFoundDistance / Math.max(16.0f, echo.durationTicks * 0.30f));
        float rawWaveRadius = (float) (elapsed * waveSpeed);
        float readyLimit = echo.scanner.scanComplete
                ? Float.MAX_VALUE
                : Math.max(8.0f, (echo.scanner.finalizedShell + 1) * 0.85f);
        float waveRadius = Math.min(rawWaveRadius, readyLimit);

        Camera camera = event.getCamera();
        Vec3 camPos = camera.getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();

        poseStack.pushPose();
        poseStack.translate(-camPos.x, -camPos.y, -camPos.z);
        Matrix4f mat = poseStack.last().pose();

        // PASS 1: Direct line-of-sight Connected-Glasses outlines
        VertexConsumer visibleLines = bufferSource.getBuffer(RenderType.lines());

        for (int i = 0; i < echo.surfaceLines.size(); i++) {
            ConnectedLine line = echo.surfaceLines.get(i);
            if (line.distance > waveRadius) continue;

            float distFromFront = waveRadius - line.distance;
            float crest = distFromFront < 6.0f ? (1.0f - distFromFront / 6.0f) : 0.0f;

            float phase = (line.distance * 0.22f) - (float) (elapsed * 0.14D);
            float cyanMix = line.cornerOrTurn
                    ? 0.65f + 0.35f * Mth.sin(phase)
                    : 0.48f + 0.45f * Mth.sin(phase);

            float r = Mth.lerp(cyanMix, 0.68f, 0.05f);
            float g = Mth.lerp(cyanMix, 0.28f, 0.96f);
            float b = Mth.lerp(cyanMix, 0.98f, 1.00f);

            float baseAlpha = line.cornerOrTurn ? 0.62f : 0.42f;
            float alpha = Mth.clamp((baseAlpha + crest * 0.36f) * strength, 0.0f, 0.94f);
            if (alpha <= 0.02f) continue;

            emitLine(visibleLines, mat, line.x1, line.y1, line.z1, line.x2, line.y2, line.z2, r, g, b, alpha);
        }

        bufferSource.endBatch(RenderType.lines());

        // PASS 2: Subtle around-the-corner turn silhouette
        if (!echo.silhouetteLines.isEmpty()) {
            VertexConsumer cornerSilhouette = bufferSource.getBuffer(EchoRenderTypes.OCCLUDED_SILHOUETTE_LINES);

            for (int i = 0; i < echo.silhouetteLines.size(); i++) {
                ConnectedLine line = echo.silhouetteLines.get(i);
                if (line.distance > waveRadius) continue;

                float camDist = distancePointToSegment(
                        (float) camPos.x, (float) camPos.y, (float) camPos.z,
                        line.x1, line.y1, line.z1, line.x2, line.y2, line.z2
                );
                if (camDist > MAX_SILHOUETTE_CAMERA_DIST) continue;

                float distanceFade = 1.0f - (camDist / MAX_SILHOUETTE_CAMERA_DIST);
                distanceFade *= distanceFade;

                float distFromFront = waveRadius - line.distance;
                float crest = distFromFront < 5.0f ? (1.0f - distFromFront / 5.0f) : 0.0f;

                float phase = (line.distance * 0.20f) - (float) (elapsed * 0.14D);
                float cyanMix = 0.40f + 0.40f * Mth.sin(phase);

                float r = Mth.lerp(cyanMix, 0.58f, 0.14f);
                float g = Mth.lerp(cyanMix, 0.24f, 0.82f);
                float b = Mth.lerp(cyanMix, 0.92f, 0.96f);

                float alpha = Mth.clamp((0.05f + crest * 0.06f) * distanceFade * strength, 0.0f, 0.12f);
                if (alpha <= 0.008f) continue;

                emitLine(cornerSilhouette, mat, line.x1, line.y1, line.z1, line.x2, line.y2, line.z2, r, g, b, alpha);
            }

            bufferSource.endBatch(EchoRenderTypes.OCCLUDED_SILHOUETTE_LINES);
        }

        poseStack.popPose();
    }

    private static void emitLine(
            VertexConsumer consumer,
            Matrix4f mat,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float r, float g, float b, float a
    ) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float dz = z2 - z1;
        float invLen = Mth.invSqrt(dx * dx + dy * dy + dz * dz);
        float nx = dx * invLen;
        float ny = dy * invLen;
        float nz = dz * invLen;

        consumer.addVertex(mat, x1, y1, z1).setColor(r, g, b, a).setNormal(nx, ny, nz);
        consumer.addVertex(mat, x2, y2, z2).setColor(r, g, b, a).setNormal(nx, ny, nz);
    }

    @SubscribeEvent
    public static void onRenderGuiOverlay(RenderGuiLayerEvent.Post event) {
        if (!event.getName().equals(VanillaGuiLayers.CAMERA_OVERLAYS)) return;

        Minecraft mc = Minecraft.getInstance();
        float partialTick = mc.getTimer().getGameTimeDeltaPartialTick(false);
        float strength = getReverseBlindnessStrength(partialTick);
        if (strength <= 0.01f) return;

        GuiGraphics graphics = event.getGuiGraphics();
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();

        float time = mc.level != null ? (mc.level.getGameTime() + partialTick) * 0.08f : 0.0f;
        float pulse = 0.5f + 0.5f * Mth.sin(time);

        int alpha = (int) (strength * 36.0f);
        int topColor = (alpha << 24) | (pulse > 0.5f ? 0x00E5FF : 0x9333EA);
        int bottomColor = (alpha << 24) | (pulse > 0.5f ? 0x9333EA : 0x00E5FF);

        graphics.fillGradient(0, 0, width, height, topColor, bottomColor);
    }
}