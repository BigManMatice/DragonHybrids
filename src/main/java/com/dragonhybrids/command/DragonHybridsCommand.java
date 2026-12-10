package com.dragonhybrids.command;

import com.dragonhybrids.data.HybridAttachments;
import com.dragonhybrids.data.HybridData;
import com.dragonhybrids.data.OreWatchlistData;
import com.dragonhybrids.item.GeneticLensItem;
import com.dragonhybrids.util.GronckleUtilityHandler;
import com.dragonhybrids.util.HybridHelper;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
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
                .then(Commands.literal("inspect")
                        .executes(DragonHybridsCommand::inspectDragonGui))
                .then(Commands.literal("stage")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.argument("level", IntegerArgumentType.integer(1, 5))
                                .executes(ctx -> {
                                    int stage = IntegerArgumentType.getInteger(ctx, "level");
                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                    List<DragonBase> dragons = player.level().getEntitiesOfClass(DragonBase.class, player.getBoundingBox().inflate(24.0D));
                                    if (dragons.isEmpty()) {
                                        ctx.getSource().sendFailure(Component.literal("No dragon found within 24 blocks."));
                                        return 0;
                                    }
                                    DragonBase nearest = dragons.get(0);
                                    com.dragonhybrids.util.DragonStageScalingHandler.setStage(nearest, stage);
                                    ctx.getSource().sendSuccess(() -> Component.literal(
                                            "Set " + nearest.getDisplayName().getString() + " to Stage " + stage
                                                    + " (" + (int) nearest.getMaxHealth() + " HP, "
                                                    + String.format(java.util.Locale.ROOT, "%.2fx", com.dragonhybrids.util.DragonStageScalingHandler.getAbilityDamageMultiplier(nearest))
                                                    + " ability power)"
                                    ), true);
                                    return 1;
                                })))
                .then(Commands.literal("tracker")
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            com.dragonhybrids.util.DragonReputationHandler.sendTrackerReadout(player);
                            return 1;
                        }))
                .then(Commands.literal("dump")
                        .executes(DragonHybridsCommand::inspectDragonGui))
                .then(buildWatchlistCommand())
                .then(Commands.literal("make_apex")
                        .requires(src -> src.hasPermission(2))
                        .executes(DragonHybridsCommand::makeNearestDragonApex))
                .then(buildSpawnApexCommand()
                        .requires(src -> src.hasPermission(2)))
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

    private static int inspectDragonGui(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ServerLevel level = ctx.getSource().getLevel();

        // 1. Prefer the dragon the player is directly looking at within 24 blocks
        DragonBase target = null;
        Vec3 eye = player.getEyePosition(1.0F);
        Vec3 look = player.getViewVector(1.0F);
        Vec3 end = eye.add(look.scale(24.0D));
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(
                player, eye, end, player.getBoundingBox().expandTowards(look.scale(24.0D)).inflate(1.5D),
                e -> e instanceof DragonBase && e.isAlive(), 24.0D * 24.0D
        );
        if (hit != null && hit.getEntity() instanceof DragonBase lookedAt) {
            target = lookedAt;
        }

        // 2. Fallback to nearest dragon within 24 blocks
        if (target == null) {
            Vec3 pos = player.position();
            List<DragonBase> dragons = level.getEntitiesOfClass(
                    DragonBase.class,
                    AABB.ofSize(pos, 24.0D, 24.0D, 24.0D)
            );
            if (!dragons.isEmpty()) {
                target = dragons.stream()
                        .min(Comparator.comparingDouble(d -> d.distanceToSqr(pos)))
                        .orElse(null);
            }
        }

        if (target == null) {
            ctx.getSource().sendFailure(Component.literal("Look at or stand near a dragon within 24 blocks to inspect its genetics."));
            return 0;
        }

        GeneticLensItem.openInspector(player, level, target);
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
                "Spawned " + data.hybridSpeciesName() + " (" + data.displayLineage() + ") — right-click with Genetic Lens or run /dragonhybrids inspect"
        ).withStyle(ChatFormatting.GOLD), true);

        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildSpawnApexCommand() {
        var genArg = Commands.argument("generation", IntegerArgumentType.integer(1, 20))
                .executes(ctx -> spawnApexDragon(
                        ctx,
                        ResourceLocationArgument.getId(ctx, "species1"),
                        ResourceLocationArgument.getId(ctx, "species2"),
                        IntegerArgumentType.getInteger(ctx, "generation")
                ));

        var species2Arg = Commands.argument("species2", ResourceLocationArgument.id())
                .suggests(DRAGON_SPECIES_SUGGESTIONS)
                .executes(ctx -> spawnApexDragon(
                        ctx,
                        ResourceLocationArgument.getId(ctx, "species1"),
                        ResourceLocationArgument.getId(ctx, "species2"),
                        2
                ))
                .then(genArg);

        var species1Arg = Commands.argument("species1", ResourceLocationArgument.id())
                .suggests(DRAGON_SPECIES_SUGGESTIONS)
                .executes(ctx -> spawnApexDragon(
                        ctx,
                        ResourceLocationArgument.getId(ctx, "species1"),
                        null,
                        1
                ))
                .then(species2Arg);

        return Commands.literal("spawn_apex").then(species1Arg);
    }

    private static int makeNearestDragonApex(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ServerLevel level = ctx.getSource().getLevel();

        DragonBase target = null;
        Vec3 eye = player.getEyePosition(1.0F);
        Vec3 look = player.getViewVector(1.0F);
        Vec3 end = eye.add(look.scale(24.0D));
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(
                player, eye, end, player.getBoundingBox().expandTowards(look.scale(24.0D)).inflate(1.5D),
                e -> e instanceof DragonBase && e.isAlive(), 24.0D * 24.0D
        );
        if (hit != null && hit.getEntity() instanceof DragonBase lookedAt) {
            target = lookedAt;
        }
        if (target == null) {
            Vec3 pos = player.position();
            List<DragonBase> dragons = level.getEntitiesOfClass(DragonBase.class, AABB.ofSize(pos, 24.0D, 24.0D, 24.0D));
            if (!dragons.isEmpty()) {
                target = dragons.stream().min(Comparator.comparingDouble(d -> d.distanceToSqr(pos))).orElse(null);
            }
        }
        if (target == null) {
            ctx.getSource().sendFailure(Component.literal("Look at or stand near a dragon within 24 blocks."));
            return 0;
        }

        com.dragonhybrids.util.ApexDragonHandler.setApex(target, true, true);
        DragonBase finalTarget = target;
        ctx.getSource().sendSuccess(() -> Component.literal("Awakened ")
                .withStyle(ChatFormatting.GOLD)
                .append(Component.literal("APEX " + finalTarget.getDisplayName().getString()).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
                .append(Component.literal(" (" + (int) finalTarget.getMaxHealth() + " HP)").withStyle(ChatFormatting.GOLD)), true);
        return 1;
    }

    private static int spawnApexDragon(
            CommandContext<CommandSourceStack> ctx,
            ResourceLocation species1,
            ResourceLocation species2,
            int generation
    ) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.getLevel();

        if (species2 == null || species1.equals(species2)) {
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(species1).orElse(null);
            if (type == null) {
                source.sendFailure(Component.literal("Unknown dragon species: " + species1));
                return 0;
            }
            Entity created = type.spawn(level, null, null, BlockPos.containing(source.getPosition()), MobSpawnType.COMMAND, true, false);
            if (!(created instanceof DragonBase dragon)) {
                if (created != null) created.discard();
                source.sendFailure(Component.literal("Entity is not a DragonBase: " + species1));
                return 0;
            }
            com.dragonhybrids.util.ApexDragonHandler.setApex(dragon, true, true);
            source.sendSuccess(() -> Component.literal("Spawned Purebred APEX " + HybridData.shortName(species1.toString())
                    + " (" + (int) dragon.getMaxHealth() + " HP)").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
            return 1;
        }

        int result = spawnHybrid(ctx, species1, species2, generation, null, null);
        if (result > 0) {
            Vec3 pos = source.getPosition();
            List<DragonBase> spawned = level.getEntitiesOfClass(DragonBase.class, AABB.ofSize(pos, 6.0D, 6.0D, 6.0D));
            spawned.stream().min(Comparator.comparingDouble(d -> d.distanceToSqr(pos)))
                    .ifPresent(d -> com.dragonhybrids.util.ApexDragonHandler.setApex(d, true, true));
        }
        return result;
    }
}
