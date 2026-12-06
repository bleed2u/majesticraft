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

/** Cash and bank account of every player, saved with the world and sent to the client for the HUD. */
public final class Economy extends PersistentState {
    /** Server -> client: cash and bank (two longs). */
    public static final Identifier SYNC_PACKET = MajesticraftMod.id("economy");
    public static final long LIMIT = 1_000_000_000_000L;

    private final Map<UUID, long[]> accounts = new HashMap<>();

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
                economy.accounts.put(UUID.fromString(key), new long[]{p.getLong("cash"), p.getLong("bank")});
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
            p.putLong("cash", e.getValue()[0]);
            p.putLong("bank", e.getValue()[1]);
            all.put(e.getKey().toString(), p);
        }
        nbt.put("accounts", all);
        return nbt;
    }

    private long[] account(UUID id) {
        return accounts.computeIfAbsent(id, k -> new long[2]);
    }

    public long cash(UUID id) {
        return account(id)[0];
    }

    public long bank(UUID id) {
        return account(id)[1];
    }

    public void setCash(UUID id, long value) {
        account(id)[0] = Math.max(0, Math.min(LIMIT, value));
        markDirty();
    }

    public void setBank(UUID id, long value) {
        account(id)[1] = Math.max(0, Math.min(LIMIT, value));
        markDirty();
    }

    public void sync(ServerPlayerEntity player) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeLong(cash(player.getUuid()));
        buf.writeLong(bank(player.getUuid()));
        ServerPlayNetworking.send(player, SYNC_PACKET, buf);
    }
}
