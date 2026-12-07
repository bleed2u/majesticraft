package com.example.majesticraft.economy;

import java.util.List;

/** What can be bought for cash in the F2 menu (checked again on the server). */
public final class ShopCatalog {
    public record Entry(String id, String ru, String en, long price, int count, boolean weapon) {
    }

    public static final List<Entry> ENTRIES = List.of(
            new Entry("majesticraft:revolver", "Revolver MK2", "Revolver MK2", 2500, 1, true),
            new Entry("majesticraft:m4a4", "Carbine Rifle", "Carbine Rifle", 7500, 1, true),
            new Entry("majesticraft:special_carbine", "Special Carbine", "Special Carbine", 12000, 1, true),
            new Entry("majesticraft:revolver_ammo", "Патроны для револьвера (12 шт.)", "Revolver ammo (12)", 120, 12, false),
            new Entry("majesticraft:rifle_ammo", "Патроны для Carbine Rifle (30 шт.)", "Carbine ammo (30)", 250, 30, false));

    private ShopCatalog() {
    }

    public static Entry find(String id) {
        for (Entry e : ENTRIES) {
            if (e.id().equals(id)) {
                return e;
            }
        }
        return null;
    }
}
