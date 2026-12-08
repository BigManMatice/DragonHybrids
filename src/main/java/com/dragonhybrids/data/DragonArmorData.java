package com.dragonhybrids.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.Locale;

public record DragonArmorData(
        String headItem,
        String headSpecies,
        String chestItem,
        String chestSpecies,
        String tailItem,
        String tailSpecies
) {
    public static final DragonArmorData EMPTY = new DragonArmorData("", "", "", "", "", "");
    public static final String NBT_ATTUNED_SPECIES = "DragonHybridsAttunedSpecies";

    public static final Codec<DragonArmorData> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.STRING.optionalFieldOf("head_item", "").forGetter(DragonArmorData::headItem),
            Codec.STRING.optionalFieldOf("head_species", "").forGetter(DragonArmorData::headSpecies),
            Codec.STRING.optionalFieldOf("chest_item", "").forGetter(DragonArmorData::chestItem),
            Codec.STRING.optionalFieldOf("chest_species", "").forGetter(DragonArmorData::chestSpecies),
            Codec.STRING.optionalFieldOf("tail_item", "").forGetter(DragonArmorData::tailItem),
            Codec.STRING.optionalFieldOf("tail_species", "").forGetter(DragonArmorData::tailSpecies)
    ).apply(inst, DragonArmorData::new));

    public static final StreamCodec<FriendlyByteBuf, DragonArmorData> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public DragonArmorData decode(FriendlyByteBuf buf) {
            return new DragonArmorData(
                    buf.readUtf(128),
                    buf.readUtf(64),
                    buf.readUtf(128),
                    buf.readUtf(64),
                    buf.readUtf(128),
                    buf.readUtf(64)
            );
        }

        @Override
        public void encode(FriendlyByteBuf buf, DragonArmorData value) {
            buf.writeUtf(value.headItem(), 128);
            buf.writeUtf(value.headSpecies(), 64);
            buf.writeUtf(value.chestItem(), 128);
            buf.writeUtf(value.chestSpecies(), 64);
            buf.writeUtf(value.tailItem(), 128);
            buf.writeUtf(value.tailSpecies(), 64);
        }
    };

    public boolean isEmpty() {
        return headItem.isEmpty() && chestItem.isEmpty() && tailItem.isEmpty();
    }

    public boolean hasHead() {
        return !headItem.isEmpty();
    }

    public boolean hasChest() {
        return !chestItem.isEmpty();
    }

    public boolean hasTail() {
        return !tailItem.isEmpty();
    }

    public int equippedCount() {
        int count = 0;
        if (hasHead()) count++;
        if (hasChest()) count++;
        if (hasTail()) count++;
        return count;
    }

    public int countAttuned(String speciesNorm) {
        String target = normalizeSpecies(speciesNorm);
        int count = 0;
        if (hasHead() && normalizeSpecies(headSpecies).equals(target)) count++;
        if (hasChest() && normalizeSpecies(chestSpecies).equals(target)) count++;
        if (hasTail() && normalizeSpecies(tailSpecies).equals(target)) count++;
        return count;
    }

    public DragonArmorData withHead(ItemStack stack) {
        if (stack.isEmpty()) {
            return new DragonArmorData("", "", chestItem, chestSpecies, tailItem, tailSpecies);
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return new DragonArmorData(id.toString(), getAttunedSpecies(stack), chestItem, chestSpecies, tailItem, tailSpecies);
    }

    public DragonArmorData withChest(ItemStack stack) {
        if (stack.isEmpty()) {
            return new DragonArmorData(headItem, headSpecies, "", "", tailItem, tailSpecies);
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return new DragonArmorData(headItem, headSpecies, id.toString(), getAttunedSpecies(stack), tailItem, tailSpecies);
    }

    public DragonArmorData withTail(ItemStack stack) {
        if (stack.isEmpty()) {
            return new DragonArmorData(headItem, headSpecies, chestItem, chestSpecies, "", "");
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return new DragonArmorData(headItem, headSpecies, chestItem, chestSpecies, id.toString(), getAttunedSpecies(stack));
    }

    public ItemStack toHeadStack() {
        return buildStack(headItem, headSpecies);
    }

    public ItemStack toChestStack() {
        return buildStack(chestItem, chestSpecies);
    }

    public ItemStack toTailStack() {
        return buildStack(tailItem, tailSpecies);
    }

    public static ItemStack buildStack(String itemId, String attunedSpecies) {
        if (itemId == null || itemId.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ResourceLocation rl = ResourceLocation.tryParse(itemId);
        if (rl == null || !BuiltInRegistries.ITEM.containsKey(rl)) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(rl));
        setAttunedSpecies(stack, attunedSpecies);
        return stack;
    }

    public static String getAttunedSpecies(ItemStack stack) {
        if (stack.isEmpty()) return "";
        if (stack.getItem() instanceof com.dragonhybrids.item.DragonScaleArmorItem armorItem && !armorItem.getFixedSpecies().isEmpty()) {
            return armorItem.getFixedSpecies();
        }
        if (stack.isEmpty()) return "";
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return "";
        CompoundTag tag = data.copyTag();
        return normalizeSpecies(tag.getString(NBT_ATTUNED_SPECIES));
    }

    public static void setAttunedSpecies(ItemStack stack, String species) {
        if (stack.isEmpty()) return;
        String norm = normalizeSpecies(species);
        CustomData existing = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag tag = existing.copyTag();
        if (norm.isEmpty()) {
            tag.remove(NBT_ATTUNED_SPECIES);
        } else {
            tag.putString(NBT_ATTUNED_SPECIES, norm);
        }
        if (tag.isEmpty()) {
            stack.remove(DataComponents.CUSTOM_DATA);
        } else {
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        }
    }

    public static String normalizeSpecies(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        String s = raw.toLowerCase(Locale.ROOT);
        int colon = s.indexOf(':');
        if (colon >= 0) s = s.substring(colon + 1);
        return s.replace("_", "").replace(" ", "");
    }

    public static String prettySpeciesName(String speciesNorm) {
        return switch (normalizeSpecies(speciesNorm)) {
            case "nightfury" -> "Night Fury";
            case "monstrousnightmare" -> "Monstrous Nightmare";
            case "deadlynadder" -> "Deadly Nadder";
            case "gronckle" -> "Gronckle";
            case "skrill" -> "Skrill";
            case "hideouszippleback" -> "Hideous Zippleback";
            case "whisperingdeath" -> "Whispering Death";
            case "speedstinger" -> "Speed Stinger";
            case "terribleterror" -> "Terrible Terror";
            case "hobgobbler" -> "Hobgobbler";
            default -> "Forged Scale";
        };
    }

    public static int speciesArmorRgb(String speciesNorm) {
        return switch (normalizeSpecies(speciesNorm)) {
            case "nightfury" -> 0x2A3248;
            case "monstrousnightmare" -> 0xC83A28;
            case "deadlynadder" -> 0x2A9BB8;
            case "gronckle" -> 0x7D6B5D;
            case "skrill" -> 0x6247AA;
            case "hideouszippleback" -> 0x4E9A48;
            case "whisperingdeath" -> 0x5C4D46;
            case "speedstinger" -> 0x3D8B68;
            case "terribleterror" -> 0x6FA844;
            case "hobgobbler" -> 0x8F6FA6;
            default -> 0x8A93A2;
        };
    }
}