package com.dragonhybrids.mixin.client;

import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ClientHybridCache {
    private static final Map<UUID, String> HYBRID_SPECIES = new ConcurrentHashMap<>();
    private static final ThreadLocal<UUID> CONTEXT_DRAGON = new ThreadLocal<>();

    private ClientHybridCache() {}

    public static void putAll(Map<UUID, String> entries) {
        HYBRID_SPECIES.putAll(entries);
    }

    public static void put(UUID uuid, String hybridSpeciesName) {
        if (uuid != null && hybridSpeciesName != null && !hybridSpeciesName.isEmpty()) {
            HYBRID_SPECIES.put(uuid, hybridSpeciesName);
        }
    }

    public static String get(UUID uuid) {
        if (uuid == null) return null;
        String cached = HYBRID_SPECIES.get(uuid);
        if (cached != null) return cached;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            for (Entity entity : mc.level.entitiesForRendering()) {
                if (uuid.equals(entity.getUUID()) && entity instanceof DragonBase dragon) {
                    HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
                    if (data.isHybrid()) {
                        HYBRID_SPECIES.put(uuid, data.hybridSpeciesName());
                        return data.hybridSpeciesName();
                    }
                }
            }
        }
        return null;
    }

    public static void setContextDragon(UUID uuid) {
        if (uuid == null) {
            CONTEXT_DRAGON.remove();
        } else {
            CONTEXT_DRAGON.set(uuid);
        }
    }

    public static UUID getContextDragon() {
        return CONTEXT_DRAGON.get();
    }
}