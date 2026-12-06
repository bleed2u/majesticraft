package com.example.majesticraft.economy;

import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.Collection;

/**
 * <pre>
 * /cash  give|take|set &lt;players&gt; &lt;amount&gt;   (operators)
 * /bank  give|take|set &lt;players&gt; &lt;amount&gt;   (operators)
 * /deposit  &lt;amount&gt;                      cash -> bank
 * /withdraw &lt;amount&gt;                      bank -> cash
 * </pre>
 */
public final class MoneyCommands {
    private enum Mode { GIVE, TAKE, SET }

    private MoneyCommands() {
    }

    public static void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                Economy.get(server).sync(handler.player));

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(account("cash", false));
            dispatcher.register(account("bank", true));
            dispatcher.register(CommandManager.literal("deposit")
                    .then(CommandManager.argument("amount", LongArgumentType.longArg(1))
                            .executes(c -> transfer(c, true))));
            dispatcher.register(CommandManager.literal("withdraw")
                    .then(CommandManager.argument("amount", LongArgumentType.longArg(1))
                            .executes(c -> transfer(c, false))));
        });
    }

    private static LiteralArgumentBuilder<ServerCommandSource> account(String name, boolean bank) {
        LiteralArgumentBuilder<ServerCommandSource> root = CommandManager.literal(name)
                .requires(source -> source.hasPermissionLevel(2));
        for (Mode mode : Mode.values()) {
            long min = mode == Mode.SET ? 0 : 1;
            root.then(CommandManager.literal(mode.name().toLowerCase())
                    .then(CommandManager.argument("players", EntityArgumentType.players())
                            .then(CommandManager.argument("amount", LongArgumentType.longArg(min, Economy.LIMIT))
                                    .executes(c -> change(c, bank, mode)))));
        }
        return root;
    }

    private static int change(CommandContext<ServerCommandSource> context, boolean bank, Mode mode)
            throws CommandSyntaxException {
        Collection<ServerPlayerEntity> players = EntityArgumentType.getPlayers(context, "players");
        long amount = LongArgumentType.getLong(context, "amount");
        Economy economy = Economy.get(context.getSource().getServer());
        for (ServerPlayerEntity player : players) {
            long current = bank ? economy.bank(player.getUuid()) : economy.cash(player.getUuid());
            long value = switch (mode) {
                case GIVE -> current + amount;
                case TAKE -> current - amount;
                case SET -> amount;
            };
            if (bank) {
                economy.setBank(player.getUuid(), value);
            } else {
                economy.setCash(player.getUuid(), value);
            }
            economy.sync(player);
            if (mode == Mode.GIVE) {
                player.sendMessage(Text.literal((bank ? "Банк: +$" : "Наличные: +$") + amount), true);
            }
        }
        String where = bank ? "на счёт" : "наличными";
        String text = switch (mode) {
            case GIVE -> "Выдано $" + amount + " " + where + ": ";
            case TAKE -> "Списано $" + amount + " (" + (bank ? "счёт" : "наличные") + "): ";
            case SET -> "Установлено $" + amount + " (" + (bank ? "счёт" : "наличные") + "): ";
        };
        context.getSource().sendFeedback(() -> Text.literal(text + players.size() + " игр."), true);
        return players.size();
    }

    private static int transfer(CommandContext<ServerCommandSource> context, boolean toBank)
            throws CommandSyntaxException {
        ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
        long amount = LongArgumentType.getLong(context, "amount");
        Economy economy = Economy.get(context.getSource().getServer());
        long from = toBank ? economy.cash(player.getUuid()) : economy.bank(player.getUuid());
        if (from < amount) {
            context.getSource().sendError(Text.literal("Недостаточно средств."));
            return 0;
        }
        if (toBank) {
            economy.setCash(player.getUuid(), from - amount);
            economy.setBank(player.getUuid(), economy.bank(player.getUuid()) + amount);
        } else {
            economy.setBank(player.getUuid(), from - amount);
            economy.setCash(player.getUuid(), economy.cash(player.getUuid()) + amount);
        }
        economy.sync(player);
        context.getSource().sendFeedback(() -> Text.literal((toBank ? "На счёт: $" : "Снято со счёта: $") + amount), false);
        return 1;
    }
}
