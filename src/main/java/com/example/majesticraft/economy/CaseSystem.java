package com.example.majesticraft.economy;

import com.example.majesticraft.MajesticraftMod;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Server side of the CraftCoin shop: buying cases, opening them and exchanging CraftCoin for cash. The client only
 * says what it wants; prices, prizes and balances live here.
 */
public final class CaseSystem {
    /** Client -> server: buy cases (case id, amount). */
    public static final Identifier BUY_CASE_PACKET = MajesticraftMod.id("buy_case");
    /** Client -> server: open cases (case id, amount 1..5). */
    public static final Identifier OPEN_CASE_PACKET = MajesticraftMod.id("open_case");
    /** Client -> server: exchange CraftCoin for cash (pack id). */
    public static final Identifier BUY_CURRENCY_PACKET = MajesticraftMod.id("buy_currency");
    /** Server -> client: what the player got (case id, amount, then the index of every prize). */
    public static final Identifier CASE_RESULT_PACKET = MajesticraftMod.id("case_result");
    /** Server -> every client: somebody opened a case (player name, case id, amount, prize indices). */
    public static final Identifier CASE_DROP_PACKET = MajesticraftMod.id("case_drop");

    public static final int MAX_BUY = 50;
    public static final int MAX_OPEN = 5;

    private CaseSystem() {
    }

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(BUY_CASE_PACKET, (server, player, handler, buf, sender) -> {
            String caseId = buf.readString(32);
            int amount = Math.max(1, Math.min(MAX_BUY, buf.readVarInt()));
            server.execute(() -> buyCases(server, player, caseId, amount));
        });
        ServerPlayNetworking.registerGlobalReceiver(OPEN_CASE_PACKET, (server, player, handler, buf, sender) -> {
            String caseId = buf.readString(32);
            int amount = Math.max(1, Math.min(MAX_OPEN, buf.readVarInt()));
            server.execute(() -> openCases(server, player, caseId, amount));
        });
        ServerPlayNetworking.registerGlobalReceiver(BUY_CURRENCY_PACKET, (server, player, handler, buf, sender) -> {
            String packId = buf.readString(32);
            server.execute(() -> buyCurrency(server, player, packId));
        });
    }

    private static void buyCases(MinecraftServer server, ServerPlayerEntity player, String caseId, int amount) {
        CaseCatalog.Case c = CaseCatalog.find(caseId);
        if (c == null || !player.isAlive()) {
            return;
        }
        Economy economy = Economy.get(server);
        UUID id = player.getUuid();
        long total = c.price() * amount;
        if (economy.coins(id) < total) {
            player.sendMessage(Text.translatable("menu.majesticraft.no_coins"), true);
            return;
        }
        economy.setCoins(id, economy.coins(id) - total);
        economy.addCases(id, caseId, amount);
        economy.sync(player);
        player.sendMessage(Text.translatable("menu.majesticraft.case_bought", Text.translatable(
                "case.majesticraft." + caseId), amount), true);
    }

    private static void openCases(MinecraftServer server, ServerPlayerEntity player, String caseId, int amount) {
        CaseCatalog.Case c = CaseCatalog.find(caseId);
        if (c == null || !player.isAlive() || player.isSpectator()) {
            return;
        }
        Economy economy = Economy.get(server);
        UUID id = player.getUuid();
        if (economy.caseCount(id, caseId) < amount) {
            player.sendMessage(Text.translatable("menu.majesticraft.no_cases"), true);
            return;
        }
        economy.addCases(id, caseId, -amount);

        int[] won = new int[amount];
        for (int i = 0; i < amount; i++) {
            won[i] = c.roll(ThreadLocalRandom.current());
            give(economy, player, c.loot().get(won[i]));
        }
        economy.sync(player);

        PacketByteBuf result = resultPacket(caseId, won);
        ServerPlayNetworking.send(player, CASE_RESULT_PACKET, result);

        for (ServerPlayerEntity other : PlayerLookup.all(server)) {
            PacketByteBuf drop = PacketByteBufs.create();
            drop.writeString(player.getName().getString(), 32);
            drop.writeString(caseId, 32);
            drop.writeVarInt(amount);
            for (int index : won) {
                drop.writeVarInt(index);
            }
            ServerPlayNetworking.send(other, CASE_DROP_PACKET, drop);
        }
    }

    private static PacketByteBuf resultPacket(String caseId, int[] won) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeString(caseId, 32);
        buf.writeVarInt(won.length);
        for (int index : won) {
            buf.writeVarInt(index);
        }
        return buf;
    }

    private static void give(Economy economy, ServerPlayerEntity player, CaseCatalog.Reward reward) {
        UUID id = player.getUuid();
        if (reward.isCash()) {
            economy.setCash(id, economy.cash(id) + reward.cash());
            return;
        }
        Item item = Registries.ITEM.get(new Identifier(reward.item()));
        int left = reward.count();
        while (left > 0) {
            int part = Math.min(left, item.getMaxCount());
            player.getInventory().offerOrDrop(new ItemStack(item, part));
            left -= part;
        }
    }

    private static void buyCurrency(MinecraftServer server, ServerPlayerEntity player, String packId) {
        CurrencyCatalog.Pack pack = CurrencyCatalog.find(packId);
        if (pack == null || !player.isAlive()) {
            return;
        }
        Economy economy = Economy.get(server);
        UUID id = player.getUuid();
        if (economy.coins(id) < pack.coins()) {
            player.sendMessage(Text.translatable("menu.majesticraft.no_coins"), true);
            return;
        }
        if (economy.cash(id) + pack.cash() > Economy.LIMIT) {
            return;
        }
        economy.setCoins(id, economy.coins(id) - pack.coins());
        economy.setCash(id, economy.cash(id) + pack.cash());
        economy.sync(player);
        player.sendMessage(Text.translatable("menu.majesticraft.currency_bought", pack.cash()), true);
    }
}
