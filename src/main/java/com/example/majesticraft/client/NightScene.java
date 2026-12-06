package com.example.majesticraft.client;

import net.minecraft.client.gui.DrawContext;

/** A dark night street with blocky palm trees: the default main menu background. */
final class NightScene {
    private static final double[][] PALMS = {
            // x (fraction of the width), height (fraction of the screen height), lean, far (0 = near, 1 = far)
            {0.015, 0.78, 1, 0}, {0.075, 0.60, -1, 1}, {0.135, 0.70, 1, 1},
            {0.30, 0.46, 1, 1}, {0.68, 0.48, -1, 1},
            {0.865, 0.68, -1, 1}, {0.93, 0.80, 1, 0}, {0.985, 0.62, -1, 0}};

    private NightScene() {
    }

    static void draw(DrawContext c, int w, int h) {
        c.fillGradient(0, 0, w, h, 0xFF08080A, 0xFF1B1B1E);
        // a faint haze around the horizon in the middle
        int horizon = (int) (h * 0.66);
        c.fillGradient(w / 5, horizon - h / 4, w - w / 5, horizon, 0x00FFFFFF, 0x16FFFFFF);
        // the street and its wet reflection
        int road = (int) (h * 0.80);
        c.fill(0, horizon, w, h, 0xFF0C0C0E);
        c.fillGradient(0, road, w, h, 0xFF121214, 0xFF060607);
        c.fillGradient(w / 4, road, w - w / 4, h, 0x12FFFFFF, 0x00FFFFFF);

        int block = Math.max(3, h / 54);
        for (int pass = 1; pass >= 0; pass--) {                      // far trees first
            for (double[] p : PALMS) {
                if ((int) p[3] == pass) {
                    int color = pass == 1 ? 0xFF0F0F11 : 0xFF040405;
                    palm(c, (int) (w * p[0]), horizon + (pass == 1 ? h / 30 : h / 12), (int) (h * p[1]), block,
                            (int) p[2], color);
                }
            }
        }
    }

    private static void palm(DrawContext c, int baseX, int baseY, int height, int b, int lean, int color) {
        int segments = Math.max(4, height / b);
        int x = baseX;
        int topY = baseY;
        for (int i = 0; i < segments; i++) {
            int y = baseY - (i + 1) * b;
            if (i > 0 && i % 5 == 0) {
                x += lean * b;                                      // the trunk bends in steps, like blocks
            }
            c.fill(x, y, x + b, y + b, color);
            topY = y;
        }
        int tx = x;
        // fronds: drooping arms to both sides, plus two upright ones
        for (int dir = -1; dir <= 1; dir += 2) {
            for (int k = 1; k <= 6; k++) {
                int fx = tx + dir * k * b;
                int fy = topY + (int) ((k * k * 0.22 - k * 0.95) * b);
                c.fill(Math.min(fx, fx + b * dir), fy, Math.max(fx, fx + b * dir), fy + b, color);
                if (k > 2) {
                    c.fill(Math.min(fx, fx + b * dir), fy + b, Math.max(fx, fx + b * dir), fy + 2 * b, color);
                }
            }
            c.fill(tx + dir * b, topY - b, tx + dir * b + b, topY, color);
            c.fill(tx + dir * 2 * b, topY - b - b / 2, tx + dir * 2 * b + b, topY - b / 2, color);
        }
        c.fill(tx, topY - b, tx + b, topY, color);
        c.fill(tx, topY - 2 * b, tx + b, topY - b, color);
    }
}
