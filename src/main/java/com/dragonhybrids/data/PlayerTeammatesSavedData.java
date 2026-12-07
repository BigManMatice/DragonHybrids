package com.dragonhybrids.data;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PlayerTeammatesSavedData extends SavedData {
    private static final String DATA_NAME = "dragonhybrids_player_teammates";

    public static final Factory<PlayerTeammatesSavedData> FACTORY =
            new Factory<>(PlayerTeammatesSavedData::new, PlayerTeammatesSavedData::load, null);

    // Owner UUID -> (Teammate UUID -> Last known username)
    private final Map<UUID, Map<UUID, String>> teammatesByOwner = new ConcurrentHashMap<>();

    public static PlayerTeammatesSavedData get(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        return overworld.getDataStorage().computeIfAbsent(FACTORY, DATA_NAME);
    }

    public boolean addTeammate(UUID ownerUuid, UUID teammateUuid, String teammateName) {
        if (ownerUuid == null || teammateUuid == null || ownerUuid.equals(teammateUuid)) {
            return false;
        }
        Map<UUID, String> list = teammatesByOwner.computeIfAbsent(ownerUuid, k -> new ConcurrentHashMap<>());
        String previous = list.put(teammateUuid, teammateName);
        setDirty();
        return previous == null;
    }

    public boolean removeTeammate(UUID ownerUuid, UUID teammateUuid) {
        if (ownerUuid == null || teammateUuid == null) return false;
        Map<UUID, String> list = teammatesByOwner.get(ownerUuid);
        if (list == null) return false;
        boolean removed = list.remove(teammateUuid) != null;
        if (removed) {
            if (list.isEmpty()) {
                teammatesByOwner.remove(ownerUuid);
            }
            setDirty();
        }
        return removed;
    }

    public UUID removeTeammateByName(UUID ownerUuid, String name) {
        if (ownerUuid == null || name == null) return null;
        Map<UUID, String> list = teammatesByOwner.get(ownerUuid);
        if (list == null) return null;

        for (Map.Entry<UUID, String> entry : list.entrySet()) {
            if (entry.getValue() != null && entry.getValue().equalsIgnoreCase(name)) {
                UUID targetUuid = entry.getKey();
                list.remove(targetUuid);
                if (list.isEmpty()) {
                    teammatesByOwner.remove(ownerUuid);
                }
                setDirty();
                return targetUuid;
            }
        }
        return null;
    }

    public int clearTeammates(UUID ownerUuid) {
        if (ownerUuid == null) return 0;
        Map<UUID, String> removed = teammatesByOwner.remove(ownerUuid);
        if (removed != null && !removed.isEmpty()) {
            setDirty();
            return removed.size();
        }
        return 0;
    }

    public boolean isTeammate(UUID ownerUuid, UUID targetUuid) {
        if (ownerUuid == null || targetUuid == null) return false;
        if (ownerUuid.equals(targetUuid)) return true;
        Map<UUID, String> list = teammatesByOwner.get(ownerUuid);
        return list != null && list.containsKey(targetUuid);
    }

    public Map<UUID, String> getTeammates(UUID ownerUuid) {
        Map<UUID, String> list = teammatesByOwner.get(ownerUuid);
        if (list == null || list.isEmpty()) {
            return Collections.emptyMap();
        }
        return new LinkedHashMap<>(list);
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag ownersTag = new ListTag();
        for (Map.Entry<UUID, Map<UUID, String>> ownerEntry : teammatesByOwner.entrySet()) {
            CompoundTag ownerTag = new CompoundTag();
            ownerTag.putUUID("Owner", ownerEntry.getKey());

            ListTag matesTag = new ListTag();
            for (Map.Entry<UUID, String> mateEntry : ownerEntry.getValue().entrySet()) {
                CompoundTag mateTag = new CompoundTag();
                mateTag.putUUID("Uuid", mateEntry.getKey());
                mateTag.putString("Name", mateEntry.getValue() != null ? mateEntry.getValue() : mateEntry.getKey().toString());
                matesTag.add(mateTag);
            }
            ownerTag.put("Teammates", matesTag);
            ownersTag.add(ownerTag);
        }
        tag.put("Entries", ownersTag);
        return tag;
    }

    public static PlayerTeammatesSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        PlayerTeammatesSavedData data = new PlayerTeammatesSavedData();
        ListTag ownersTag = tag.getList("Entries", Tag.TAG_COMPOUND);
        for (int i = 0; i < ownersTag.size(); i++) {
            CompoundTag ownerTag = ownersTag.getCompound(i);
            if (!ownerTag.hasUUID("Owner")) continue;
            UUID ownerUuid = ownerTag.getUUID("Owner");

            Map<UUID, String> mates = new ConcurrentHashMap<>();
            ListTag matesTag = ownerTag.getList("Teammates", Tag.TAG_COMPOUND);
            for (int j = 0; j < matesTag.size(); j++) {
                CompoundTag mateTag = matesTag.getCompound(j);
                if (mateTag.hasUUID("Uuid")) {
                    UUID mateUuid = mateTag.getUUID("Uuid");
                    String name = mateTag.getString("Name");
                    mates.put(mateUuid, name.isEmpty() ? mateUuid.toString() : name);
                }
            }
            if (!mates.isEmpty()) {
                data.teammatesByOwner.put(ownerUuid, mates);
            }
        }
        return data;
    }
}