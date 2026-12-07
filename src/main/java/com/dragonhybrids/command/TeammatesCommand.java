package com.dragonhybrids.command;

import com.dragonhybrids.DragonHybridsMod;
import com.dragonhybrids.data.PlayerTeammatesSavedData;
import com.dragonhybrids.util.DragonTeammateHandler;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.Map;
import java.util.UUID;

@EventBusSubscriber(modid = DragonHybridsMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class TeammatesCommand {
    private TeammatesCommand() {}

    private static final SuggestionProvider<CommandSourceStack> SAVED_TEAMMATE_SUGGESTIONS = (ctx, builder) -> {
        if (ctx.getSource().getEntity() instanceof ServerPlayer player) {
            PlayerTeammatesSavedData data = PlayerTeammatesSavedData.get(player.server);
            return SharedSuggestionProvider.suggest(data.getTeammates(player.getUUID()).values(), builder);
        }
        return builder.buildFuture();
    };

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
                Commands.literal("teammates")
                        .requires(src -> src.getEntity() instanceof ServerPlayer)
                        .then(Commands.literal("add")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(TeammatesCommand::addTeammate)))
                        .then(Commands.literal("remove")
                                .then(Commands.argument("player", StringArgumentType.word())
                                        .suggests(SAVED_TEAMMATE_SUGGESTIONS)
                                        .executes(TeammatesCommand::removeTeammate)))
                        .then(Commands.literal("list")
                                .executes(TeammatesCommand::listTeammates))
                        .then(Commands.literal("clear")
                                .executes(TeammatesCommand::clearTeammates))
        );
    }

    private static int addTeammate(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer sender = ctx.getSource().getPlayerOrException();
        ServerPlayer target = EntityArgument.getPlayer(ctx, "player");

        if (sender.getUUID().equals(target.getUUID())) {
            sender.sendSystemMessage(Component.literal("You are already protected from your own dragons.")
                    .withStyle(ChatFormatting.YELLOW));
            return 0;
        }

        PlayerTeammatesSavedData data = PlayerTeammatesSavedData.get(sender.server);
        boolean added = data.addTeammate(sender.getUUID(), target.getUUID(), target.getGameProfile().getName());
        DragonTeammateHandler.clearAggroAgainstTeammate(sender.server, sender.getUUID(), target.getUUID());

        if (added) {
            sender.sendSystemMessage(Component.literal("Added ")
                    .withStyle(ChatFormatting.GREEN)
                    .append(Component.literal(target.getGameProfile().getName()).withStyle(ChatFormatting.GOLD))
                    .append(Component.literal(" to your teammates list. Your dragons will never attack them.").withStyle(ChatFormatting.GREEN)));
        } else {
            sender.sendSystemMessage(Component.literal(target.getGameProfile().getName() + " is already on your teammates list.")
                    .withStyle(ChatFormatting.YELLOW));
        }
        return 1;
    }

    private static int removeTeammate(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer sender = ctx.getSource().getPlayerOrException();
        String targetName = StringArgumentType.getString(ctx, "player");
        PlayerTeammatesSavedData data = PlayerTeammatesSavedData.get(sender.server);

        ServerPlayer onlineTarget = sender.server.getPlayerList().getPlayerByName(targetName);
        boolean removed = false;
        String resolvedName = targetName;

        if (onlineTarget != null) {
            resolvedName = onlineTarget.getGameProfile().getName();
            removed = data.removeTeammate(sender.getUUID(), onlineTarget.getUUID());
        }
        if (!removed) {
            UUID removedUuid = data.removeTeammateByName(sender.getUUID(), targetName);
            removed = removedUuid != null;
        }

        if (removed) {
            sender.sendSystemMessage(Component.literal("Removed ")
                    .withStyle(ChatFormatting.RED)
                    .append(Component.literal(resolvedName).withStyle(ChatFormatting.GOLD))
                    .append(Component.literal(" from your teammates list.").withStyle(ChatFormatting.RED)));
            return 1;
        } else {
            sender.sendSystemMessage(Component.literal(targetName + " was not found on your teammates list.")
                    .withStyle(ChatFormatting.YELLOW));
            return 0;
        }
    }

    private static int listTeammates(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer sender = ctx.getSource().getPlayerOrException();
        PlayerTeammatesSavedData data = PlayerTeammatesSavedData.get(sender.server);
        Map<UUID, String> mates = data.getTeammates(sender.getUUID());

        if (mates.isEmpty()) {
            sender.sendSystemMessage(Component.literal("Your teammates list is empty. Use /teammates add <player>.")
                    .withStyle(ChatFormatting.GRAY));
            return 1;
        }

        String joined = String.join(", ", mates.values());
        sender.sendSystemMessage(Component.literal("Your teammates (" + mates.size() + "): ")
                .withStyle(ChatFormatting.AQUA)
                .append(Component.literal(joined).withStyle(ChatFormatting.GOLD)));
        return 1;
    }

    private static int clearTeammates(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer sender = ctx.getSource().getPlayerOrException();
        PlayerTeammatesSavedData data = PlayerTeammatesSavedData.get(sender.server);
        int count = data.clearTeammates(sender.getUUID());

        sender.sendSystemMessage(Component.literal("Cleared " + count + " teammate(s) from your list.")
                .withStyle(ChatFormatting.YELLOW));
        return 1;
    }
}