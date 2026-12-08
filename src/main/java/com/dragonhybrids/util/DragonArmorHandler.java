package com.dragonhybrids.util;

import com.dragonhybrids.DragonHybridsMod;
import com.dragonhybrids.data.DragonArmorData;
import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.item.DragonScaleArmorItem;
import com.dragonhybrids.network.HybridNetwork;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.neoforged.neoforge.entity.PartEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public final class DragonArmorHandler {

    private static final ResourceLocation ARMOR_MOD_ID =
            ResourceLocation.fromNamespaceAndPath(DragonHybridsMod.MOD_ID, "scale_forged_armor");
    private static final ResourceLocation TOUGHNESS_MOD_ID =
            ResourceLocation.fromNamespaceAndPath(DragonHybridsMod.MOD_ID, "scale_forged_toughness");
    private static final ResourceLocation KNOCKBACK_MOD_ID =
            ResourceLocation.fromNamespaceAndPath(DragonHybridsMod.MOD_ID, "scale_forged_knockback");
    private static final ResourceLocation SPEED_MOD_ID =
            ResourceLocation.fromNamespaceAndPath(DragonHybridsMod.MOD_ID, "scale_forged_speed");

    private DragonArmorHandler() {}

    public static DragonBase unwrapDragon(Entity entity) {
        if (entity instanceof DragonBase dragon) return dragon;
        if (entity instanceof PartEntity<?> part && part.getParent() instanceof DragonBase dragon) return dragon;
        return null;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        DragonBase dragon = unwrapDragon(event.getTarget());
        if (dragon == null || !dragon.isTame()) return;

        Player player = event.getEntity();
        if (dragon.getOwnerUUID() != null && !dragon.getOwnerUUID().equals(player.getUUID())) {
            return;
        }

        ItemStack held = player.getMainHandItem();
        DragonArmorData current = dragon.getData(HybridAttachments.DRAGON_ARMOR);

        // Equip or swap Scale-Forged Dragon Armor piece
        if (held.getItem() instanceof DragonScaleArmorItem armorItem) {
            if (!dragon.level().isClientSide) {
                ItemStack previous = switch (armorItem.getSlot()) {
                    case HEAD -> current.toHeadStack();
                    case CHEST -> current.toChestStack();
                    case TAIL -> current.toTailStack();
                };

                ItemStack toEquip = held.copyWithCount(1);
                DragonArmorData updated = switch (armorItem.getSlot()) {
                    case HEAD -> current.withHead(toEquip);
                    case CHEST -> current.withChest(toEquip);
                    case TAIL -> current.withTail(toEquip);
                };

                if (!player.getAbilities().instabuild) {
                    held.shrink(1);
                }
                if (!previous.isEmpty()) {
                    if (!player.getInventory().add(previous)) {
                        player.drop(previous, false);
                    }
                }

                dragon.setData(HybridAttachments.DRAGON_ARMOR, updated);
                applyArmorAttributes(dragon, updated);
                HybridNetwork.syncArmorToTracking(dragon, updated);

                dragon.level().playSound(null, dragon.blockPosition(), SoundEvents.ARMOR_EQUIP_NETHERITE.value(),
                        SoundSource.NEUTRAL, 1.0f, 1.05f);
                if (player instanceof ServerPlayer sp) {
                    sp.displayClientMessage(
                            Component.literal("Equipped ")
                                    .append(toEquip.getHoverName())
                                    .append(" on " + dragon.getDisplayName().getString())
                                    .withStyle(ChatFormatting.AQUA),
                            true
                    );
                }
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }

        // Sneak + Shears removes all equipped Scale-Forged Dragon Armor pieces
        if (player.isShiftKeyDown() && held.is(Items.SHEARS) && !current.isEmpty()) {
            if (!dragon.level().isClientSide) {
                dropAllArmor(dragon, current, player);
                dragon.setData(HybridAttachments.DRAGON_ARMOR, DragonArmorData.EMPTY);
                applyArmorAttributes(dragon, DragonArmorData.EMPTY);
                HybridNetwork.syncArmorToTracking(dragon, DragonArmorData.EMPTY);

                dragon.level().playSound(null, dragon.blockPosition(), SoundEvents.ARMOR_EQUIP_GENERIC.value(),
                        SoundSource.NEUTRAL, 1.0f, 0.85f);
                if (player instanceof ServerPlayer sp) {
                    sp.displayClientMessage(
                            Component.literal("Removed dragon armor from " + dragon.getDisplayName().getString())
                                    .withStyle(ChatFormatting.GRAY),
                            true
                    );
                }
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        DragonBase armoredDragon = unwrapDragon(event.getEntity());
        if (armoredDragon != null && !armoredDragon.level().isClientSide()) {
            DragonArmorData armor = armoredDragon.getData(HybridAttachments.DRAGON_ARMOR);
            double mitigation = computeEquippedScaleMitigation(armor, event.getSource());
            if (mitigation > 0.0D) event.setAmount((float) Math.max(0.5D, event.getAmount() * (1.0D - mitigation)));
        }
        DragonBase dragon = unwrapDragon(event.getEntity());
        if (dragon == null) return;

        DragonArmorData armor = armoredDragon.getData(HybridAttachments.DRAGON_ARMOR);
        if (armor.isEmpty()) return;

        DamageSource source = event.getSource();
        if (source.is(DamageTypeTags.IS_FIRE) && (armor.countAttuned("monstrousnightmare") > 0 || armor.countAttuned("terribleterror") > 0)) {
            dragon.clearFire();
            event.setCanceled(true);
            return;
        }
        if (source.is(DamageTypeTags.IS_LIGHTNING) && armor.countAttuned("skrill") > 0) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPostDamage(LivingDamageEvent.Post event) {
        DragonBase dragon = unwrapDragon(event.getEntity());
        if (dragon == null || dragon.level().isClientSide) return;

        DragonArmorData armor = dragon.getData(HybridAttachments.DRAGON_ARMOR);
        int nadderPieces = armor.countAttuned("deadlynadder") + armor.countAttuned("speedstinger");
        if (nadderPieces > 0 && event.getSource().getDirectEntity() instanceof LivingEntity attacker && attacker != dragon) {
            attacker.hurt(dragon.damageSources().thorns(dragon), 1.5f * nadderPieces);
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        DragonBase dragon = unwrapDragon(event.getEntity());
        if (dragon == null || dragon.level().isClientSide) return;

        DragonArmorData armor = dragon.getData(HybridAttachments.DRAGON_ARMOR);
        if (!armor.isEmpty()) {
            dropAllArmor(dragon, armor, null);
            dragon.setData(HybridAttachments.DRAGON_ARMOR, DragonArmorData.EMPTY);
        }
    }

    public static void applyArmorAttributes(DragonBase dragon, DragonArmorData armor) {
        double totalArmor = 0.0D;
        double totalToughness = 0.0D;
        double totalKb = 0.0D;

        if (armor.hasHead()) {
            totalArmor += DragonScaleArmorItem.Slot.HEAD.armorBonus();
            totalToughness += DragonScaleArmorItem.Slot.HEAD.toughnessBonus();
        }
        if (armor.hasChest()) {
            totalArmor += DragonScaleArmorItem.Slot.CHEST.armorBonus();
            totalToughness += DragonScaleArmorItem.Slot.CHEST.toughnessBonus();
            totalKb += DragonScaleArmorItem.Slot.CHEST.knockbackResistance();
        }
        if (armor.hasTail()) {
            totalArmor += DragonScaleArmorItem.Slot.TAIL.armorBonus();
            totalToughness += DragonScaleArmorItem.Slot.TAIL.toughnessBonus();
            totalKb += DragonScaleArmorItem.Slot.TAIL.knockbackResistance();
        }

        totalArmor += 1.0D * armor.countAttuned("hideouszippleback");
        totalToughness += 1.0D * armor.countAttuned("whisperingdeath");
        totalKb += 0.10D * armor.countAttuned("hobgobbler");
        int groncklePieces = armor.countAttuned("gronckle");
        if (groncklePieces > 0) {
            totalToughness += 1.5D * groncklePieces;
        }

        int nightFuryPieces = armor.countAttuned("nightfury");
        double speedBonus = nightFuryPieces * 0.10D + armor.countAttuned("speedstinger") * 0.08D;

        setOrRemoveModifier(dragon.getAttribute(Attributes.ARMOR), ARMOR_MOD_ID, totalArmor, AttributeModifier.Operation.ADD_VALUE);
        setOrRemoveModifier(dragon.getAttribute(Attributes.ARMOR_TOUGHNESS), TOUGHNESS_MOD_ID, totalToughness, AttributeModifier.Operation.ADD_VALUE);
        setOrRemoveModifier(dragon.getAttribute(Attributes.KNOCKBACK_RESISTANCE), KNOCKBACK_MOD_ID, totalKb, AttributeModifier.Operation.ADD_VALUE);
        setOrRemoveModifier(dragon.getAttribute(Attributes.MOVEMENT_SPEED), SPEED_MOD_ID, speedBonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    private static void setOrRemoveModifier(
            AttributeInstance inst,
            ResourceLocation id,
            double amount,
            AttributeModifier.Operation op
    ) {
        if (inst == null) return;
        inst.removeModifier(id);
        if (Math.abs(amount) > 0.0001D) {
            inst.addPermanentModifier(new AttributeModifier(id, amount, op));
        }
    }

    private static void dropAllArmor(DragonBase dragon, DragonArmorData armor, Player receiver) {
        ItemStack[] pieces = new ItemStack[]{
                armor.toHeadStack(),
                armor.toChestStack(),
                armor.toTailStack()
        };
        for (ItemStack stack : pieces) {
            if (stack.isEmpty()) continue;
            if (receiver != null && receiver.getInventory().add(stack)) {
                continue;
            }
            ItemEntity drop = new ItemEntity(dragon.level(), dragon.getX(), dragon.getY() + 0.6D, dragon.getZ(), stack);
            dragon.level().addFreshEntity(drop);
        }
    }

    private static double computeEquippedScaleMitigation(DragonArmorData armor, DamageSource source) {
        if (armor == null || armor.isEmpty()) return 0.0D;
        if (source.is(net.minecraft.world.damagesource.DamageTypes.FELL_OUT_OF_WORLD)) return 0.0D;
        double headTier = slotTierWeight(armor.headItem(), armor.headSpecies(), 0.08D);
        double chestTier = slotTierWeight(armor.chestItem(), armor.chestSpecies(), 0.14D);
        double tailTier = slotTierWeight(armor.tailItem(), armor.tailSpecies(), 0.08D);
        double mitigation = headTier + chestTier + tailTier;
        if (armor.equippedCount() >= 3) mitigation += 0.05D;
        if (source.is(DamageTypeTags.BYPASSES_ARMOR) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) mitigation *= 0.65D;
        return Math.min(0.45D, Math.max(0.0D, mitigation));
    }

    private static double slotTierWeight(String itemId, String species, double baseWeight) {
        if (itemId == null || itemId.isEmpty()) return 0.0D;
        String normId = itemId.toLowerCase(java.util.Locale.ROOT);
        String normSp = DragonArmorData.normalizeSpecies(species);
        double tierMult = 1.0D;
        if (normId.contains("netherite") || normId.contains("dragonsteel")) tierMult = 1.25D;
        else if (!normSp.isEmpty()) tierMult = 1.12D;
        return baseWeight * tierMult;
    }
}
