package com.example.majesticraft.economy;

import java.util.List;

/** Payment cards of the "Валюта" page: CraftCoin is exchanged for cash (game dollars). Checked again on the server. */
public final class CurrencyCatalog {
    /** {@code art} is the name of the card picture in textures/gui/menu/cards. */
    public record Pack(String id, String ru, String en, String art, long coins, long cash, int bonusPercent) {
    }

    public static final List<Pack> PACKS = List.of(
            new Pack("card_red", "Красная карта", "Red card", "red", 500, 50_000, 0),
            new Pack("card_cyan", "Бирюзовая карта", "Cyan card", "cyan", 2_000, 210_000, 5),
            new Pack("card_black", "Чёрная карта", "Black card", "black", 10_000, 1_100_000, 10),
            new Pack("card_silver", "Серебряная карта", "Silver card", "silver", 40_000, 4_600_000, 15),
            new Pack("card_gold", "Золотая карта", "Gold card", "gold", 100_000, 12_000_000, 20),
            new Pack("card_teal", "Изумрудная карта", "Emerald card", "teal", 200_000, 25_000_000, 25));

    private CurrencyCatalog() {
    }

    public static Pack find(String id) {
        for (Pack p : PACKS) {
            if (p.id().equals(id)) {
                return p;
            }
        }
        return null;
    }
}
