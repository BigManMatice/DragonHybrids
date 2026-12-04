package com.dragonhybrids.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public record OreWatchlistData(Set<ResourceLocation> ores) {
    public static final OreWatchlistData EMPTY = new OreWatchlistData(Set.of());

    public static final Codec<OreWatchlistData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.listOf()
                    .optionalFieldOf("ores", List.of())
                    .forGetter(data -> List.copyOf(data.ores()))
    ).apply(instance, list -> new OreWatchlistData(new LinkedHashSet<>(list))));

    public OreWatchlistData {
        ores = ores == null ? Set.of() : Collections.unmodifiableSet(new LinkedHashSet<>(ores));
    }

    public boolean contains(ResourceLocation blockId) {
        return blockId != null && ores.contains(blockId);
    }

    public boolean isEmpty() {
        return ores.isEmpty();
    }

    public OreWatchlistData addOre(ResourceLocation blockId) {
        Set<ResourceLocation> updated = new LinkedHashSet<>(this.ores);
        updated.add(blockId);
        return new OreWatchlistData(updated);
    }

    public OreWatchlistData removeOre(ResourceLocation blockId) {
        Set<ResourceLocation> updated = new LinkedHashSet<>(this.ores);
        updated.remove(blockId);
        return new OreWatchlistData(updated);
    }

    public OreWatchlistData clear() {
        return EMPTY;
    }
}