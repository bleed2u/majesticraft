package com.example.majesticraft.client.inv;

import com.example.majesticraft.client.CustomImages;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Where every stack of the main inventory lies in the grid. The stacks themselves stay in the vanilla inventory
 * (so pick-up, crafting, reloading and the server all keep working); this class only remembers a position and a
 * rotation for each of the slots {@link Slots#GRID_FIRST}..{@link Slots#GRID_LAST}. The layout is checked every frame
 * ({@link #reconcile}): new stacks are put in the first free place, vanished ones are forgotten, and anything that
 * no longer fits (item changed, overlap) is placed again.
 */
public final class InvLayout {
    public static final int COLS = 6;

    public record Placement(int x, int y, boolean rot, String item) {
    }

    private static final Map<Integer, Placement> PLACED = new HashMap<>();
    /** Suggested places for slots whose item is about to change (after a swap), tried before the first free place. */
    private static final Map<Integer, Placement> PREFERRED = new HashMap<>();
    private static boolean dirty;

    private InvLayout() {
    }

    public static String idOf(ItemStack stack) {
        return Registries.ITEM.getId(stack.getItem()).toString();
    }

    public static Placement get(int slot) {
        return PLACED.get(slot);
    }

    public static void set(int slot, Placement placement) {
        PLACED.put(slot, placement);
        dirty = true;
    }

    public static void prefer(int slot, Placement placement) {
        if (placement != null) {
            PREFERRED.put(slot, placement);
        }
    }

    // ------------------------------------------------------------ geometry

    private static boolean inBounds(int x, int y, int w, int h) {
        return x >= 0 && y >= 0 && w > 0 && h > 0 && x + w <= COLS;
    }

    private static boolean isFree(BitSet occupied, int x, int y, int w, int h) {
        for (int j = y; j < y + h; j++) {
            for (int i = x; i < x + w; i++) {
                if (occupied.get(j * COLS + i)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static void mark(BitSet occupied, int x, int y, int w, int h) {
        for (int j = y; j < y + h; j++) {
            for (int i = x; i < x + w; i++) {
                occupied.set(j * COLS + i);
            }
        }
    }

    /** First free place for the stack in a grid that is already partly filled (rows are unlimited). */
    public static Placement autoPlace(BitSet occupied, ItemStack stack) {
        int[] normal = ItemInfo.dims(stack, false);
        int[] turned = ItemInfo.dims(stack, true);
        String id = idOf(stack);
        for (int y = 0; y < 400; y++) {
            for (int x = 0; x < COLS; x++) {
                if (inBounds(x, y, normal[0], normal[1]) && isFree(occupied, x, y, normal[0], normal[1])) {
                    return new Placement(x, y, false, id);
                }
                if ((turned[0] != normal[0]) && inBounds(x, y, turned[0], turned[1])
                        && isFree(occupied, x, y, turned[0], turned[1])) {
                    return new Placement(x, y, true, id);
                }
            }
        }
        return new Placement(0, 0, false, id);
    }

    public static void mark(BitSet occupied, Placement p, ItemStack stack) {
        int[] d = ItemInfo.dims(stack, p.rot());
        mark(occupied, p.x(), p.y(), d[0], d[1]);
    }

    // ------------------------------------------------------------ keeping the layout valid

    public static void reconcile(PlayerInventory inventory) {
        BitSet occupied = new BitSet();
        List<Integer> unplaced = new ArrayList<>();
        for (int slot = Slots.GRID_FIRST; slot <= Slots.GRID_LAST; slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (stack.isEmpty()) {
                if (PLACED.remove(slot) != null) {
                    dirty = true;
                }
                continue;
            }
            Placement p = PLACED.get(slot);
            if (p != null && p.item().equals(idOf(stack))) {
                int[] d = ItemInfo.dims(stack, p.rot());
                if (inBounds(p.x(), p.y(), d[0], d[1]) && isFree(occupied, p.x(), p.y(), d[0], d[1])) {
                    mark(occupied, p.x(), p.y(), d[0], d[1]);
                    continue;
                }
            }
            PLACED.remove(slot);
            unplaced.add(slot);
        }
        for (int slot : unplaced) {
            ItemStack stack = inventory.getStack(slot);
            String id = idOf(stack);
            Placement chosen = null;
            Placement wish = PREFERRED.remove(slot);
            if (wish != null) {
                for (boolean rot : new boolean[]{wish.rot(), !wish.rot()}) {
                    int[] d = ItemInfo.dims(stack, rot);
                    if (inBounds(wish.x(), wish.y(), d[0], d[1]) && isFree(occupied, wish.x(), wish.y(), d[0], d[1])) {
                        chosen = new Placement(wish.x(), wish.y(), rot, id);
                        break;
                    }
                }
            }
            if (chosen == null) {
                chosen = autoPlace(occupied, stack);
            }
            mark(occupied, chosen, stack);
            PLACED.put(slot, chosen);
            dirty = true;
        }
        PREFERRED.keySet().removeIf(slot -> inventory.getStack(slot).isEmpty() && slot >= Slots.GRID_FIRST);
    }

    /**
     * Which stack lies in the way: -1 nothing (the place is free), -2 more than one stack, otherwise the slot of the
     * only stack. {@code ignoreSlot} is the stack that is being moved itself.
     */
    public static int overlapping(PlayerInventory inventory, int ignoreSlot, int x, int y, int w, int h) {
        int found = -1;
        for (Map.Entry<Integer, Placement> entry : PLACED.entrySet()) {
            int slot = entry.getKey();
            ItemStack stack = inventory.getStack(slot);
            if (slot == ignoreSlot || stack.isEmpty()) {
                continue;
            }
            Placement p = entry.getValue();
            int[] d = ItemInfo.dims(stack, p.rot());
            boolean overlap = x < p.x() + d[0] && x + w > p.x() && y < p.y() + d[1] && y + h > p.y();
            if (overlap) {
                found = found == -1 ? slot : -2;
            }
        }
        return found;
    }

    public static boolean fitsInBounds(int x, int y, int w, int h) {
        return inBounds(x, y, w, h);
    }

    /** Number of grid rows in use (lowest occupied row + 1). */
    public static int usedRows(PlayerInventory inventory) {
        int rows = 0;
        for (Map.Entry<Integer, Placement> entry : PLACED.entrySet()) {
            ItemStack stack = inventory.getStack(entry.getKey());
            if (!stack.isEmpty()) {
                rows = Math.max(rows, entry.getValue().y() + ItemInfo.dims(stack, entry.getValue().rot())[1]);
            }
        }
        return rows;
    }

    /** First empty slot of the grid part of the inventory, or -1 when it is full. */
    public static int freeSlot(PlayerInventory inventory) {
        for (int slot = Slots.GRID_FIRST; slot <= Slots.GRID_LAST; slot++) {
            if (inventory.getStack(slot).isEmpty()) {
                return slot;
            }
        }
        return -1;
    }

    /** The slot whose stack covers the given grid cell, or -1. */
    public static int slotAt(PlayerInventory inventory, int cellX, int cellY) {
        for (Map.Entry<Integer, Placement> entry : PLACED.entrySet()) {
            ItemStack stack = inventory.getStack(entry.getKey());
            if (stack.isEmpty()) {
                continue;
            }
            Placement p = entry.getValue();
            int[] d = ItemInfo.dims(stack, p.rot());
            if (cellX >= p.x() && cellX < p.x() + d[0] && cellY >= p.y() && cellY < p.y() + d[1]) {
                return entry.getKey();
            }
        }
        return -1;
    }

    public static double totalWeight(PlayerInventory inventory) {
        double sum = 0.0;
        for (int i = 0; i < inventory.size(); i++) {
            sum += ItemInfo.totalWeight(inventory.getStack(i));
        }
        return sum;
    }

    // ------------------------------------------------------------ saving

    private static Path file() {
        return CustomImages.folder().resolve("inventory_layout.json");
    }

    public static void load() {
        try {
            Path file = file();
            if (!Files.isRegularFile(file)) {
                return;
            }
            JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            for (Map.Entry<String, com.google.gson.JsonElement> entry : root.entrySet()) {
                JsonObject o = entry.getValue().getAsJsonObject();
                PLACED.put(Integer.parseInt(entry.getKey()), new Placement(o.get("x").getAsInt(), o.get("y").getAsInt(),
                        o.get("rot").getAsBoolean(), o.get("item").getAsString()));
            }
        } catch (IOException | RuntimeException e) {
            PLACED.clear();     // a broken file only costs the old arrangement
        }
    }

    public static void saveIfDirty() {
        if (!dirty) {
            return;
        }
        dirty = false;
        try {
            JsonObject root = new JsonObject();
            for (Map.Entry<Integer, Placement> entry : PLACED.entrySet()) {
                JsonObject o = new JsonObject();
                o.addProperty("x", entry.getValue().x());
                o.addProperty("y", entry.getValue().y());
                o.addProperty("rot", entry.getValue().rot());
                o.addProperty("item", entry.getValue().item());
                root.add(String.valueOf(entry.getKey()), o);
            }
            Files.createDirectories(file().getParent());
            Files.writeString(file(), root.toString());
        } catch (IOException | RuntimeException e) {
            // not fatal: the layout is just not remembered
        }
    }
}
