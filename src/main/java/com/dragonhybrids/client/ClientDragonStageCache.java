package com.dragonhybrids.client;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;

public final class ClientDragonStageCache {

    private static final Int2IntOpenHashMap STAGE_BY_ENTITY_ID = new Int2IntOpenHashMap();
    private static final Int2IntOpenHashMap XP_BY_ENTITY_ID = new Int2IntOpenHashMap();

    static {
        STAGE_BY_ENTITY_ID.defaultReturnValue(-1);
        XP_BY_ENTITY_ID.defaultReturnValue(-1);
    }

    private ClientDragonStageCache() {}

    public static void update(int entityId, int stage, int growthXp) {
        STAGE_BY_ENTITY_ID.put(entityId, stage);
        XP_BY_ENTITY_ID.put(entityId, growthXp);
    }

    public static int getStage(DragonBase dragon) {
        int cached = STAGE_BY_ENTITY_ID.get(dragon.getId());
        if (cached >= 1 && cached <= 5) {
            return cached;
        }
        // Fallback estimate from synced MaxHealth attribute if packet hasn't arrived yet
        double maxHp = dragon.getMaxHealth();
        if (maxHp <= 35.0D) return 1;
        if (maxHp <= 130.0D) return 2;
        if (maxHp <= 260.0D) return 3;
        if (maxHp <= 410.0D) return 4;
        return 5;
    }

    public static int getGrowthPercent(DragonBase dragon) {
        int xp = XP_BY_ENTITY_ID.get(dragon.getId());
        if (xp >= 0) {
            return Math.min(100, Math.max(0, (int) Math.round((xp / 72000.0D) * 100.0D)));
        }
        return (getStage(dragon) - 1) * 25;
    }

    public static String getStageRoman(int stage) {
        return switch (stage) {
            case 1 -> "I (Hatchling)";
            case 2 -> "II (Juvenile)";
            case 3 -> "III (Sub-Adult)";
            case 4 -> "IV (Adult)";
            default -> "V (Ancient)";
        };
    }

    public static void clear() {
        STAGE_BY_ENTITY_ID.clear();
        XP_BY_ENTITY_ID.clear();
    }
}