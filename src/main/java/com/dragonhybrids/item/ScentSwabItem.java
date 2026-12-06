package com.dragonhybrids.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.VariantHolder;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

public class ScentSwabItem extends Item {

    public static final String TAG_KIND = "ScentKind";
    public static final String KIND_ENTITY = "entity";
    public static final String KIND_BLOCK = "block";
    public static final String KIND_ITEM = "item";

    public static final String TAG_LABEL = "ScentLabel";
    public static final String TAG_CATEGORY = "ScentCategory"; // player, dragon, mob, block, item
    public static final String TAG_ENTITY_UUID = "EntityUuid";
    public static final String TAG_ENTITY_TYPE = "EntityType";
    public static final String TAG_VARIANT_SIG = "VariantSig";
    public static final String TAG_BLOCK_ID = "BlockId";
    public static final String TAG_ITEM_ID = "ItemId";

    public record VariantInfo(String signature, String displayPrefix) {
        public static final VariantInfo NONE = new VariantInfo("", "");
    }

    public ScentSwabItem(Properties properties) {
        super(properties);
    }

    public static boolean hasScent(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof ScentSwabItem)) return false;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || data.isEmpty()) return false;
        return data.copyTag().contains(TAG_KIND);
    }

    public static CompoundTag getScentTag(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null ? data.copyTag() : new CompoundTag();
    }

    public static VariantInfo extractVariantInfo(LivingEntity entity) {
        if (entity == null || entity instanceof Player) {
            return VariantInfo.NONE;
        }

        // 1. Sheep wool color (e.g. Brown Sheep, Pink Sheep)
        if (entity instanceof Sheep sheep) {
            String colorName = sheep.getColor().getName();
            return new VariantInfo("sheep_color:" + colorName, formatPrettyName(colorName));
        }

        // 2. Wolf variant (1.21.1 Holder<WolfVariant>)
        if (entity instanceof Wolf wolf) {
            String regName = wolf.getVariant().getRegisteredName();
            String shortName = regName.contains(":") ? regName.substring(regName.indexOf(':') + 1) : regName;
            return new VariantInfo("wolf_variant:" + regName, formatPrettyName(shortName));
        }

        // 3. Villager biome type & profession
        if (entity instanceof Villager villager) {
            String vType = villager.getVillagerData().getType().toString();
            String vProf = villager.getVillagerData().getProfession().toString();
            String shortType = vType.contains(":") ? vType.substring(vType.indexOf(':') + 1) : vType;
            String shortProf = vProf.contains(":") ? vProf.substring(vProf.indexOf(':') + 1) : vProf;
            String prefix = "none".equalsIgnoreCase(shortProf)
                    ? formatPrettyName(shortType)
                    : formatPrettyName(shortType) + " " + formatPrettyName(shortProf);
            return new VariantInfo("villager:" + vType + ":" + vProf, prefix);
        }

        // 4. General vanilla & modded VariantHolder<?> (Horse, Cat, Frog, Axolotl, Fox, Rabbit, Llama, Parrot, Mooshroom, TropicalFish)
        if (entity instanceof VariantHolder<?> holder) {
            Object rawVariant = holder.getVariant();
            if (rawVariant != null) {
                String sigValue;
                String rawName;
                if (rawVariant instanceof Holder<?> regHolder) {
                    sigValue = regHolder.getRegisteredName();
                    rawName = sigValue.contains(":") ? sigValue.substring(sigValue.indexOf(':') + 1) : sigValue;
                } else if (rawVariant instanceof StringRepresentable sr) {
                    sigValue = sr.getSerializedName();
                    rawName = sigValue;
                } else if (rawVariant instanceof Enum<?> en) {
                    sigValue = en.name().toLowerCase(Locale.ROOT);
                    rawName = sigValue;
                } else {
                    sigValue = String.valueOf(rawVariant);
                    rawName = sigValue.contains(":") ? sigValue.substring(sigValue.indexOf(':') + 1) : sigValue;
                }
                if (!sigValue.isEmpty()) {
                    return new VariantInfo("variant_holder:" + sigValue, formatPrettyName(rawName));
                }
            }
        }

        // 5. Fallback NBT inspection for modded mobs & Book of Dragons variants/palettes
        try {
            CompoundTag nbt = new CompoundTag();
            entity.saveWithoutId(nbt);

            if (nbt.contains("DragonHybridsData", Tag.TAG_COMPOUND)) {
                CompoundTag hd = nbt.getCompound("DragonHybridsData");
                String resolved = hd.getString("ResolvedSpecies");
                if (!resolved.isEmpty()) {
                    return new VariantInfo("hybrid:" + resolved, formatPrettyName(resolved));
                }
            }

            String[] candidateKeys = {"Variant", "variant", "Palette", "palette", "Color", "color", "Breed", "breed", "Type", "type"};
            for (String key : candidateKeys) {
                if (!nbt.contains(key)) continue;
                Tag tag = nbt.get(key);
                if (tag == null) continue;
                String val = tag.getAsString();
                if (!val.isEmpty() && !"0".equals(val)) {
                    String clean = val.replace("\"", "");
                    String shortVal = clean.contains(":") ? clean.substring(clean.indexOf(':') + 1) : clean;
                    String prefix = shortVal.matches("-?\\d+") ? ("Variant #" + shortVal) : formatPrettyName(shortVal);
                    return new VariantInfo("nbt:" + key + "=" + clean, prefix);
                }
            }
        } catch (Exception ignored) {
        }

        return VariantInfo.NONE;
    }

    public static String buildEntityDisplayLabel(LivingEntity target) {
        String baseName = target.getDisplayName().getString();
        if (target instanceof Player || target.hasCustomName()) {
            return baseName;
        }
        VariantInfo info = extractVariantInfo(target);
        if (!info.displayPrefix().isEmpty()
                && !baseName.toLowerCase(Locale.ROOT).contains(info.displayPrefix().toLowerCase(Locale.ROOT))) {
            return info.displayPrefix() + " " + baseName;
        }
        return baseName;
    }

    private static String formatPrettyName(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        String cleaned = raw.replace("minecraft:", "").replace("bookofdragons:", "").replace('_', ' ').trim();
        if (cleaned.isEmpty()) return "";
        String[] parts = cleaned.split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(part.charAt(0)));
            if (part.length() > 1) {
                sb.append(part.substring(1).toLowerCase(Locale.ROOT));
            }
        }
        return sb.toString();
    }

    public static ItemStack createEntitySwab(LivingEntity target, String category) {
        ItemStack swab = new ItemStack(ModItems.SCENT_SWAB.get(), 1);
        CompoundTag tag = new CompoundTag();
        String label = buildEntityDisplayLabel(target);
        VariantInfo variant = extractVariantInfo(target);
        ResourceLocation typeId = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());

        tag.putString(TAG_KIND, KIND_ENTITY);
        tag.putString(TAG_LABEL, label);
        tag.putString(TAG_CATEGORY, category);
        tag.putUUID(TAG_ENTITY_UUID, target.getUUID());
        if (typeId != null) {
            tag.putString(TAG_ENTITY_TYPE, typeId.toString());
        }
        if (!variant.signature().isEmpty()) {
            tag.putString(TAG_VARIANT_SIG, variant.signature());
        }

        swab.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        ChatFormatting color = switch (category) {
            case "player" -> ChatFormatting.GOLD;
            case "dragon" -> ChatFormatting.LIGHT_PURPLE;
            default -> ChatFormatting.GREEN;
        };
        swab.set(DataComponents.CUSTOM_NAME,
                Component.literal("Scent Swab (" + label + ")").withStyle(color));
        return swab;
    }

    public static ItemStack createBlockSwab(BlockState state) {
        Block block = state.getBlock();
        ItemStack swab = new ItemStack(ModItems.SCENT_SWAB.get(), 1);
        CompoundTag tag = new CompoundTag();
        String label = block.getName().getString();
        ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(block);

        tag.putString(TAG_KIND, KIND_BLOCK);
        tag.putString(TAG_LABEL, label);
        tag.putString(TAG_CATEGORY, "block");
        if (blockId != null) {
            tag.putString(TAG_BLOCK_ID, blockId.toString());
        }
        Item asItem = block.asItem();
        if (asItem != null && asItem != Items.AIR) {
            ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(asItem);
            if (itemId != null) {
                tag.putString(TAG_ITEM_ID, itemId.toString());
            }
        }

        swab.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        swab.set(DataComponents.CUSTOM_NAME,
                Component.literal("Scent Swab (" + label + ")").withStyle(ChatFormatting.AQUA));
        return swab;
    }

    public static ItemStack createItemSwab(Item item) {
        ItemStack swab = new ItemStack(ModItems.SCENT_SWAB.get(), 1);
        CompoundTag tag = new CompoundTag();
        String label = item.getDescription().getString();
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(item);

        tag.putString(TAG_KIND, KIND_ITEM);
        tag.putString(TAG_LABEL, label);
        tag.putString(TAG_CATEGORY, "item");
        if (itemId != null) {
            tag.putString(TAG_ITEM_ID, itemId.toString());
        }

        swab.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        swab.set(DataComponents.CUSTOM_NAME,
                Component.literal("Scent Swab (" + label + ")").withStyle(ChatFormatting.AQUA));
        return swab;
    }

    public static void giveSwabResult(Player player, InteractionHand hand, ItemStack originalStack, ItemStack resultSwab) {
        if (player.getAbilities().instabuild) {
            if (!player.getInventory().add(resultSwab)) {
                player.drop(resultSwab, false);
            }
            return;
        }
        if (originalStack.getCount() == 1) {
            player.setItemInHand(hand, resultSwab);
        } else {
            originalStack.shrink(1);
            if (!player.getInventory().add(resultSwab)) {
                player.drop(resultSwab, false);
            }
        }
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        Level level = context.getLevel();
        ItemStack stack = context.getItemInHand();
        if (player == null || !player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }

        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) return InteractionResult.PASS;

        if (!level.isClientSide()) {
            ItemStack filled = createBlockSwab(state);
            giveSwabResult(player, context.getHand(), stack, filled);
            level.playSound(null, pos, SoundEvents.WOOL_PLACE, SoundSource.PLAYERS, 0.8f, 1.35f);
            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.displayClientMessage(
                        Component.literal("Collected scent: " + state.getBlock().getName().getString())
                                .withStyle(ChatFormatting.AQUA),
                        true
                );
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand usedHand) {
        ItemStack stack = player.getItemInHand(usedHand);
        if (!player.isShiftKeyDown()) {
            return InteractionResultHolder.pass(stack);
        }

        if (usedHand == InteractionHand.MAIN_HAND) {
            ItemStack offhand = player.getOffhandItem();
            if (!offhand.isEmpty() && !(offhand.getItem() instanceof ScentSwabItem)) {
                if (!level.isClientSide()) {
                    ItemStack filled = createItemSwab(offhand.getItem());
                    giveSwabResult(player, usedHand, stack, filled);
                    level.playSound(null, player.blockPosition(), SoundEvents.WOOL_PLACE, SoundSource.PLAYERS, 0.8f, 1.4f);
                    if (player instanceof ServerPlayer serverPlayer) {
                        serverPlayer.displayClientMessage(
                                Component.literal("Collected scent: " + offhand.getItem().getDescription().getString())
                                        .withStyle(ChatFormatting.AQUA),
                                true
                        );
                    }
                }
                return InteractionResultHolder.sidedSuccess(player.getItemInHand(usedHand), level.isClientSide());
            }
        }

        if (hasScent(stack)) {
            if (!level.isClientSide()) {
                ItemStack clean = new ItemStack(ModItems.SCENT_SWAB.get(), 1);
                giveSwabResult(player, usedHand, stack, clean);
                level.playSound(null, player.blockPosition(), SoundEvents.BRUSH_GENERIC, SoundSource.PLAYERS, 0.75f, 1.2f);
                if (player instanceof ServerPlayer serverPlayer) {
                    serverPlayer.displayClientMessage(
                            Component.literal("Wiped Scent Swab clean.").withStyle(ChatFormatting.GRAY),
                            true
                    );
                }
            }
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(usedHand), level.isClientSide());
        }

        return InteractionResultHolder.pass(stack);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return hasScent(stack) || super.isFoil(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltipComponents, TooltipFlag tooltipFlag) {
        if (!hasScent(stack)) {
            tooltipComponents.add(Component.literal("How to use:").withStyle(ChatFormatting.GRAY));
            tooltipComponents.add(Component.literal("• Right-click a player, dragon, or mob to collect its scent").withStyle(ChatFormatting.DARK_AQUA));
            tooltipComponents.add(Component.literal("• Shift + right-click a block to collect its scent").withStyle(ChatFormatting.DARK_AQUA));
            tooltipComponents.add(Component.literal("• Shift + right-click air with an off-hand item to copy its scent").withStyle(ChatFormatting.DARK_AQUA));
            return;
        }

        CompoundTag tag = getScentTag(stack);
        String label = tag.getString(TAG_LABEL);
        String category = tag.getString(TAG_CATEGORY);

        tooltipComponents.add(Component.literal("Sampled Scent: ")
                .withStyle(ChatFormatting.GRAY)
                .append(Component.literal(label).withStyle(ChatFormatting.GOLD)));

        if ("entity".equals(tag.getString(TAG_KIND))) {
            String typeLabel = category.isEmpty() ? "Creature" : Character.toUpperCase(category.charAt(0)) + category.substring(1);
            if (tag.contains(TAG_ENTITY_TYPE)) {
                ResourceLocation id = ResourceLocation.tryParse(tag.getString(TAG_ENTITY_TYPE));
                if (id != null) {
                    Optional<EntityType<?>> et = BuiltInRegistries.ENTITY_TYPE.getOptional(id);
                    if (et.isPresent()) {
                        typeLabel += " (" + et.get().getDescription().getString() + ")";
                    }
                }
            }
            tooltipComponents.add(Component.literal("Type: " + typeLabel).withStyle(ChatFormatting.DARK_GREEN));
        }

        tooltipComponents.add(Component.literal("Right-click your Deadly Nadder to track").withStyle(ChatFormatting.YELLOW));
        tooltipComponents.add(Component.literal("Shift + right-click air to wipe clean").withStyle(ChatFormatting.DARK_GRAY));
    }

    public static UUID getSampledEntityUuid(CompoundTag tag) {
        return tag.hasUUID(TAG_ENTITY_UUID) ? tag.getUUID(TAG_ENTITY_UUID) : null;
    }
}