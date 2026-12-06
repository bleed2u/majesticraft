package com.example.majesticraft.inventory;

import com.example.majesticraft.MajesticraftMod;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.FoodComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * Server side of the grid inventory. Moving, splitting and dropping stacks goes through the vanilla slot clicks
 * (see GridInventoryScreen); only two things need their own packets:
 * <ul>
 *   <li>"use" a consumable straight from a slot (the vanilla eating needs the item in the hand and a held key);</li>
 *   <li>pick up an item lying on the ground that is shown in the "Surroundings" panel.</li>
 * </ul>
 */
public final class InventoryActions {
    /** Client -> server: use the stack in this player inventory slot (varint slot). */
    public static final Identifier USE_PACKET = MajesticraftMod.id("inv_use");
    /** Client -> server: pick up this item entity (varint entity id). */
    public static final Identifier PICKUP_PACKET = MajesticraftMod.id("inv_pickup");

    private static final double PICKUP_RANGE = 6.0;

    private InventoryActions() {
    }

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(USE_PACKET, (server, player, handler, buf, sender) -> {
            int slot = buf.readVarInt();
            server.execute(() -> use(player, slot));
        });
        ServerPlayNetworking.registerGlobalReceiver(PICKUP_PACKET, (server, player, handler, buf, sender) -> {
            int entityId = buf.readVarInt();
            server.execute(() -> pickup(player, entityId));
        });
    }

    /** Food, potions and milk are consumed at once. Everything else is handled on the client (equip / take in hand). */
    public static boolean isConsumable(ItemStack stack) {
        return !stack.isEmpty() && (stack.isFood() || stack.isOf(Items.POTION) || stack.isOf(Items.MILK_BUCKET));
    }

    private static void use(ServerPlayerEntity player, int slot) {
        PlayerInventory inventory = player.getInventory();
        if (player.isSpectator() || !player.isAlive() || slot < 0 || slot >= inventory.size()) {
            return;
        }
        ItemStack stack = inventory.getStack(slot);
        if (!isConsumable(stack)) {
            return;
        }
        if (stack.isFood()) {
            FoodComponent food = stack.getItem().getFoodComponent();
            if (food != null && !player.canConsume(food.isAlwaysEdible())) {
                player.sendMessage(Text.translatable("inv.majesticraft.not_hungry"), true);
                return;
            }
        }
        ItemStack result = stack.finishUsing(player.getWorld(), player);
        if (result != stack) {
            if (stack.isEmpty()) {
                inventory.setStack(slot, result);        // bowl, glass bottle, bucket ...
            } else {
                inventory.offerOrDrop(result);
            }
        }
        if (inventory.getStack(slot).isEmpty()) {
            inventory.setStack(slot, ItemStack.EMPTY);
        }
        player.currentScreenHandler.sendContentUpdates();
    }

    private static void pickup(ServerPlayerEntity player, int entityId) {
        if (player.isSpectator() || !player.isAlive()) {
            return;
        }
        Entity entity = player.getWorld().getEntityById(entityId);
        if (!(entity instanceof ItemEntity item) || !item.isAlive() || player.squaredDistanceTo(item) > PICKUP_RANGE * PICKUP_RANGE) {
            return;
        }
        item.setPickupDelay(0);              // the player asked for it explicitly
        item.onPlayerCollision((PlayerEntity) player);
    }
}
