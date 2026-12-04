package com.dragonhybrids.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.Locale;
import java.util.Map;

public record HybridData(
        boolean isHybrid,
        String motherSpecies,
        String fatherSpecies,
        String resolvedSpecies,
        String breathSpecies,
        String abilitySpecies,
        int generation,
        float scaleMultiplier,
        int blendTintRgb,
        int activeVisualState,
        boolean caveLantern
) {
    public static final int VISUAL_NONE = 0;
    public static final int VISUAL_IMMOLATION = 1;
    public static final int VISUAL_LIGHTNING_SHIELD = 2;

    public static final HybridData NONE = new HybridData(false, "", "", "", "", "", 0, 1.0f, 0xFFFFFF, VISUAL_NONE, false);

    public HybridData(
            boolean isHybrid,
            String motherSpecies,
            String fatherSpecies,
            String resolvedSpecies,
            String breathSpecies,
            String abilitySpecies,
            int generation,
            float scaleMultiplier,
            int blendTintRgb,
            int activeVisualState
    ) {
        this(isHybrid, motherSpecies, fatherSpecies, resolvedSpecies, breathSpecies, abilitySpecies,
                generation, scaleMultiplier, blendTintRgb, activeVisualState, false);
    }

    private static final Map<String, String> PORTMANTEAUS = Map.ofEntries(
            Map.entry("nightfury+deadlynadder", "Nightnadder"),
            Map.entry("nightfury+monstrousnightmare", "Nightmarefury"),
            Map.entry("nightfury+gronckle", "Nightgronckle"),
            Map.entry("nightfury+hideouszippleback", "Zipplefury"),
            Map.entry("nightfury+skrill", "Skrillfury"),
            Map.entry("nightfury+whisperingdeath", "Whisperfury"),
            Map.entry("nightfury+speedstinger", "Stingerfury"),
            Map.entry("nightfury+terribleterror", "Terrorfury"),
            Map.entry("nightfury+hobgobbler", "Hobfury"),
            Map.entry("deadlynadder+nightfury", "Deadlyfury"),
            Map.entry("deadlynadder+monstrousnightmare", "Nightnadder"),
            Map.entry("deadlynadder+gronckle", "Groncklenadder"),
            Map.entry("deadlynadder+hideouszippleback", "Zipplenadder"),
            Map.entry("deadlynadder+skrill", "Skrillnadder"),
            Map.entry("deadlynadder+whisperingdeath", "Whispernadder"),
            Map.entry("deadlynadder+speedstinger", "Stingernadder"),
            Map.entry("deadlynadder+terribleterror", "Terrornadder"),
            Map.entry("deadlynadder+hobgobbler", "Hobnadder"),
            Map.entry("monstrousnightmare+nightfury", "Monstrousfury"),
            Map.entry("monstrousnightmare+deadlynadder", "Monstrousnadder"),
            Map.entry("monstrousnightmare+gronckle", "Groncklemare"),
            Map.entry("monstrousnightmare+hideouszippleback", "Zipplemare"),
            Map.entry("monstrousnightmare+skrill", "Skrillmare"),
            Map.entry("monstrousnightmare+whisperingdeath", "Whispermare"),
            Map.entry("monstrousnightmare+speedstinger", "Stingermare"),
            Map.entry("monstrousnightmare+terribleterror", "Terrormare"),
            Map.entry("monstrousnightmare+hobgobbler", "Hobmare"),
            Map.entry("gronckle+nightfury", "Groncklefury"),
            Map.entry("gronckle+deadlynadder", "Naddergonck"),
            Map.entry("gronckle+monstrousnightmare", "Nightgronck"),
            Map.entry("gronckle+hideouszippleback", "Zipplegronck"),
            Map.entry("gronckle+skrill", "Skrillgronck"),
            Map.entry("gronckle+whisperingdeath", "Whispergronck"),
            Map.entry("gronckle+speedstinger", "Stingergronck"),
            Map.entry("gronckle+terribleterror", "Terrorgronck"),
            Map.entry("gronckle+hobgobbler", "Hobgronckle"),
            Map.entry("hideouszippleback+nightfury", "Hideousfury"),
            Map.entry("hideouszippleback+deadlynadder", "Hideousnadder"),
            Map.entry("hideouszippleback+monstrousnightmare", "Hideousmare"),
            Map.entry("hideouszippleback+gronckle", "Gronckleback"),
            Map.entry("hideouszippleback+skrill", "Skrillback"),
            Map.entry("hideouszippleback+whisperingdeath", "Whisperback"),
            Map.entry("hideouszippleback+speedstinger", "Stingerback"),
            Map.entry("hideouszippleback+terribleterror", "Terrorback"),
            Map.entry("hideouszippleback+hobgobbler", "Hobzipple"),
            Map.entry("skrill+nightfury", "Nightskrill"),
            Map.entry("skrill+deadlynadder", "Nadderskrill"),
            Map.entry("skrill+monstrousnightmare", "Nightmareskrill"),
            Map.entry("skrill+gronckle", "Gronckleskrill"),
            Map.entry("skrill+hideouszippleback", "Zippleskrill"),
            Map.entry("skrill+whisperingdeath", "Whisperskrill"),
            Map.entry("skrill+speedstinger", "Stingerskrill"),
            Map.entry("skrill+terribleterror", "Terrorskrill"),
            Map.entry("skrill+hobgobbler", "Hobskrill"),
            Map.entry("whisperingdeath+nightfury", "Nightwhisper"),
            Map.entry("whisperingdeath+deadlynadder", "Nadderdeath"),
            Map.entry("whisperingdeath+monstrousnightmare", "Nightmaredeath"),
            Map.entry("whisperingdeath+gronckle", "Gronckledeath"),
            Map.entry("whisperingdeath+hideouszippleback", "Zippledeath"),
            Map.entry("whisperingdeath+skrill", "Skrilldeath"),
            Map.entry("whisperingdeath+speedstinger", "Stingerdeath"),
            Map.entry("whisperingdeath+terribleterror", "Terrordeath"),
            Map.entry("whisperingdeath+hobgobbler", "Hobwhisper"),
            Map.entry("speedstinger+nightfury", "Nightstinger"),
            Map.entry("speedstinger+deadlynadder", "Nadderstinger"),
            Map.entry("speedstinger+monstrousnightmare", "Nightmarestinger"),
            Map.entry("speedstinger+gronckle", "Groncklestinger"),
            Map.entry("speedstinger+hideouszippleback", "Zipplestinger"),
            Map.entry("speedstinger+skrill", "Skrillstinger"),
            Map.entry("speedstinger+whisperingdeath", "Whisperstinger"),
            Map.entry("speedstinger+terribleterror", "Terrorstinger"),
            Map.entry("speedstinger+hobgobbler", "Hobstinger"),
            Map.entry("terribleterror+nightfury", "Nightterror"),
            Map.entry("terribleterror+deadlynadder", "Nadderterror"),
            Map.entry("terribleterror+monstrousnightmare", "Nightmareterror"),
            Map.entry("terribleterror+gronckle", "Gronckleterror"),
            Map.entry("terribleterror+hideouszippleback", "Zippleterror"),
            Map.entry("terribleterror+skrill", "Skrillterror"),
            Map.entry("terribleterror+whisperingdeath", "Whisperterror"),
            Map.entry("terribleterror+speedstinger", "Stingerterror"),
            Map.entry("terribleterror+hobgobbler", "Hobterror"),
            Map.entry("hobgobbler+nightfury", "Nightgobbler"),
            Map.entry("hobgobbler+deadlynadder", "Naddergobbler"),
            Map.entry("hobgobbler+monstrousnightmare", "Nightmaregobbler"),
            Map.entry("hobgobbler+gronckle", "Groncklegobbler"),
            Map.entry("hobgobbler+hideouszippleback", "Zipplegobbler"),
            Map.entry("hobgobbler+skrill", "Skrillgobbler"),
            Map.entry("hobgobbler+whisperingdeath", "Whispergobbler"),
            Map.entry("hobgobbler+speedstinger", "Stingergobbler"),
            Map.entry("hobgobbler+terribleterror", "Terrorgobbler")
    );

    public static final Codec<HybridData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.fieldOf("is_hybrid").forGetter(HybridData::isHybrid),
            Codec.STRING.fieldOf("mother_species").forGetter(HybridData::motherSpecies),
            Codec.STRING.fieldOf("father_species").forGetter(HybridData::fatherSpecies),
            Codec.STRING.fieldOf("resolved_species").forGetter(HybridData::resolvedSpecies),
            Codec.STRING.optionalFieldOf("breath_species", "").forGetter(HybridData::breathSpecies),
            Codec.STRING.optionalFieldOf("ability_species", "").forGetter(HybridData::abilitySpecies),
            Codec.INT.fieldOf("generation").forGetter(HybridData::generation),
            Codec.FLOAT.fieldOf("scale_multiplier").forGetter(HybridData::scaleMultiplier),
            Codec.INT.fieldOf("blend_tint_rgb").forGetter(HybridData::blendTintRgb),
            Codec.INT.optionalFieldOf("active_visual_state", VISUAL_NONE).forGetter(HybridData::activeVisualState),
            Codec.BOOL.optionalFieldOf("cave_lantern", false).forGetter(HybridData::caveLantern)
    ).apply(instance, HybridData::new));

    public static final StreamCodec<FriendlyByteBuf, HybridData> STREAM_CODEC = StreamCodec.of(
            (buf, data) -> {
                buf.writeBoolean(data.isHybrid());
                buf.writeUtf(data.motherSpecies());
                buf.writeUtf(data.fatherSpecies());
                buf.writeUtf(data.resolvedSpecies());
                buf.writeUtf(data.breathSpecies());
                buf.writeUtf(data.abilitySpecies());
                buf.writeVarInt(data.generation());
                buf.writeFloat(data.scaleMultiplier());
                buf.writeInt(data.blendTintRgb());
                buf.writeVarInt(data.activeVisualState());
                buf.writeBoolean(data.caveLantern());
            },
            buf -> new HybridData(
                    buf.readBoolean(),
                    buf.readUtf(),
                    buf.readUtf(),
                    buf.readUtf(),
                    buf.readUtf(),
                    buf.readUtf(),
                    buf.readVarInt(),
                    buf.readFloat(),
                    buf.readInt(),
                    buf.readVarInt(),
                    buf.readBoolean()
            )
    );

    public HybridData withActiveVisualState(int newVisualState) {
        return new HybridData(
                isHybrid, motherSpecies, fatherSpecies, resolvedSpecies, breathSpecies,
                abilitySpecies, generation, scaleMultiplier, blendTintRgb, newVisualState, caveLantern
        );
    }

    public HybridData withCaveLantern(boolean enabled) {
        return new HybridData(
                isHybrid, motherSpecies, fatherSpecies, resolvedSpecies, breathSpecies,
                abilitySpecies, generation, scaleMultiplier, blendTintRgb, activeVisualState, enabled
        );
    }

    public String secondarySpecies() {
        if (!isHybrid) return resolvedSpecies;
        String resNorm = rawPath(resolvedSpecies).replace("_", "");
        String momNorm = rawPath(motherSpecies).replace("_", "");
        return resNorm.equals(momNorm) ? fatherSpecies : motherSpecies;
    }

    public String effectiveBreathSpecies() {
        return (breathSpecies != null && !breathSpecies.isEmpty()) ? breathSpecies : resolvedSpecies;
    }

    public String effectiveAbilitySpecies() {
        return (abilitySpecies != null && !abilitySpecies.isEmpty()) ? abilitySpecies : resolvedSpecies;
    }

    public String hybridSpeciesName() {
        if (!isHybrid) return shortName(resolvedSpecies);
        return portmanteau(motherSpecies, fatherSpecies);
    }

    public String displayLineage() {
        if (!isHybrid) return "Purebred";
        return hybridSpeciesName() + " (" + shortName(motherSpecies) + " x " + shortName(fatherSpecies) + ", Gen " + generation + ")";
    }

    public static String portmanteau(String motherSpecies, String fatherSpecies) {
        String mPath = rawPath(motherSpecies).replace("_", "");
        String fPath = rawPath(fatherSpecies).replace("_", "");
        if (mPath.isEmpty() && fPath.isEmpty()) return "Hybrid Dragon";
        if (mPath.equals(fPath)) return shortName(motherSpecies);

        String mapped = PORTMANTEAUS.get(mPath + "+" + fPath);
        if (mapped != null) return mapped;

        int mCut = Math.max(3, (int) Math.ceil(mPath.length() * 0.55));
        int fCut = Math.min(fPath.length() - 3, (int) Math.floor(fPath.length() * 0.45));
        String prefix = mPath.substring(0, Math.min(mCut, mPath.length()));
        String suffix = fPath.substring(Math.max(0, fCut));
        String combined = (prefix + suffix).toLowerCase(Locale.ROOT);
        return Character.toUpperCase(combined.charAt(0)) + combined.substring(1);
    }

    public static String rawPath(String speciesKey) {
        if (speciesKey == null || speciesKey.isEmpty()) return "";
        int colon = speciesKey.indexOf(':');
        return (colon >= 0 ? speciesKey.substring(colon + 1) : speciesKey).toLowerCase(Locale.ROOT);
    }

    public static String shortName(String speciesKey) {
        String path = rawPath(speciesKey);
        if (path.isEmpty()) return "Unknown";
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
