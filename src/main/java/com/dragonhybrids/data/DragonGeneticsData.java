package com.dragonhybrids.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

import java.util.List;
import java.util.UUID;

public record DragonGeneticsData(
        boolean initialized,
        int generation,
        int hpA, int hpB,
        int biteA, int biteB,
        int fireA, int fireB,
        int armorA, int armorB,
        int speedA, int speedB,
        int staminaA, int staminaB,
        String recessiveSpecies,
        String recessiveBreath,
        String recessiveAbility,
        String motherUuid,
        String fatherUuid,
        String motherName,
        String fatherName,
        float inbreedingCoeff
) {
    public static final DragonGeneticsData UNINITIALIZED = new DragonGeneticsData(
            false, 0,
            50, 50, 50, 50, 50, 50, 50, 50, 50, 50, 50, 50,
            "", "", "",
            "", "", "Wild", "Wild", 0.0f
    );

    public static final Codec<DragonGeneticsData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.optionalFieldOf("initialized", false).forGetter(DragonGeneticsData::initialized),
            Codec.INT.optionalFieldOf("generation", 0).forGetter(DragonGeneticsData::generation),
            Codec.INT.listOf().optionalFieldOf("alleles", List.of(50, 50, 50, 50, 50, 50, 50, 50, 50, 50, 50, 50)).forGetter(DragonGeneticsData::packAlleles),
            Codec.STRING.optionalFieldOf("recessive_species", "").forGetter(DragonGeneticsData::recessiveSpecies),
            Codec.STRING.optionalFieldOf("recessive_breath", "").forGetter(DragonGeneticsData::recessiveBreath),
            Codec.STRING.optionalFieldOf("recessive_ability", "").forGetter(DragonGeneticsData::recessiveAbility),
            Codec.STRING.optionalFieldOf("mother_uuid", "").forGetter(DragonGeneticsData::motherUuid),
            Codec.STRING.optionalFieldOf("father_uuid", "").forGetter(DragonGeneticsData::fatherUuid),
            Codec.STRING.optionalFieldOf("mother_name", "Wild").forGetter(DragonGeneticsData::motherName),
            Codec.STRING.optionalFieldOf("father_name", "Wild").forGetter(DragonGeneticsData::fatherName),
            Codec.FLOAT.optionalFieldOf("inbreeding_coeff", 0.0f).forGetter(DragonGeneticsData::inbreedingCoeff)
    ).apply(instance, DragonGeneticsData::fromCodec));

    private List<Integer> packAlleles() {
        return List.of(hpA, hpB, biteA, biteB, fireA, fireB, armorA, armorB, speedA, speedB, staminaA, staminaB);
    }

    private static DragonGeneticsData fromCodec(
            boolean initialized, int generation, List<Integer> a,
            String recSp, String recBr, String recAb,
            String mUuid, String fUuid, String mName, String fName, float inbreed
    ) {
        int[] v = new int[12];
        for (int i = 0; i < 12; i++) {
            v[i] = (a != null && i < a.size()) ? Mth.clamp(a.get(i), 0, 100) : 50;
        }
        return new DragonGeneticsData(
                initialized, generation,
                v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8], v[9], v[10], v[11],
                recSp, recBr, recAb, mUuid, fUuid, mName, fName, inbreed
        );
    }

    public static final StreamCodec<FriendlyByteBuf, DragonGeneticsData> STREAM_CODEC = StreamCodec.of(
            (buf, d) -> {
                buf.writeBoolean(d.initialized);
                buf.writeVarInt(d.generation);
                buf.writeVarInt(d.hpA); buf.writeVarInt(d.hpB);
                buf.writeVarInt(d.biteA); buf.writeVarInt(d.biteB);
                buf.writeVarInt(d.fireA); buf.writeVarInt(d.fireB);
                buf.writeVarInt(d.armorA); buf.writeVarInt(d.armorB);
                buf.writeVarInt(d.speedA); buf.writeVarInt(d.speedB);
                buf.writeVarInt(d.staminaA); buf.writeVarInt(d.staminaB);
                buf.writeUtf(d.recessiveSpecies);
                buf.writeUtf(d.recessiveBreath);
                buf.writeUtf(d.recessiveAbility);
                buf.writeUtf(d.motherUuid);
                buf.writeUtf(d.fatherUuid);
                buf.writeUtf(d.motherName);
                buf.writeUtf(d.fatherName);
                buf.writeFloat(d.inbreedingCoeff);
            },
            buf -> new DragonGeneticsData(
                    buf.readBoolean(),
                    buf.readVarInt(),
                    buf.readVarInt(), buf.readVarInt(),
                    buf.readVarInt(), buf.readVarInt(),
                    buf.readVarInt(), buf.readVarInt(),
                    buf.readVarInt(), buf.readVarInt(),
                    buf.readVarInt(), buf.readVarInt(),
                    buf.readVarInt(), buf.readVarInt(),
                    buf.readUtf(), buf.readUtf(), buf.readUtf(),
                    buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readUtf(),
                    buf.readFloat()
            )
    );

    public static DragonGeneticsData rollWild(String speciesKey, RandomSource rand) {
        String[] allSpecies = {
                "bookofdragons:nightfury", "bookofdragons:deadlynadder", "bookofdragons:monstrousnightmare",
                "bookofdragons:gronckle", "bookofdragons:hideouszippleback", "bookofdragons:skrill",
                "bookofdragons:whisperingdeath", "bookofdragons:speedstinger", "bookofdragons:terribleterror",
                "bookofdragons:hobgobbler"
        };
        String recSp = "";
        String recBr = "";
        String recAb = "";
        if (rand.nextFloat() < 0.14f) {
            String candidate = allSpecies[rand.nextInt(allSpecies.length)];
            if (!candidate.equals(speciesKey)) {
                recSp = candidate;
                if (rand.nextBoolean()) recBr = candidate;
                if (rand.nextBoolean()) recAb = candidate;
            }
        }
        return new DragonGeneticsData(
                true, 0,
                wildAllele(rand), wildAllele(rand),
                wildAllele(rand), wildAllele(rand),
                wildAllele(rand), wildAllele(rand),
                wildAllele(rand), wildAllele(rand),
                wildAllele(rand), wildAllele(rand),
                wildAllele(rand), wildAllele(rand),
                recSp, recBr, recAb,
                "", "", "Wild", "Wild", 0.0f
        );
    }

    private static int wildAllele(RandomSource rand) {
        return Mth.clamp(38 + rand.nextInt(16) + rand.nextInt(16), 20, 74);
    }

    public static DragonGeneticsData inheritFromParents(
            DragonGeneticsData mother,
            UUID motherId,
            String motherDisplayName,
            String motherSpecies,
            String motherBreath,
            String motherAbility,
            DragonGeneticsData father,
            UUID fatherId,
            String fatherDisplayName,
            String fatherSpecies,
            String fatherBreath,
            String fatherAbility,
            String resolvedOffspringSpecies,
            String resolvedOffspringBreath,
            String resolvedOffspringAbility,
            RandomSource rand
    ) {
        int nextGen = Math.max(mother.generation, father.generation) + 1;

        float inbreed = 0.0f;
        if (motherId != null && motherId.equals(fatherId)) {
            inbreed = 0.50f;
        } else if (!mother.motherUuid.isEmpty() && (mother.motherUuid.equals(father.motherUuid) || mother.motherUuid.equals(father.fatherUuid))) {
            inbreed += 0.25f;
        }
        if (!mother.fatherUuid.isEmpty() && (mother.fatherUuid.equals(father.motherUuid) || mother.fatherUuid.equals(father.fatherUuid))) {
            inbreed += 0.25f;
        }
        inbreed = Mth.clamp(inbreed, 0.0f, 0.75f);

        int[] hp = breedLocus(mother.hpA, mother.hpB, father.hpA, father.hpB, inbreed, rand);
        int[] bite = breedLocus(mother.biteA, mother.biteB, father.biteA, father.biteB, inbreed, rand);
        int[] fire = breedLocus(mother.fireA, mother.fireB, father.fireA, father.fireB, inbreed, rand);
        int[] armor = breedLocus(mother.armorA, mother.armorB, father.armorA, father.armorB, inbreed, rand);
        int[] speed = breedLocus(mother.speedA, mother.speedB, father.speedA, father.speedB, inbreed, rand);
        int[] stamina = breedLocus(mother.staminaA, mother.staminaB, father.staminaA, father.staminaB, inbreed, rand);

        // Determine unexpressed recessive carrier genes from whichever parent trait did NOT express
        String recSpecies = chooseUnexpressed(resolvedOffspringSpecies, motherSpecies, fatherSpecies, mother.recessiveSpecies, father.recessiveSpecies, rand);
        String recBreath = chooseUnexpressed(resolvedOffspringBreath, motherBreath, fatherBreath, mother.recessiveBreath, father.recessiveBreath, rand);
        String recAbility = chooseUnexpressed(resolvedOffspringAbility, motherAbility, fatherAbility, mother.recessiveAbility, father.recessiveAbility, rand);

        return new DragonGeneticsData(
                true,
                nextGen,
                hp[0], hp[1],
                bite[0], bite[1],
                fire[0], fire[1],
                armor[0], armor[1],
                speed[0], speed[1],
                stamina[0], stamina[1],
                recSpecies,
                recBreath,
                recAbility,
                motherId != null ? motherId.toString() : "",
                fatherId != null ? fatherId.toString() : "",
                motherDisplayName != null && !motherDisplayName.isEmpty() ? motherDisplayName : HybridData.shortName(motherSpecies),
                fatherDisplayName != null && !fatherDisplayName.isEmpty() ? fatherDisplayName : HybridData.shortName(fatherSpecies),
                inbreed
        );
    }

    private static int[] breedLocus(int mA, int mB, int fA, int fB, float inbreed, RandomSource rand) {
        // Partial dominance: stronger allele has a 65% chance to be inherited from each parent
        int mDom = Math.max(mA, mB), mRec = Math.min(mA, mB);
        int fDom = Math.max(fA, fB), fRec = Math.min(fA, fB);
        int fromMother = rand.nextFloat() < 0.65f ? mDom : mRec;
        int fromFather = rand.nextFloat() < 0.65f ? fDom : fRec;

        // Selective breeding stacking momentum: two strong parents push the offspring's ceiling higher!
        double parentAvg = (fromMother + fromFather) * 0.5D;
        int stackingBoost = 0;
        if (parentAvg > 52.0D) {
            stackingBoost = (int) Math.round((parentAvg - 52.0D) * 0.28D);
        }
        int mutation = 0;
        if (rand.nextFloat() < 0.22f) {
            mutation = 3 + rand.nextInt(7); // +3 to +9 beneficial mutation
        } else if (rand.nextFloat() < 0.08f) {
            mutation = -(2 + rand.nextInt(4));
        }

        int inbreedPenalty = inbreed > 0.01f ? Math.round(inbreed * (14.0f + rand.nextInt(8))) : 0;

        int childA = Mth.clamp(fromMother + stackingBoost + mutation - inbreedPenalty, 5, 100);
        int childB = Mth.clamp(fromFather + (stackingBoost / 2) - (inbreedPenalty / 2), 5, 100);
        return childA >= childB ? new int[]{childA, childB} : new int[]{childB, childA};
    }

    private static String chooseUnexpressed(String expressed, String mMain, String fMain, String mRec, String fRec, RandomSource rand) {
        String expNorm = HybridData.rawPath(expressed).replace("_", "");
        String[] candidates = {mMain, fMain, mRec, fRec};
        for (int tries = 0; tries < 6; tries++) {
            String pick = candidates[rand.nextInt(candidates.length)];
            if (pick != null && !pick.isEmpty()) {
                String pNorm = HybridData.rawPath(pick).replace("_", "");
                if (!pNorm.equals(expNorm)) {
                    return pick;
                }
            }
        }
        return "";
    }

    /** Dominant phenotype score (0..100): 72% dominant allele + 28% recessive allele */
    public static int expressedScore(int a, int b) {
        int dom = Math.max(a, b);
        int rec = Math.min(a, b);
        return Mth.clamp(Math.round(dom * 0.72f + rec * 0.28f), 0, 100);
    }

    public int hpScore() { return expressedScore(hpA, hpB); }
    public int biteScore() { return expressedScore(biteA, biteB); }
    public int fireScore() { return expressedScore(fireA, fireB); }
    public int armorScore() { return expressedScore(armorA, armorB); }
    public int speedScore() { return expressedScore(speedA, speedB); }
    public int staminaScore() { return expressedScore(staminaA, staminaB); }

    public int overallScore() {
        return Math.round((hpScore() + biteScore() + fireScore() + armorScore() + speedScore() + staminaScore()) / 6.0f);
    }

    public String bloodlineGrade() {
        int s = overallScore();
        if (s >= 92) return "APEX";
        if (s >= 84) return "S+";
        if (s >= 76) return "S";
        if (s >= 68) return "A";
        if (s >= 58) return "B";
        if (s >= 48) return "C";
        if (s >= 38) return "D";
        return "F";
    }

    /** Additive multiplier on MAX_HEALTH (-15% at 0, 0% at 50, +125% at 100) */
    public double healthBonusRatio() {
        int s = hpScore();
        return s >= 50 ? ((s - 50) / 50.0D) * 1.25D : ((s - 50) / 50.0D) * 0.15D;
    }

    /** Additive multiplier on ATTACK_DAMAGE (-15% at 0, 0% at 50, +135% at 100) */
    public double biteBonusRatio() {
        int s = biteScore();
        return s >= 50 ? ((s - 50) / 50.0D) * 1.35D : ((s - 50) / 50.0D) * 0.15D;
    }

    /** Multiplier on breath & special ability damage (0.85x at 0, 1.00x at 50, 2.10x at 100) */
    public float firePowerMultiplier() {
        int s = fireScore();
        return s >= 50 ? 1.0f + ((s - 50) / 50.0f) * 1.10f : 1.0f + ((s - 50) / 50.0f) * 0.15f;
    }

    /** Flat natural scale armor bonus (0 at <=45, up to +16.0 armor at 100) */
    public double bonusBaseArmor() {
        int s = armorScore();
        return s <= 45 ? 0.0D : ((s - 45) / 55.0D) * 16.0D;
    }

    /** Flat armor toughness bonus (0 at <=55, up to +6.0 toughness at 100) */
    public double bonusArmorToughness() {
        int s = armorScore();
        return s <= 55 ? 0.0D : ((s - 55) / 45.0D) * 6.0D;
    }

    /** Additive multiplier on MOVEMENT_SPEED & FLYING_SPEED (-8% at 0, 0% at 50, +45% at 100) */
    public double speedBonusRatio() {
        int s = speedScore();
        return s >= 50 ? ((s - 50) / 50.0D) * 0.45D : ((s - 50) / 50.0D) * 0.08D;
    }

    /** Multiplier on breath fuel / stamina capacity (-10% at 0, 0% at 50, +60% at 100) */
    public double staminaBonusRatio() {
        int s = staminaScore();
        return s >= 50 ? ((s - 50) / 50.0D) * 0.60D : ((s - 50) / 50.0D) * 0.10D;
    }

    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("Init", initialized);
        tag.putInt("Gen", generation);
        tag.putIntArray("Alleles", new int[]{hpA, hpB, biteA, biteB, fireA, fireB, armorA, armorB, speedA, speedB, staminaA, staminaB});
        tag.putString("RecSp", recessiveSpecies);
        tag.putString("RecBr", recessiveBreath);
        tag.putString("RecAb", recessiveAbility);
        tag.putString("MUuid", motherUuid);
        tag.putString("FUuid", fatherUuid);
        tag.putString("MName", motherName);
        tag.putString("FName", fatherName);
        tag.putFloat("Inbreed", inbreedingCoeff);
        return tag;
    }

    public static DragonGeneticsData fromTag(CompoundTag tag) {
        if (tag == null || !tag.getBoolean("Init")) return UNINITIALIZED;
        int[] a = tag.getIntArray("Alleles");
        int[] v = new int[12];
        for (int i = 0; i < 12; i++) {
            v[i] = i < a.length ? Mth.clamp(a[i], 0, 100) : 50;
        }
        return new DragonGeneticsData(
                true,
                tag.getInt("Gen"),
                v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8], v[9], v[10], v[11],
                tag.getString("RecSp"),
                tag.getString("RecBr"),
                tag.getString("RecAb"),
                tag.getString("MUuid"),
                tag.getString("FUuid"),
                tag.getString("MName"),
                tag.getString("FName"),
                tag.getFloat("Inbreed")
        );
    }
}