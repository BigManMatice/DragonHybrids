package com.dragonhybrids.command;

import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import com.dragonhybrids.data.OreWatchlistData;
import com.dragonhybrids.util.CaveCompanionHandler;
import com.dragonhybrids.util.GronckleUtilityHandler;
import com.dragonhybrids.util.HybridHelper;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.dragonbond.data.DragonBondData;
import net.dragonbond.gender.Genders;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.magister.liberanimalium.chassis.component.ranged.OmniAttackHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

public final class DragonHybridsCommand {
    private static final SuggestionProvider<CommandSourceStack> DRAGON_SPECIES_SUGGESTIONS =
            (ctx, builder) -> SharedSuggestionProvider.suggestResource(
                    BuiltInRegistries.ENTITY_TYPE.keySet().stream()
                            .filter(id -> id.getNamespace().equals("bookofdragons")),
                    builder
            );

    private static final SuggestionProvider<CommandSourceStack> WATCHABLE_ORE_SUGGESTIONS =
            (ctx, builder) -> SharedSuggestionProvider.suggestResource(
                    BuiltInRegistries.BLOCK.keySet().stream()
                            .filter(DragonHybridsCommand::isSuggestibleOreId),
                    builder
            );

    private static final SuggestionProvider<CommandSourceStack> PLAYER_WATCHLIST_SUGGESTIONS =
            (ctx, builder) -> {
                if (ctx.getSource().getEntity() instanceof ServerPlayer player) {
                    OreWatchlistData data = player.getData(HybridAttachments.ORE_WATCHLIST);
                    return SharedSuggestionProvider.suggestResource(data.ores().stream(), builder);
                }
                return builder.buildFuture();
            };

    private DragonHybridsCommand() {}

    private static boolean isSuggestibleOreId(ResourceLocation id) {
        String path = id.getPath();
        if (path.contains("_ore") || path.startsWith("ore_") || path.equals("ancient_debris")) {
            return true;
        }
        Block block = BuiltInRegistries.BLOCK.get(id);
        return block != null && block != Blocks.AIR && block.defaultBlockState().is(Tags.Blocks.ORES);
    }

    public static void register(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();

        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("dragonhybrids")
                .then(Commands.literal("bore")
                        .requires(src -> src.hasPermission(2))
                        .executes(GronckleUtilityHandler::toggleBoreCommand))
                .then(Commands.literal("dump")
                        .requires(src -> src.hasPermission(2))
                        .executes(DragonHybridsCommand::dumpNearestDragon))
                .then(buildWatchlistCommand())
                .then(buildSpawnCommand()
                        .requires(src -> src.hasPermission(2)));

        LiteralArgumentBuilder<CommandSourceStack> standaloneWatchlist = Commands.literal("watchlist")
                .requires(src -> true)
                .then(Commands.literal("add")
                        .then(Commands.argument("ore_block", ResourceLocationArgument.id())
                                .suggests(WATCHABLE_ORE_SUGGESTIONS)
                                .executes(DragonHybridsCommand::addWatchlistOre)))
                .then(Commands.literal("remove")
                        .then(Commands.argument("ore_block", ResourceLocationArgument.id())
                                .suggests(PLAYER_WATCHLIST_SUGGESTIONS)
                                .executes(DragonHybridsCommand::removeWatchlistOre)))
                .then(Commands.literal("list")
                        .executes(DragonHybridsCommand::listWatchlistOres))
                .then(Commands.literal("clear")
                        .executes(DragonHybridsCommand::clearWatchlistOres));

        dispatcher.register(root);
        dispatcher.register(standaloneWatchlist);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildWatchlistCommand() {
        return Commands.literal("watchlist")
                .then(Commands.literal("add")
                        .then(Commands.argument("ore_block", ResourceLocationArgument.id())
                                .suggests(WATCHABLE_ORE_SUGGESTIONS)
                                .executes(DragonHybridsCommand::addWatchlistOre)))
                .then(Commands.literal("remove")
                        .then(Commands.argument("ore_block", ResourceLocationArgument.id())
                                .suggests(PLAYER_WATCHLIST_SUGGESTIONS)
                                .executes(DragonHybridsCommand::removeWatchlistOre)))
                .then(Commands.literal("list")
                        .executes(DragonHybridsCommand::listWatchlistOres))
                .then(Commands.literal("clear")
                        .executes(DragonHybridsCommand::clearWatchlistOres));
    }

    private static int addWatchlistOre(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ResourceLocation oreId = ResourceLocationArgument.getId(ctx, "ore_block");
        Block block = BuiltInRegistries.BLOCK.getOptional(oreId).orElse(null);

        if (block == null || block == Blocks.AIR) {
            ctx.getSource().sendFailure(Component.literal("Unknown block: " + oreId));
            return 0;
        }

        OreWatchlistData current = player.getData(HybridAttachments.ORE_WATCHLIST);
        OreWatchlistData updated = current.addOre(oreId);
        player.setData(HybridAttachments.ORE_WATCHLIST, updated);

        ctx.getSource().sendSuccess(() -> Component.literal("Added ")
                .withStyle(ChatFormatting.GREEN)
                .append(block.getName().copy().withStyle(ChatFormatting.AQUA))
                .append(Component.literal(" (" + oreId + ") to your personal dragon ore watchlist.").withStyle(ChatFormatting.GREEN)), false);
        return 1;
    }

    private static int removeWatchlistOre(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ResourceLocation oreId = ResourceLocationArgument.getId(ctx, "ore_block");
        OreWatchlistData current = player.getData(HybridAttachments.ORE_WATCHLIST);

        if (!current.contains(oreId)) {
            ctx.getSource().sendFailure(Component.literal(oreId + " is not on your ore watchlist."));
            return 0;
        }

        OreWatchlistData updated = current.removeOre(oreId);
        player.setData(HybridAttachments.ORE_WATCHLIST, updated);

        ctx.getSource().sendSuccess(() -> Component.literal("Removed " + oreId + " from your personal ore watchlist.")
                .withStyle(ChatFormatting.YELLOW), false);
        return 1;
    }

    private static int listWatchlistOres(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        OreWatchlistData current = player.getData(HybridAttachments.ORE_WATCHLIST);

        if (current.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.literal("Your ore watchlist is empty (dragons alert on Diamond, Emerald, and Ancient Debris by default). Use /dragonhybrids watchlist add <ore_block> to customize.")
                    .withStyle(ChatFormatting.GRAY), false);
            return 1;
        }

        String formatted = current.ores().stream()
                .map(id -> {
                    Block b = BuiltInRegistries.BLOCK.get(id);
                    String name = (b != null && b != Blocks.AIR) ? b.getName().getString() : id.getPath();
                    return "• " + name + " (" + id + ")";
                })
                .collect(Collectors.joining("\n"));

        ctx.getSource().sendSuccess(() -> Component.literal("=== " + player.getName().getString() + "'s Dragon Ore Watchlist ===\n" + formatted)
                .withStyle(ChatFormatting.AQUA), false);
        return 1;
    }

