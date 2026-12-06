package com.example.majesticraft.client;

import net.minecraft.client.gui.DrawContext;

/**
 * Draws the crosshair of {@link CrosshairConfig}, centred on (cx, cy). The shape is first built as a small coverage
 * mask (0..1 per GUI pixel); circles are sampled 6x6 times per pixel, so they are really round and have smooth edges
 * instead of the stair-stepped "octagon" a row-by-row ring gives.
 */
public final class CrosshairRenderer {
    /** Mask half-size: the biggest crosshair (gap 12 + size 20 + a thick outline) fits easily. */
    private static final int R = 48;
    private static final int N = R * 2 + 1;
    private static final int SAMPLES = 6;

    private CrosshairRenderer() {
    }

    public static void draw(DrawContext c, int cx, int cy) {
        int size = CrosshairConfig.size;
        int t = CrosshairConfig.thickness;
        int gap = CrosshairConfig.gap;
        float[][] mask = new float[N][N];                          // [row][column], centre pixel at (R, R)
        switch (CrosshairConfig.style) {
            case DOT -> square(mask, Math.max(2, size / 3 + t - 1));
            case CROSS -> {
                rect(mask, -size, -t / 2, size + 1, -t / 2 + t);
                rect(mask, -t / 2, -size, -t / 2 + t, -t / 2);
                rect(mask, -t / 2, -t / 2 + t, -t / 2 + t, size + 1);
            }
            case GAP_CROSS -> arms(mask, size, t, gap, true);
            case T_SHAPE -> arms(mask, size, t, gap, false);
            case CIRCLE -> ring(mask, size + 0.5F, t);
            case CIRCLE_DOT -> {
                ring(mask, size + 0.5F, t);
                disc(mask, Math.max(2, t + 1) / 2.0F);
            }
        }
        int alpha = Math.round(255 * CrosshairConfig.opacity / 100.0F);
        int rgb = CrosshairConfig.red << 16 | CrosshairConfig.green << 8 | CrosshairConfig.blue;
        if (CrosshairConfig.outline) {
            for (int y = 1; y < N - 1; y++) {                       // outline first, so it never covers the fill
                for (int x = 1; x < N - 1; x++) {
                    float m = 0.0F;
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dx = -1; dx <= 1; dx++) {
                            m = Math.max(m, mask[y + dy][x + dx]);
                        }
                    }
                    int a = Math.round(alpha * 0.65F * m);
                    if (a > 0) {
                        c.fill(cx + x - R, cy + y - R, cx + x - R + 1, cy + y - R + 1, a << 24);
                    }
                }
            }
        }
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                int a = Math.round(alpha * mask[y][x]);
                if (a > 0) {
                    c.fill(cx + x - R, cy + y - R, cx + x - R + 1, cy + y - R + 1, a << 24 | rgb);
                }
            }
        }
    }

    /** Fills the pixels [x0, x1) x [y0, y1) (relative to the centre pixel) completely. */
    private static void rect(float[][] mask, int x0, int y0, int x1, int y1) {
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                mask[y + R][x + R] = 1.0F;
            }
        }
    }

    private static void square(float[][] mask, int side) {
        int x = -side / 2;
        rect(mask, x, x, x + side, x + side);
    }

    /** Four arms (three for the T shape: no upper one) of the given length, starting {@code gap} from the centre. */
    private static void arms(float[][] mask, int size, int t, int gap, boolean top) {
        int a = t / 2;
        rect(mask, -gap - size, -a, -gap, -a + t);                  // left
        rect(mask, gap + 1, -a, gap + 1 + size, -a + t);            // right
        rect(mask, -a, gap + 1, -a + t, gap + 1 + size);            // bottom
        if (top) {
            rect(mask, -a, -gap - size, -a + t, -gap);              // top
        }
    }

    /** A ring whose middle line has the given radius, measured from the middle of the centre pixel. */
    private static void ring(float[][] mask, float radius, int thickness) {
        float outer = radius + thickness / 2.0F;
        float inner = Math.max(0.0F, radius - thickness / 2.0F);
        shape(mask, inner, outer);
    }

    private static void disc(float[][] mask, float radius) {
        shape(mask, 0.0F, radius);
    }

    /** Coverage of the area inner <= distance < outer from the middle of the centre pixel. */
    private static void shape(float[][] mask, float inner, float outer) {
        int reach = (int) Math.ceil(outer) + 1;
        float in2 = inner * inner;
        float out2 = outer * outer;
        for (int py = -reach; py <= reach; py++) {
            for (int px = -reach; px <= reach; px++) {
                int hit = 0;
                for (int sy = 0; sy < SAMPLES; sy++) {
                    for (int sx = 0; sx < SAMPLES; sx++) {
                        float x = px + (sx + 0.5F) / SAMPLES - 0.5F;     // pixel (0, 0) is centred on the origin
                        float y = py + (sy + 0.5F) / SAMPLES - 0.5F;
                        float d2 = x * x + y * y;
                        if (d2 >= in2 && d2 < out2) {
                            hit++;
                        }
                    }
                }
                float cov = hit / (float) (SAMPLES * SAMPLES);
                int yy = py + R;
                int xx = px + R;
                if (yy >= 0 && yy < N && xx >= 0 && xx < N) {
                    mask[yy][xx] = Math.max(mask[yy][xx], cov);
                }
            }
        }
    }
}
