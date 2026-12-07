package com.example.majesticraft.economy;

import java.util.List;
import java.util.Random;

/**
 * The cases of the shop: bought for CraftCoin, opened for a random prize. The catalog is used on both sides: the
 * server rolls and pays, the client only draws (it receives the index of the prize in {@link Case#loot()}).
 */
public final class CaseCatalog {
    /** Colour of the strip over a prize; the weights below decide how often a prize drops. */
    public enum Rarity {
        COMMON(0xFF4CC38A, "Обычный", "Common"),
        RARE(0xFF4DA3FF, "Редкий", "Rare"),
        EPIC(0xFFB06BFF, "Эпический", "Epic"),
        LEGENDARY(0xFFFFC83D, "Легендарный", "Legendary");

        public final int color;
        public final String ru;
        public final String en;

        Rarity(int color, String ru, String en) {
            this.color = color;
            this.ru = ru;
            this.en = en;
        }
    }

    /**
     * A prize: an item stack ({@code item} is an id) or, when {@code item} is null, cash in game dollars.
     * {@code ru} / {@code en} are only used for cash prizes; items show their own name.
     */
    public record Reward(Rarity rarity, int weight, String item, int count, long cash, String ru, String en) {
        public boolean isCash() {
            return item == null;
        }
    }

    public record Case(String id, String ru, String en, String ruInfo, String enInfo, long price, List<Reward> loot) {
        public int totalWeight() {
            int sum = 0;
            for (Reward r : loot) {
                sum += r.weight();
            }
            return sum;
        }

        /** Index of a random prize in {@link #loot()}, by weight. */
        public int roll(Random random) {
            int pick = random.nextInt(totalWeight());
            for (int i = 0; i < loot.size(); i++) {
                pick -= loot.get(i).weight();
                if (pick < 0) {
                    return i;
                }
            }
            return loot.size() - 1;
        }
    }

    private static Reward item(Rarity rarity, int weight, String id, int count) {
        return new Reward(rarity, weight, id, count, 0, null, null);
    }

    private static Reward cash(Rarity rarity, int weight, long amount) {
        return new Reward(rarity, weight, null, 1, amount, "$" + grouped(amount), "$" + grouped(amount));
    }

    private static String grouped(long value) {
        String digits = Long.toString(value);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < digits.length(); i++) {
            if (i > 0 && (digits.length() - i) % 3 == 0) {
                out.append(' ');
            }
            out.append(digits.charAt(i));
        }
        return out.toString();
    }

    public static final List<Case> CASES = List.of(
            new Case("common", "Обычный кейс", "Common case",
                    "Материалы, еда и немного наличных. Хороший старт для новичка.",
                    "Materials, food and a little cash. A good start for a newcomer.", 200, List.of(
                    item(Rarity.COMMON, 30, "minecraft:iron_ingot", 16),
                    item(Rarity.COMMON, 26, "minecraft:gold_ingot", 8),
                    item(Rarity.COMMON, 26, "minecraft:cooked_beef", 16),
                    cash(Rarity.COMMON, 20, 1_000),
                    item(Rarity.RARE, 14, "minecraft:emerald", 6),
                    item(Rarity.RARE, 12, "minecraft:diamond", 3),
                    item(Rarity.RARE, 10, "minecraft:ender_pearl", 4),
                    item(Rarity.RARE, 10, "majesticraft:revolver_ammo", 24),
                    cash(Rarity.RARE, 8, 5_000),
                    item(Rarity.EPIC, 5, "minecraft:golden_apple", 3),
                    item(Rarity.EPIC, 4, "minecraft:diamond", 10),
                    item(Rarity.LEGENDARY, 1, "minecraft:netherite_ingot", 1))),
            new Case("weapons", "Оружейный кейс", "Weapons case",
                    "Оружие, патроны и броня. Шанс выбить Carbine Rifle.",
                    "Weapons, ammo and armor. A chance to drop the Carbine Rifle.", 600, List.of(
                    item(Rarity.COMMON, 30, "majesticraft:revolver_ammo", 24),
                    item(Rarity.COMMON, 30, "majesticraft:rifle_ammo", 60),
                    item(Rarity.COMMON, 20, "minecraft:iron_chestplate", 1),
                    item(Rarity.COMMON, 16, "minecraft:shield", 1),
                    item(Rarity.RARE, 14, "majesticraft:revolver", 1),
                    item(Rarity.RARE, 12, "minecraft:diamond_chestplate", 1),
                    item(Rarity.RARE, 10, "majesticraft:rifle_ammo", 150),
                    item(Rarity.EPIC, 6, "majesticraft:m4a4", 1),
                    item(Rarity.EPIC, 5, "minecraft:netherite_chestplate", 1),
                    item(Rarity.LEGENDARY, 2, "minecraft:netherite_ingot", 4))),
            new Case("money", "Денежный кейс", "Cash case",
                    "Наличные в игровых долларах: от мелочи до крупного куша.",
                    "Cash in game dollars: from small change to a big jackpot.", 300, List.of(
                    cash(Rarity.COMMON, 32, 500),
                    cash(Rarity.COMMON, 28, 1_500),
                    cash(Rarity.RARE, 20, 5_000),
                    cash(Rarity.RARE, 12, 12_000),
                    cash(Rarity.EPIC, 6, 35_000),
                    cash(Rarity.LEGENDARY, 2, 100_000),
                    item(Rarity.COMMON, 12, "minecraft:gold_ingot", 12),
                    item(Rarity.RARE, 8, "minecraft:emerald", 16))),
            new Case("premium", "Премиум кейс", "Premium case",
                    "Редкие предметы: тотемы, элитры, незерит и многое другое.",
                    "Rare items: totems, elytra, netherite and more.", 500, List.of(
                    item(Rarity.COMMON, 28, "minecraft:experience_bottle", 32),
                    item(Rarity.COMMON, 24, "minecraft:emerald_block", 4),
                    item(Rarity.RARE, 18, "minecraft:diamond", 16),
                    item(Rarity.RARE, 14, "minecraft:enchanted_golden_apple", 2),
                    item(Rarity.RARE, 12, "minecraft:diamond_block", 3),
                    item(Rarity.EPIC, 8, "minecraft:totem_of_undying", 1),
                    item(Rarity.EPIC, 6, "minecraft:netherite_ingot", 2),
                    item(Rarity.EPIC, 5, "minecraft:netherite_pickaxe", 1),
                    item(Rarity.LEGENDARY, 2, "minecraft:elytra", 1),
                    item(Rarity.LEGENDARY, 1, "minecraft:nether_star", 1))));

    private CaseCatalog() {
    }

    public static Case find(String id) {
        for (Case c : CASES) {
            if (c.id().equals(id)) {
                return c;
            }
        }
        return null;
    }
}