    private static int clearWatchlistOres(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        player.setData(HybridAttachments.ORE_WATCHLIST, OreWatchlistData.EMPTY);
        ctx.getSource().sendSuccess(() -> Component.literal("Cleared your personal dragon ore watchlist.")
                .withStyle(ChatFormatting.YELLOW), false);
        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildSpawnCommand() {
        var abilityArg = Commands.argument("ability_parent", ResourceLocationArgument.id())
                .suggests(DRAGON_SPECIES_SUGGESTIONS)
                .executes(ctx -> spawnHybrid(
                        ctx,
                        ResourceLocationArgument.getId(ctx, "mother_species"),
                        ResourceLocationArgument.getId(ctx, "father_species"),
                        IntegerArgumentType.getInteger(ctx, "generation"),
                        ResourceLocationArgument.getId(ctx, "breath_parent"),
                        ResourceLocationArgument.getId(ctx, "ability_parent")
                ));

        var breathArg = Commands.argument("breath_parent", ResourceLocationArgument.id())
                .suggests(DRAGON_SPECIES_SUGGESTIONS)
                .executes(ctx -> spawnHybrid(
                        ctx,
                        ResourceLocationArgument.getId(ctx, "mother_species"),
                        ResourceLocationArgument.getId(ctx, "father_species"),
                        IntegerArgumentType.getInteger(ctx, "generation"),
                        ResourceLocationArgument.getId(ctx, "breath_parent"),
                        null
                ))
                .then(abilityArg);

        var generationArg = Commands.argument("generation", IntegerArgumentType.integer(1, 20))
                .executes(ctx -> spawnHybrid(
                        ctx,
                        ResourceLocationArgument.getId(ctx, "mother_species"),
                        ResourceLocationArgument.getId(ctx, "father_species"),
                        IntegerArgumentType.getInteger(ctx, "generation"),
                        null,
                        null
                ))
                .then(breathArg);

        var fatherArg = Commands.argument("father_species", ResourceLocationArgument.id())
                .suggests(DRAGON_SPECIES_SUGGESTIONS)
                .executes(ctx -> spawnHybrid(
                        ctx,
                        ResourceLocationArgument.getId(ctx, "mother_species"),
                        ResourceLocationArgument.getId(ctx, "father_species"),
                        1,
                        null,
                        null
                ))
                .then(generationArg);

        var motherArg = Commands.argument("mother_species", ResourceLocationArgument.id())
                .suggests(DRAGON_SPECIES_SUGGESTIONS)
                .then(fatherArg);

        return Commands.literal("spawn").then(motherArg);
    }

    private static int dumpNearestDragon(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        Vec3 pos = source.getPosition();
        ServerLevel level = source.getLevel();

        List<DragonBase> dragons = level.getEntitiesOfClass(
                DragonBase.class,
                AABB.ofSize(pos, 24.0D, 24.0D, 24.0D)
        );

        if (dragons.isEmpty()) {
            source.sendFailure(Component.literal("No DragonBase entity found within 24 blocks."));
            return 0;
        }

        DragonBase target = dragons.stream()
                .min(Comparator.comparingDouble(d -> d.distanceToSqr(pos)))
                .orElseThrow();

        HybridData hybrid = target.getData(HybridAttachments.HYBRID_DATA);
        String speciesKey = HybridHelper.getSpeciesKey(target);
        String gender = String.valueOf(Genders.of(target));

        MinecraftServer server = level.getServer();
        var bond = DragonBondData.get(server).bond(target.getUUID());

        OmniAttackHandler ranged = target.componentRegistry != null
                ? target.componentRegistry.get(OmniAttackHandler.class)
                : null;
        String liveAttackId = (ranged != null && ranged.getAttackId() != null)
                ? ranged.getAttackId().toString()
                : String.valueOf(HybridHelper.getBreathAttackId(speciesKey));

        String liveAbilityName = target.getSecondaryAbility() != null
                ? target.getSecondaryAbility().getClass().getSimpleName() + " (" + target.getSecondaryAbility().getId() + ")"
                : "None";

        String breathParent = hybrid.isHybrid() ? hybrid.effectiveBreathSpecies() : speciesKey;
        String abilityParent = hybrid.isHybrid() ? hybrid.effectiveAbilitySpecies() : speciesKey;

        source.sendSuccess(() -> Component.literal(
                "=== DragonHybrids Dump ===\n" +
                        "UUID: " + target.getUUID() + "\n" +
                        "Hybrid Species: " + hybrid.hybridSpeciesName() + "\n" +
                        "Lineage: " + hybrid.displayLineage() + "\n" +
                        "Body Build: " + speciesKey + " (Gene Weight: " + String.format("%.2f", HybridHelper.getGeneWeight(speciesKey)) + ")\n" +
                        "Tail Graft Parent: " + HybridData.shortName(hybrid.secondarySpecies()) + "\n" +
                        "Breath Gene: " + HybridData.shortName(breathParent) + " -> " + liveAttackId + "\n" +
                        "Special Move Gene: " + HybridData.shortName(abilityParent) + " -> " + liveAbilityName + "\n" +
                        "Gender (DragonBond): " + gender +
                        " | Bond Level: " + (bond != null ? bond.level : "N/A") +
                        " | Breeding: " + (bond != null ? bond.breeding : "N/A") + "\n" +
                        "Scale: " + String.format("%.3f", hybrid.scaleMultiplier()) +
                        " | Tint: #" + String.format("%06X", hybrid.blendTintRgb()) +
                        " | Visual Aura: " + hybrid.activeVisualState()
        ), false);

        return 1;
    }

    private static int spawnHybrid(
            CommandContext<CommandSourceStack> ctx,
            ResourceLocation motherId,
            ResourceLocation fatherId,
            int generation,
            ResourceLocation forcedBreathId,
            ResourceLocation forcedAbilityId
    ) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.getLevel();

        EntityType<?> motherType = BuiltInRegistries.ENTITY_TYPE.getOptional(motherId).orElse(null);
        EntityType<?> fatherType = BuiltInRegistries.ENTITY_TYPE.getOptional(fatherId).orElse(null);

        if (motherType == null || fatherType == null) {
            source.sendFailure(Component.literal("Invalid entity type ID for mother or father species."));
            return 0;
        }

        String chosenKey = HybridHelper.rollWeightedSpecies(
                motherId.toString(),
                fatherId.toString(),
                level.getRandom(),
                true
        );
        EntityType<?> chosenType = chosenKey.equals(motherId.toString()) ? motherType : fatherType;

        Entity created = chosenType.spawn(
                level,
                null,
                null,
                BlockPos.containing(source.getPosition()),
                MobSpawnType.COMMAND,
                true,
                false
        );

        if (!(created instanceof DragonBase dragon)) {
            if (created != null) {
                created.discard();
            }
            source.sendFailure(Component.literal("Resolved species is not a Book of Dragons DragonBase entity: " + chosenType));
            return 0;
        }

        String resolvedKey = BuiltInRegistries.ENTITY_TYPE.getKey(chosenType).toString();
        HybridData data = HybridHelper.createHybridData(
                motherId.toString(),
                fatherId.toString(),
                resolvedKey,
                forcedBreathId != null ? forcedBreathId.toString() : null,
                forcedAbilityId != null ? forcedAbilityId.toString() : null,
                generation,
                level.getRandom()
        );
        HybridHelper.applyHybridTraits(dragon, data);

        source.sendSuccess(() -> Component.literal(
                "Spawned " + data.hybridSpeciesName() + " (" + data.displayLineage() + ")\n" +
                        "  Body: " + HybridData.shortName(resolvedKey) +
                        " | Tail: " + HybridData.shortName(data.secondarySpecies()) +
                        " | Breath: " + HybridData.shortName(data.effectiveBreathSpecies()) +
                        " | Special Move: " + HybridHelper.describeAbilityForSpecies(data.effectiveAbilitySpecies())
        ), true);

        return 1;
    }
}