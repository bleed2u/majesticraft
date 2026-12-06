package com.example.majesticraft.client.inv;

/** Index maths between PlayerInventory slots and the slot ids of the vanilla PlayerScreenHandler. */
public final class Slots {
    /** Quick slots (keys 1, 2, 3) are the first three vanilla hotbar slots. */
    public static final int QUICK_COUNT = 3;
    /** The grid shows the main inventory slots from here on (the rest of the hotbar is plain storage now). */
    public static final int GRID_FIRST = 3;
    public static final int GRID_LAST = 35;

    public static final int FEET = 36;
    public static final int LEGS = 37;
    public static final int CHEST = 38;
    public static final int HEAD = 39;
    public static final int OFFHAND = 40;

    private Slots() {
    }

    /** PlayerInventory index -> slot id in PlayerScreenHandler. */
    public static int handler(int inv) {
        if (inv < 9) {
            return 36 + inv;            // hotbar
        }
        if (inv < 36) {
            return inv;                 // main inventory
        }
        if (inv == OFFHAND) {
            return 45;
        }
        return 44 - inv;                // armor: 36 (boots) -> 8 ... 39 (helmet) -> 5
    }
}
