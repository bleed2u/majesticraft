package com.example.majesticraft.economy;

import com.example.majesticraft.MajesticraftMod;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.world.PersistentState;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Cash, bank account, CraftCoin (the donate currency) and the unopened cases of every player, saved with the world
 * and sent to the client for the HUD and the menu.
 */
public final class Economy extends PersistentState {
    /** Server -> client: cash, bank, CraftCoin (three longs), then the cases (count, then id + amount). */
    public static final Identifier SYNC_PACKET = MajesticraftMod.id("economy");
    public static final long LIMIT = 1_000_000_000_000L;

    private static final int CASH = 0;
    private static final int BANK = 1;
    private static final int COINS = 2;

    private final Map<UUID, long[]> accounts = new HashMap<>();
    private final Map<UUID, Map<String, Integer>> cases = new HashMap<>();

    public static Economy get(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager()
                .getOrCreate(Economy::fromNbt, Economy::new, "majesticraft_economy");
    }

    private static Economy fromNbt(NbtCompound nbt) {
        Economy economy = new Economy();
        NbtCompound all = nbt.getCompound("accounts");
        for (String key : all.getKeys()) {
            try {
                NbtCompound p = all.getCompound(key);
                UUID id = UUID.fromString(key);
                economy.accounts.put(id, new long[]{p.getLong("cash"), p.getLong("bank"), p.getLong("coins")});
                NbtCompound owned = p.getCompound("cases");
                for (String caseId : owned.getKeys()) {
                    int amount = owned.getInt(caseId);
                    if (amount > 0) {
                        economy.cases.computeIfAbsent(id, k -> new HashMap<>()).put(caseId, amount);
                    }
                }
            } catch (IllegalArgumentException ignored) {
                // broken entry: skipped
            }
        }
        return economy;
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt) {
        NbtCompound all = new NbtCompound();
        for (Map.Entry<UUID, long[]> e : accounts.entrySet()) {
            NbtCompound p = new NbtCompound();
            p.putLong("cash", e.getValue()[CASH]);
            p.putLong("bank", e.getValue()[BANK]);
            p.putLong("coins", e.getValue()[COINS]);
            NbtCompound owned = new NbtCompound();
            Map<String, Integer> mine = cases.get(e.getKey());
            if (mine != null) {
                for (Map.Entry<String, Integer> c : mine.entrySet()) {
                    if (c.getValue() > 0) {
                        owned.putInt(c.getKey(), c.getValue());
                    }
                }
            }
            p.put("cases", owned);
            all.put(e.getKey().toString(), p);
        }
        nbt.put("accounts", all);
        return nbt;
    }

    private long[] account(UUID id) {
        return accounts.computeIfAbsent(id, k -> new long[3]);
    }

    public long cash(UUID id) {
        return account(id)[CASH];
    }

    public long bank(UUID id) {
        return account(id)[BANK];
    }

    /** CraftCoin: the donate currency. */
    public long coins(UUID id) {
        return account(id)[COINS];
    }

    public void setCash(UUID id, long value) {
        account(id)[CASH] = Math.max(0, Math.min(LIMIT, value));
        markDirty();
    }

    public void setBank(UUID id, long value) {
        account(id)[BANK] = Math.max(0, Math.min(LIMIT, value));
        markDirty();
    }

    public void setCoins(UUID id, long value) {
        account(id)[COINS] = Math.max(0, Math.min(LIMIT, value));
        markDirty();
    }

    public int caseCount(UUID id, String caseId) {
        Map<String, Integer> mine = cases.get(id);
        return mine == null ? 0 : mine.getOrDefault(caseId, 0);
    }

    /** Adds (or, with a negative amount, removes) cases; the amount never goes below zero. */
    public void addCases(UUID id, String caseId, int amount) {
        Map<String, Integer> mine = cases.computeIfAbsent(id, k -> new HashMap<>());
        int value = (int) Math.max(0, Math.min(1_000_000L, (long) mine.getOrDefault(caseId, 0) + amount));
        if (value == 0) {
            mine.remove(caseId);
        } else {
            mine.put(caseId, value);
        }
        account(id);                    // make sure the player has a record to save the cases with
        markDirty();
    }

    public void sync(ServerPlayerEntity player) {
        UUID id = player.getUuid();
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeLong(cash(id));
        buf.writeLong(bank(id));
        buf.writeLong(coins(id));
        Map<String, Integer> mine = cases.getOrDefault(id, Map.of());
        buf.writeVarInt(mine.size());
        for (Map.Entry<String, Integer> e : mine.entrySet()) {
            buf.writeString(e.getKey(), 32);
            buf.writeVarInt(e.getValue());
        }
        ServerPlayNetworking.send(player, SYNC_PACKET, buf);
    }
}
