package com.dragonhybrids.item;

import com.dragonhybrids.data.DragonArmorData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public class DragonScaleArmorItem extends Item {

    public enum Slot {
        HEAD("Head", 4.0D, 1.5D, 0.0D),
        CHEST("Chest", 7.0D, 2.5D, 0.20D),
        TAIL("Tail", 4.0D, 1.5D, 0.10D);

        private final String displayName;
        private final double armorBonus;
        private final double toughnessBonus;
        private final double knockbackResistance;

        Slot(String displayName, double armorBonus, double toughnessBonus, double knockbackResistance) {
            this.displayName = displayName;
            this.armorBonus = armorBonus;
            this.toughnessBonus = toughnessBonus;
            this.knockbackResistance = knockbackResistance;
        }

        public String displayName() {
            return displayName;
        }

        public double armorBonus() {
            return armorBonus;
        }

        public double toughnessBonus() {
            return toughnessBonus;
        }

        public double knockbackResistance() {
            return knockbackResistance;
        }
    }

    private final Slot slot;
    private final String fixedSpecies;
    private final String craftIngredientDesc;

    public DragonScaleArmorItem(Slot slot, Properties properties) {
        this(slot, "", "", properties);
    }

    public DragonScaleArmorItem(Slot slot, String fixedSpecies, String craftIngredientDesc, Properties properties) {
        super(properties);
        this.slot = slot;
        this.fixedSpecies = DragonArmorData.normalizeSpecies(fixedSpecies);
        this.craftIngredientDesc = craftIngredientDesc == null ? "" : craftIngredientDesc;
    }

    public Slot getSlot() {
        return slot;
    }

    public String getFixedSpecies() {
        return fixedSpecies;
    }

    public String getEffectiveSpecies(ItemStack stack) {
        if (!fixedSpecies.isEmpty()) {
            return fixedSpecies;
        }
        return DragonArmorData.getAttunedSpecies(stack);
    }

    @Override
    public Component getName(ItemStack stack) {
        if (fixedSpecies.isEmpty()) {
            String species = DragonArmorData.getAttunedSpecies(stack);
            if (!species.isEmpty()) {
                return Component.literal(DragonArmorData.prettySpeciesName(species) + " ")
                        .append(super.getName(stack));
            }
        }
        return super.getName(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        String species = getEffectiveSpecies(stack);
        if (!species.isEmpty()) {
            tooltip.add(Component.literal("Species Forged: " + DragonArmorData.prettySpeciesName(species))
                    .withStyle(ChatFormatting.AQUA));
            tooltip.add(Component.literal("Passive: " + speciesPassiveSummary(species))
                    .withStyle(ChatFormatting.GOLD));
            if (!craftIngredientDesc.isEmpty()) {
                tooltip.add(Component.literal("Forged With: " + craftIngredientDesc)
                        .withStyle(ChatFormatting.DARK_AQUA));
            }
        } else {
            tooltip.add(Component.literal("Universal Dragon Scale Plating")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        tooltip.add(Component.literal(String.format("+%.0f Armor  +%.1f Toughness", slot.armorBonus(), slot.toughnessBonus()))
                .withStyle(ChatFormatting.BLUE));
        tooltip.add(Component.literal("Right-click a tamed dragon to equip (" + slot.displayName() + " Slot)")
                .withStyle(ChatFormatting.GRAY));
    }

    public static String speciesPassiveSummary(String speciesNorm) {
        return switch (DragonArmorData.normalizeSpecies(speciesNorm)) {
            case "nightfury" -> "+10% Agility & Flight Speed";
            case "monstrousnightmare" -> "Fire & Lava Immunity";
            case "deadlynadder" -> "Barbed Spine Thorns";
            case "gronckle" -> "+1.5 Extra Boulder Toughness";
            case "skrill" -> "Lightning Immunity";
            case "hideouszippleback" -> "Twin-Crest Blast Guard (+1.0 Armor)";
            case "whisperingdeath" -> "Subterranean Plating (+1.0 Toughness)";
            case "speedstinger" -> "Stinger Swiftness (+8% Speed & Thorns)";
            case "terribleterror" -> "Ember Guard (Fire Resistance)";
            case "hobgobbler" -> "Iron-Gut Resilience (+10% Knockback Resist)";
            default -> "Reinforced Scale Plating";
        };
    }
}