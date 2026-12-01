package com.dragonhybrids.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

public record HybridData(
        boolean isHybrid,
        String motherSpecies,
        String fatherSpecies,
        String resolvedSpecies,
        int generation,
        float scaleMultiplier,
        int blendTintRgb
) {
    public static final HybridData NONE = new HybridData(false, "", "", "", 0, 1.0f, 0xFFFFFF);

    public static final Codec<HybridData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.fieldOf("is_hybrid").forGetter(HybridData::isHybrid),
            Codec.STRING.fieldOf("mother_species").forGetter(HybridData::motherSpecies),
            Codec.STRING.fieldOf("father_species").forGetter(HybridData::fatherSpecies),
            Codec.STRING.fieldOf("resolved_species").forGetter(HybridData::resolvedSpecies),
            Codec.INT.fieldOf("generation").forGetter(HybridData::generation),
            Codec.FLOAT.fieldOf("scale_multiplier").forGetter(HybridData::scaleMultiplier),
            Codec.INT.fieldOf("blend_tint_rgb").forGetter(HybridData::blendTintRgb)
    ).apply(instance, HybridData::new));

    public static final StreamCodec<FriendlyByteBuf, HybridData> STREAM_CODEC = StreamCodec.of(
            (buf, data) -> {
                buf.writeBoolean(data.isHybrid());
                buf.writeUtf(data.motherSpecies());
                buf.writeUtf(data.fatherSpecies());
                buf.writeUtf(data.resolvedSpecies());
                buf.writeVarInt(data.generation());
                buf.writeFloat(data.scaleMultiplier());
                buf.writeInt(data.blendTintRgb());
            },
            buf -> new HybridData(
                    buf.readBoolean(),
                    buf.readUtf(),
                    buf.readUtf(),
                    buf.readUtf(),
                    buf.readVarInt(),
                    buf.readFloat(),
                    buf.readInt()
            )
    );

    public String displayLineage() {
        if (!isHybrid) {
            return "Purebred";
        }
        return shortName(motherSpecies) + " x " + shortName(fatherSpecies) + " (Gen " + generation + ")";
    }

    public static String shortName(String speciesKey) {
        if (speciesKey == null || speciesKey.isEmpty()) {
            return "Unknown";
        }
        int colon = speciesKey.indexOf(':');
        String path = colon >= 0 ? speciesKey.substring(colon + 1) : speciesKey;
        String[] parts = path.split("_");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (!part.isEmpty()) {
                if (!sb.isEmpty()) sb.append(' ');
                sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
            }
        }
        return sb.toString();
    }
}