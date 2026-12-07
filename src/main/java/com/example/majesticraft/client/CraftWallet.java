package com.example.majesticraft.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** What the client knows about CraftCoin and the cases: filled by the packets of the server (see MajesticraftClient). */
public final class CraftWallet {
    /** One prize that dropped for somebody on the server (shown in the strip over the cases). */
    public record Drop(String player, String caseId, int index) {
    }

    /**
     * Where the "Пополнить" buttons lead (a donate page of the server). Empty: the payment is not connected yet and
     * the menu says so; CraftCoin can be given with /craftcoin give.
     */
    public static String donateUrl = "";

    public static long coins = 0;
    public static final Map<String, Integer> cases = new HashMap<>();
    /** Newest first. */
    public static final List<Drop> drops = new ArrayList<>();

    private static final int MAX_DROPS = 24;

    private CraftWallet() {
    }

    public static int owned(String caseId) {
        return cases.getOrDefault(caseId, 0);
    }

    public static void addDrop(Drop drop) {
        drops.add(0, drop);
        while (drops.size() > MAX_DROPS) {
            drops.remove(drops.size() - 1);
        }
    }

    public static void clear() {
        coins = 0;
        cases.clear();
        drops.clear();
    }
}
