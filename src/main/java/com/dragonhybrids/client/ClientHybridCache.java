package com.dragonhybrids.client;

import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import com.dragonhybrids.data.HybridNameRegistry;
import com.mojang.blaze3d.systems.RenderSystem;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ClientHybridCache {
    private static final Map<UUID, HybridNameRegistry.Entry> ENTRIES = new ConcurrentHashMap<>();
    private static final Map<UUID, Boolean> HAS_CUSTOM_NAME = new ConcurrentHashMap<>();
    private static final ThreadLocal<UUID> CONTEXT_DRAGON = new ThreadLocal<>();

    private ClientHybridCache() {}

    public static void putAll(Map<UUID, HybridNameRegistry.Entry> map) {
        ENTRIES.putAll(map);
    }

    public static void put(UUID uuid, String hybridSpeciesName, int tintRgb) {
        if (uuid != null && hybridSpeciesName != null && !hybridSpeciesName.isEmpty()) {
            ENTRIES.put(uuid, new HybridNameRegistry.Entry(hybridSpeciesName, tintRgb));
        }
    }

    public static HybridNameRegistry.Entry getEntry(UUID uuid) {
        if (uuid == null) return null;
        HybridNameRegistry.Entry cached = ENTRIES.get(uuid);

        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            for (Entity entity : mc.level.entitiesForRendering()) {
                if (uuid.equals(entity.getUUID()) && entity instanceof DragonBase dragon) {
                    HAS_CUSTOM_NAME.put(uuid, dragon.hasCustomName());
                    if (cached != null) return cached;
                    HybridData data = dragon.getData(HybridAttachments.HYBRID_DATA);
                    if (data.isHybrid()) {
                        HybridNameRegistry.Entry live = new HybridNameRegistry.Entry(
                                data.hybridSpeciesName(),
                                data.blendTintRgb()
                        );
                        ENTRIES.put(uuid, live);
                        return live;
                    }
                }
            }
        }
        return cached;
    }

    public static String get(UUID uuid) {
        HybridNameRegistry.Entry entry = getEntry(uuid);
        return entry != null ? entry.speciesName() : null;
    }

    public static Integer getTint(UUID uuid) {
        HybridNameRegistry.Entry entry = getEntry(uuid);
        return entry != null ? entry.tintRgb() : null;
    }

    public static String resolveJournalDisplayName(UUID uuid, String rawStoredName, String baseSpeciesId) {
        String hybridName = get(uuid);
        if (hybridName == null) {
            return rawStoredName;
        }
        if (Boolean.FALSE.equals(HAS_CUSTOM_NAME.get(uuid))) {
            return hybridName;
        }
        if (rawStoredName == null || rawStoredName.isBlank()) {
            return hybridName;
        }

        String trimmed = rawStoredName.trim();
        String plain = trimmed;

        if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
            if (trimmed.contains("\"translate\"")) {
                return hybridName;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null) {
                try {
                    Component parsed = Component.Serializer.fromJson(trimmed, mc.level.registryAccess());
                    if (parsed != null) {
                        plain = parsed.getString().trim();
                    }
                } catch (Exception ignored) {
                }
            }
        } else if (trimmed.length() >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            plain = trimmed.substring(1, trimmed.length() - 1).trim();
        }

        String stripped = ChatFormatting.stripFormatting(plain);
        if (stripped != null) {
            plain = stripped.trim();
        }

        if (plain.isEmpty() || plain.equalsIgnoreCase(hybridName) || isDefaultSpeciesLabel(plain, baseSpeciesId)) {
            return hybridName;
        }
        return rawStoredName;
    }

    private static boolean isDefaultSpeciesLabel(String plain, String baseSpeciesId) {
        String lowerPlain = plain.toLowerCase(Locale.ROOT);
        if (lowerPlain.startsWith("entity.") || lowerPlain.startsWith("bookofdragons:")) {
            return true;
        }
        String plainCompact = lowerPlain.replaceAll("[^a-z0-9]", "");

        if (baseSpeciesId != null && !baseSpeciesId.isEmpty()) {
            String lowerId = baseSpeciesId.trim().toLowerCase(Locale.ROOT);
            String normalizedId = lowerId.contains(":") ? lowerId : "bookofdragons:" + lowerId;
            ResourceLocation loc = ResourceLocation.tryParse(normalizedId);
            if (loc != null) {
                String pathCompact = loc.getPath().replaceAll("[^a-z0-9]", "");
                if (!plainCompact.isEmpty() && plainCompact.equals(pathCompact)) {
                    return true;
                }
                String descKey = "entity." + loc.getNamespace() + "." + loc.getPath();
                if (lowerPlain.equals(descKey)) {
                    return true;
                }
                EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(loc).orElse(null);
                if (type != null) {
                    if (lowerPlain.equals(type.getDescriptionId().toLowerCase(Locale.ROOT))
                            || lowerPlain.equals(type.getDescription().getString().toLowerCase(Locale.ROOT))) {
                        return true;
                    }
                }
                String translated = Component.translatable(descKey).getString().toLowerCase(Locale.ROOT);
                if (lowerPlain.equals(translated)) {
                    return true;
                }
            }
        }

        for (Map.Entry<ResourceKey<EntityType<?>>, EntityType<?>> entry : BuiltInRegistries.ENTITY_TYPE.entrySet()) {
            ResourceLocation key = entry.getKey().location();
            if (!"bookofdragons".equals(key.getNamespace())) continue;
            String pathCompact = key.getPath().replaceAll("[^a-z0-9]", "");
            if (!plainCompact.isEmpty() && plainCompact.equals(pathCompact)) {
                return true;
            }
            EntityType<?> type = entry.getValue();
            String translatedCompact = type.getDescription().getString().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
            if (!plainCompact.isEmpty() && plainCompact.equals(translatedCompact)) {
                return true;
            }
        }
        return false;
    }

    public static void applyPortraitTint(UUID uuid) {
        Integer rgb = getTint(uuid);
        if (rgb != null && (rgb & 0xFFFFFF) != 0xFFFFFF) {
            float r = ((rgb >> 16) & 0xFF) / 255.0f;
            float g = ((rgb >> 8) & 0xFF) / 255.0f;
            float b = (rgb & 0xFF) / 255.0f;
            RenderSystem.setShaderColor(r, g, b, 1.0f);
        }
    }

    public static void resetPortraitTint() {
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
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