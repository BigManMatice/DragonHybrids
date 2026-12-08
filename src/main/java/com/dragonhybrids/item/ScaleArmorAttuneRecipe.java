package com.dragonhybrids.item;

import com.dragonhybrids.data.DragonArmorData;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import com.dragonhybrids.DragonHybridsMod;

public class ScaleArmorAttuneRecipe extends CustomRecipe {

    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(BuiltInRegistries.RECIPE_SERIALIZER, DragonHybridsMod.MOD_ID);

    public static final DeferredHolder<RecipeSerializer<?>, SimpleCraftingRecipeSerializer<ScaleArmorAttuneRecipe>> SERIALIZER =
            SERIALIZERS.register("scale_armor_attune", () -> new SimpleCraftingRecipeSerializer<>(ScaleArmorAttuneRecipe::new));

    public ScaleArmorAttuneRecipe(CraftingBookCategory category) {
        super(category);
    }

    public static void register(IEventBus bus) {
        SERIALIZERS.register(bus);
    }

    private static String speciesFromScaleItem(ItemStack stack) {
        if (stack.isEmpty()) return "";
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!"bookofdragons".equals(id.getNamespace())) return "";
        String path = id.getPath();
        if (!path.endsWith("_scales") || path.startsWith("placeable_")) return "";
        String raw = path.substring(0, path.length() - "_scales".length()).replace("_", "");
        return switch (raw) {
            case "nadder" -> "deadlynadder";
            case "nightmare" -> "monstrousnightmare";
            case "zippleback" -> "hideouszippleback";
            default -> raw;
        };
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        ItemStack armor = ItemStack.EMPTY;
        String scaleSpecies = "";
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) continue;
            if (stack.getItem() instanceof DragonScaleArmorItem) {
                if (!armor.isEmpty()) return false;
                armor = stack;
            } else {
                String sp = speciesFromScaleItem(stack);
                if (sp.isEmpty() || !scaleSpecies.isEmpty()) return false;
                scaleSpecies = sp;
            }
        }
        return !armor.isEmpty() && !scaleSpecies.isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ItemStack armor = ItemStack.EMPTY;
        String scaleSpecies = "";
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) continue;
            if (stack.getItem() instanceof DragonScaleArmorItem) {
                armor = stack;
            } else {
                scaleSpecies = speciesFromScaleItem(stack);
            }
        }
        if (armor.isEmpty() || scaleSpecies.isEmpty()) return ItemStack.EMPTY;
        ItemStack result = armor.copyWithCount(1);
        DragonArmorData.setAttunedSpecies(result, scaleSpecies);
        return result;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER.get();
    }
}