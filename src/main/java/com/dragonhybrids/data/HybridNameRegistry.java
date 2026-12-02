package com.dragonhybrids.data;

import com.dragonhybrids.network.HybridNetwork;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class HybridNameRegistry extends SavedData {
    private static final String DATA_NAME = "dragonhybrids_species_names";
    private final Map<UUID, String> names = new HashMap<>();

    public static HybridNameRegistry get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new Factory<>(HybridNameRegistry::new, HybridNameRegistry::load),
                DATA_NAME
        );
    }

    public static void register(MinecraftServer server, UUID uuid, String hybridSpeciesName) {
        if (server == null || uuid == null || hybridSpeciesName == null || hybridSpeciesName.isEmpty()) return;
        HybridNameRegistry reg = get(server);
        String prev = reg.names.put(uuid, hybridSpeciesName);
        if (!hybridSpeciesName.equals(prev)) {
            reg.setDirty();
            HybridNetwork.syncHybridNamesToAll(server, Map.of(uuid, hybridSpeciesName));
        }
    }

    public Map<UUID, String> all() {
        return Map.copyOf(names);
    }

    private static HybridNameRegistry load(CompoundTag tag, HolderLookup.Provider provider) {
        HybridNameRegistry reg = new HybridNameRegistry();
        CompoundTag entries = tag.getCompound("Entries");
        for (String key : entries.getAllKeys()) {
            try {
                reg.names.put(UUID.fromString(key), entries.getString(key));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return reg;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        CompoundTag entries = new CompoundTag();
        names.forEach((uuid, name) -> entries.putString(uuid.toString(), name));
        tag.put("Entries", entries);
        return tag;
    }
}