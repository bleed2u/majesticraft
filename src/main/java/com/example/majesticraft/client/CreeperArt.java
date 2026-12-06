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

    private static final String[] LETTER_M = {
            "X.....X",
            "XX...XX",
            "X.X.X.X",
            "X..X..X",
            "X.....X",
            "X.....X",
            "X.....X"};

    /** The badge of the bottom bar: a pink square with a white pixel "M" (Majesticraft). */
    static void drawWhite(DrawContext c, int x, int y, int size) {
        c.fill(x, y, x + size, y + size, 0xFFFF2D6E);
        int cell = Math.max(1, size / 9);
        int ox = x + (size - cell * 7) / 2;
        int oy = y + (size - cell * 7) / 2;
        for (int gy = 0; gy < 7; gy++) {
            for (int gx = 0; gx < 7; gx++) {
                if (LETTER_M[gy].charAt(gx) == 'X') {
                    c.fill(ox + gx * cell, oy + gy * cell, ox + (gx + 1) * cell, oy + (gy + 1) * cell, 0xFFFFFFFF);
                }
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
