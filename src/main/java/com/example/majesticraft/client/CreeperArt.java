package com.example.majesticraft.client;

import net.minecraft.client.gui.DrawContext;

/** The creeper face, drawn with plain rectangles (no textures needed). */
final class CreeperArt {
    private static final String[] FACE = {
            "........",
            ".XX..XX.",
            ".XX..XX.",
            "...XX...",
            "..XXXX..",
            "..XXXX..",
            "..X..X..",
            "........"};

    private CreeperArt() {
    }

    private static boolean feature(int cx, int cy, int cells) {
        return FACE[cy * 8 / cells].charAt(cx * 8 / cells) == 'X';
    }

    /** Small white face (the "logo" of the bottom bar): a white head with the face cut out of it. */
    static void drawWhite(DrawContext c, int x, int y, int size) {
        for (int gy = 0; gy < 8; gy++) {
            for (int gx = 0; gx < 8; gx++) {
                int color = feature(gx, gy, 8) ? 0xFF15161A : 0xFFF2F2F2;
                c.fill(x + gx * size / 8, y + gy * size / 8, x + (gx + 1) * size / 8, y + (gy + 1) * size / 8, color);
            }
        }
    }

    /** Big green face with a mottled skin, like the real texture. */
    static void drawGreen(DrawContext c, int x, int y, int size) {
        int cells = 16;
        for (int gy = 0; gy < cells; gy++) {
            for (int gx = 0; gx < cells; gx++) {
                int color;
                if (feature(gx, gy, cells)) {
                    color = 0xFF0B0C0B;
                } else {
                    int n = ((gx * 73856093) ^ (gy * 19349663)) & 15;
                    color = 0xFF000000 | ((0x2C + n * 2) << 16) | ((0x8A + n * 5) << 8) | (0x2C + n * 2);
                }
                c.fill(x + gx * size / cells, y + gy * size / cells,
                        x + (gx + 1) * size / cells, y + (gy + 1) * size / cells, color);
            }
        }
    }
}
