package com.dragonhybrids.data;

import com.dragonhybrids.network.HybridNetwork;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class HybridNameRegistry extends SavedData {
    private static final String DATA_NAME = "dragonhybrids_species_names";

    public record Entry(String speciesName, int tintRgb) {}

    private final Map<UUID, Entry> entries = new HashMap<>();

    public static HybridNameRegistry get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new Factory<>(HybridNameRegistry::new, HybridNameRegistry::load),
                DATA_NAME
        );
    }

    public static void register(MinecraftServer server, UUID uuid, String hybridSpeciesName, int tintRgb) {
        if (server == null || uuid == null || hybridSpeciesName == null || hybridSpeciesName.isEmpty()) return;
        HybridNameRegistry reg = get(server);
        Entry next = new Entry(hybridSpeciesName, tintRgb);
        Entry prev = reg.entries.put(uuid, next);
        if (!next.equals(prev)) {
            reg.setDirty();
            HybridNetwork.syncHybridNamesToAll(server, Map.of(uuid, next));
        }
    }

    public Map<UUID, Entry> all() {
        return Map.copyOf(entries);
    }

    private static HybridNameRegistry load(CompoundTag tag, HolderLookup.Provider provider) {
        HybridNameRegistry reg = new HybridNameRegistry();
        CompoundTag mapTag = tag.getCompound("Entries");
        for (String key : mapTag.getAllKeys()) {
            try {
                UUID id = UUID.fromString(key);
                if (mapTag.contains(key, Tag.TAG_COMPOUND)) {
                    CompoundTag entryTag = mapTag.getCompound(key);
                    String name = entryTag.getString("Name");
                    int tint = entryTag.contains("Tint") ? entryTag.getInt("Tint") : 0xFFFFFF;
                    reg.entries.put(id, new Entry(name, tint));
                } else {
                    reg.entries.put(id, new Entry(mapTag.getString(key), 0xFFFFFF));
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
        return reg;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        CompoundTag mapTag = new CompoundTag();
        entries.forEach((uuid, entry) -> {
            CompoundTag entryTag = new CompoundTag();
            entryTag.putString("Name", entry.speciesName());
            entryTag.putInt("Tint", entry.tintRgb());
            mapTag.put(uuid.toString(), entryTag);
        });
        tag.put("Entries", mapTag);
        return tag;
    }
}