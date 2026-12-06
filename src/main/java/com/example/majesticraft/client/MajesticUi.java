package com.example.majesticraft.client;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/** Colours and small drawing helpers shared by the mod's own list screens (worlds, servers). */
final class MajesticUi {
    static final int PINK = 0xFFFF2D6E;
    /** Same dark panel as in the settings. */
    static final int PANEL = 0xCC000000;
    static final int HOVER = 0xE02A2D31;
    static final int SELECTED = 0xF03A3F45;
    static final int LIGHT = 0xFFEFEFEF;
    static final int TEXT = 0xFFFFFFFF;
    static final int TEXT_DIM = 0xFF9A9A9A;
    static final int TEXT_OFF = 0xFF5E5E5E;

    private static final Identifier BACKGROUND = new Identifier("majesticraft", "textures/gui/menu/background.png");
    private static final int BACKGROUND_W = 1672;
    private static final int BACKGROUND_H = 941;

    private MajesticUi() {
    }

    /** The same picture and shading as the main menu. */
    static void backdrop(DrawContext c, int width, int height, int fadeFrom) {
        drawCover(c, BACKGROUND, BACKGROUND_W, BACKGROUND_H, 0, 0, width, height);
        c.fill(0, 0, width, height, 0x50000000);
        c.fillGradient(0, fadeFrom, width, height, 0x00000000, 0xB0000000);
    }

    /** Fills the rectangle with the picture (aspect kept, the overflow is cropped). */
    static void drawCover(DrawContext c, Identifier id, int tw, int th, int x0, int y0, int x1, int y1) {
        int w = x1 - x0;
        int h = y1 - y0;
        float panel = w / (float) h;
        float source = tw / (float) th;
        float rw = tw;
        float rh = th;
        if (source > panel) {
            rw = th * panel;
        } else {
            rh = tw / panel;
        }
        c.drawTexture(id, x0, y0, w, h, (tw - rw) / 2.0F, (th - rh) / 2.0F, Math.round(rw), Math.round(rh), tw, th);
    }

    /** A flat button like a settings row: dark, lit white under the mouse. */
    static void button(DrawContext c, TextRenderer tr, int x0, int y0, int x1, int y1, Text label,
                       boolean enabled, boolean hover, boolean primary) {
        boolean lit = enabled && hover;
        c.fill(x0, y0, x1, y1, lit ? LIGHT : PANEL);
        if (primary && enabled) {
            c.fill(x0, y1 - 2, x1, y1, PINK);
        }
        String text = tr.trimToWidth(label.getString(), Math.max(8, x1 - x0 - 8));
        int color = !enabled ? TEXT_OFF : lit ? 0xFF111111 : TEXT;
        c.drawText(tr, text, (x0 + x1 - tr.getWidth(text)) / 2, y0 + (y1 - y0 - 8) / 2, color, false);
    }

    /** A pink square with a letter, used where an entry has no picture of its own. */
    static void badge(DrawContext c, TextRenderer tr, int x, int y, int size, String name) {
        c.fill(x, y, x + size, y + size, PINK);
        String letter = name == null || name.isBlank() ? "?" : name.trim().substring(0, 1).toUpperCase();
        c.drawText(tr, letter, x + (size - tr.getWidth(letter)) / 2, y + (size - 8) / 2, 0xFFFFFFFF, false);
    }
}
