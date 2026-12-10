package com.dragonhybrids.data;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class DragonReputationSavedData extends SavedData {
    public static final String DATA_NAME = "dragonhybrids_reputation";
    public static final float MIN_SCORE = 0.0f;
    public static final float MAX_SCORE = 100.0f;

    public static final class PlayerReputation {
        private float fear;
        private float harmony;

        public PlayerReputation() {
            this(0.0f, 0.0f);
        }

        public PlayerReputation(float fear, float harmony) {
            this.fear = clamp(fear);
            this.harmony = clamp(harmony);
        }

        public float fear() {
            return fear;
        }

        public float harmony() {
            return harmony;
        }

        public void addFear(float delta) {
            this.fear = clamp(this.fear + delta);
        }

        public void addHarmony(float delta) {
            this.harmony = clamp(this.harmony + delta);
        }

        private static float clamp(float val) {
            return Mth.clamp(val, MIN_SCORE, MAX_SCORE);
        }
    }

    private final Map<UUID, PlayerReputation> entries = new HashMap<>();

    public DragonReputationSavedData() {}

    public static DragonReputationSavedData get(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        return overworld.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(
                        DragonReputationSavedData::new,
                        DragonReputationSavedData::load,
                        null
                ),
                DATA_NAME
        );
    }

    public static DragonReputationSavedData load(CompoundTag tag, HolderLookup.Provider lookupProvider) {
        DragonReputationSavedData data = new DragonReputationSavedData();
        ListTag list = tag.getList("Players", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag row = list.getCompound(i);
            if (!row.hasUUID("Uuid")) continue;
            UUID uuid = row.getUUID("Uuid");
            float fear = row.getFloat("Fear");
            float harmony = row.getFloat("Harmony");
            data.entries.put(uuid, new PlayerReputation(fear, harmony));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookupProvider) {
        ListTag list = new ListTag();
        for (Map.Entry<UUID, PlayerReputation> entry : entries.entrySet()) {
            CompoundTag row = new CompoundTag();
            row.putUUID("Uuid", entry.getKey());
            row.putFloat("Fear", entry.getValue().fear());
            row.putFloat("Harmony", entry.getValue().harmony());
            list.add(row);
        }
        tag.put("Players", list);
        return tag;
    }

    public PlayerReputation getOrCreate(UUID playerId) {
        return entries.computeIfAbsent(playerId, id -> new PlayerReputation());
    }

    public void adjustFear(UUID playerId, float delta) {
        PlayerReputation rep = getOrCreate(playerId);
        rep.addFear(delta);
        setDirty();
    }

    public void adjustHarmony(UUID playerId, float delta) {
        PlayerReputation rep = getOrCreate(playerId);
        rep.addHarmony(delta);
        setDirty();
    }

    public String getStandingLabel(UUID playerId) {
        PlayerReputation rep = getOrCreate(playerId);
        float fear = rep.fear();
        float harmony = rep.harmony();

        if (fear >= 70.0f && fear > harmony + 15.0f) {
            return "Scourge (Wild Dragons Flee)";
        }
        if (fear >= 35.0f && fear > harmony) {
            return "Feared (Skittish / Wary)";
        }
        if (harmony >= 70.0f && harmony > fear + 15.0f) {
            return "Pack-Kin (Strongly Tolerated)";
        }
        if (harmony >= 35.0f && harmony > fear) {
            return "Kindred (Calm Around You)";
        }
        return "Neutral";
    }
}
