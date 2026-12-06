package com.example.majesticraft.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;

import java.io.InputStream;
import java.nio.file.Files;

/**
 * Everything dark and pink: the start-up loading screen, the world loading / saving screens and the logo used in the
 * menus. The text of the start-up screen is a PNG, not a font: while the game is still loading its resources the
 * fonts are not ready yet and any text would be drawn as empty boxes.
 */
public final class LoadingScreenArt {
    private static final int PINK = 0xFF2D6E;
    private static final int BACKGROUND = 0x121212;

    private static final class Art {
        final Identifier id;
        final NativeImageBackedTexture texture;
        final int width;
        final int height;

        Art(String name, boolean pixelated) throws Exception {
            id = new Identifier("majesticraft", "loading_" + name);
            try (InputStream in = Files.newInputStream(FabricLoader.getInstance().getModContainer("majesticraft")
                    .orElseThrow().findPath("assets/majesticraft/loading/" + name + ".png").orElseThrow())) {
                NativeImage image = NativeImage.read(in);
                width = image.getWidth();
                height = image.getHeight();
                texture = new NativeImageBackedTexture(image);
            }
            texture.setFilter(!pixelated, false);                  // pixel art must stay sharp: no smoothing
        }
    }

    private static Art logo;
    private static Art pixelLogo;
    private static Art disclaimer;
    private static boolean failed;

    private LoadingScreenArt() {
    }

    private static int col(int rgb, float alpha) {
        return ((int) (MathHelper.clamp(alpha, 0.0F, 1.0F) * 255.0F) << 24) | (rgb & 0xFFFFFF);
    }

    private static Art load(String name, boolean pixelated) {
        try {
            Art art = new Art(name, pixelated);
            return art;
        } catch (Exception e) {
            failed = true;
            return null;
        }
    }

    /** Draws a picture scaled to the given width; returns its drawn height. */
    private static int blit(DrawContext c, Art art, int x, int y, int width, float alpha) {
        int height = Math.round(width * art.height / (float) art.width);
        // registered again on every frame: the texture manager may have dropped it while resources reloaded
        MinecraftClient.getInstance().getTextureManager().registerTexture(art.id, art.texture);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, MathHelper.clamp(alpha, 0.0F, 1.0F));
        c.drawTexture(art.id, x, y, width, height, 0.0F, 0.0F, art.width, art.height, art.width, art.height);
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        return height;
    }

    /** Draws a pixel-art picture with every texel as {@code scale} x {@code scale} GUI pixels (stays sharp). */
    private static void blitPixels(DrawContext c, Art art, int x, int y, int scale, float alpha) {
        MinecraftClient.getInstance().getTextureManager().registerTexture(art.id, art.texture);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, MathHelper.clamp(alpha, 0.0F, 1.0F));
        c.drawTexture(art.id, x, y, art.width * scale, art.height * scale, 0.0F, 0.0F, art.width, art.height,
                art.width, art.height);
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** The biggest whole number of GUI pixels per texel with which the picture is not wider than {@code maxWidth}. */
    private static int pixelScale(Art art, float maxWidth, int min, int max) {
        return MathHelper.clamp((int) (maxWidth / art.width), min, max);
    }

    /** The logo in the game's own pixel font, used on the loading screens (the menus keep the smooth logo). */
    private static Art pixelLogoArt() {
        if (pixelLogo == null && !failed) {
            pixelLogo = load("logo_pixel", true);
        }
        return pixelLogo;
    }

    private static Art logoArt() {
        if (logo == null && !failed) {
            logo = load("logo", false);
        }
        return logo;
    }

    /** Height / width of the logo picture. */
    public static float logoAspect() {
        Art art = logoArt();
        return art == null ? 0.18F : art.height / (float) art.width;
    }

    /** The "Majesticraft" logo (white letters, pink dot on the "i") with the given height; returns its width. */
    public static int drawLogo(DrawContext c, int x, int y, int height, float fade) {
        Art art = logoArt();
        if (art == null) {
            return 0;
        }
        int width = Math.round(height * art.width / (float) art.height);
        try {
            blit(c, art, x, y, width, fade);
        } catch (RuntimeException e) {
            logo = null;                                           // re-created on the next frame
        }
        return width;
    }

    /** Width of {@link #drawPixelLogo} for the same height (0 if the picture is missing). */
    public static int pixelLogoWidth(int height) {
        Art art = pixelLogoArt();
        return art == null ? 0 : art.width * Math.max(1, Math.round(height / (float) art.height));
    }

    /** The pixel-font logo for the menus, about {@code height} GUI pixels tall; returns its width. */
    public static int drawPixelLogo(DrawContext c, int x, int y, int height) {
        Art art = pixelLogoArt();
        if (art == null) {
            return 0;
        }
        int k = Math.max(1, Math.round(height / (float) art.height));
        try {
            blitPixels(c, art, x, y, k, 1.0F);
        } catch (RuntimeException e) {
            pixelLogo = null;
        }
        return art.width * k;
    }

    // ------------------------------------------------------------ start-up screen

    public static void draw(DrawContext c, float progress, float fade) {
        if (fade < 0.02F) {
            return;
        }
        int w = c.getScaledWindowWidth();
        int h = c.getScaledWindowHeight();
        c.fill(0, 0, w, h, col(BACKGROUND, fade));
        if (disclaimer == null && !failed) {
            disclaimer = load("disclaimer", true);
        }
        Art lg = pixelLogoArt();
        Art ds = disclaimer;
        int cx = w / 2;
        int logoK = lg == null ? 1 : pixelScale(lg, Math.min(w * 0.28F, 200.0F), 2, 4);
        int logoH = lg == null ? 0 : lg.height * logoK;
        int discK = ds == null ? 1 : pixelScale(ds, w * 0.85F, 1, 3);
        int discH = ds == null ? 0 : ds.height * discK;
        int total = logoH + 18 + discH + 22 + 4;
        int y = h / 2 - total / 2;
        try {
            if (lg != null) {
                blitPixels(c, lg, cx - lg.width * logoK / 2, y, logoK, fade);
            }
            y += logoH + 18;
            if (ds != null) {
                blitPixels(c, ds, cx - ds.width * discK / 2, y, discK, fade);
            }
        } catch (RuntimeException e) {
            pixelLogo = null;
            disclaimer = null;
        }
        y += discH + 22;
        bar(c, cx, y, (int) Math.min(w * 0.5F, 280.0F), MathHelper.clamp(progress, 0.0F, 1.0F), fade);
    }

    private static void bar(DrawContext c, int cx, int y, int width, float progress, float fade) {
        int x0 = cx - width / 2;
        c.fill(x0, y, x0 + width, y + 4, col(0x2B2B2B, fade));
        c.fill(x0, y, x0 + Math.round(width * progress), y + 4, col(PINK, fade));
    }

    // ------------------------------------------------------------ loading / saving a world

    /** Same look for the screens that load, save or connect: logo, a line of text and a running pink bar. */
    public static void drawWorld(DrawContext c, Text label, Text hint) {
        MinecraftClient mc = MinecraftClient.getInstance();
        int w = c.getScaledWindowWidth();
        int h = c.getScaledWindowHeight();
        c.fill(0, 0, w, h, 0xFF000000 | BACKGROUND);
        int cx = w / 2;
        Art lg = pixelLogoArt();
        int logoK = lg == null ? 1 : pixelScale(lg, Math.min(w * 0.28F, 200.0F), 2, 4);
        int logoH = lg == null ? 0 : lg.height * logoK;
        int y = h / 2 - (logoH + 14 + 11 + 14 + 4) / 2;
        if (lg != null) {
            try {
                blitPixels(c, lg, cx - lg.width * logoK / 2, y, logoK, 1.0F);
            } catch (RuntimeException e) {
                pixelLogo = null;                                  // re-created on the next frame
            }
        }
        y += logoH + 14;
        c.drawCenteredTextWithShadow(mc.textRenderer, label, cx, y, 0xFF8A8A8A);
        y += 11 + 14;
        int width = (int) Math.min(w * 0.5F, 280.0F);
        int x0 = cx - width / 2;
        c.fill(x0, y, x0 + width, y + 4, 0xFF2B2B2B);
        float t = (Util.getMeasuringTimeMs() % 1400L) / 1400.0F;       // a running segment
        int seg = width / 4;
        int sx = x0 + Math.round((width + seg) * t) - seg;
        c.fill(Math.max(x0, sx), y, Math.min(x0 + width, sx + seg), y + 4, 0xFF000000 | PINK);
        if (hint != null) {
            c.drawCenteredTextWithShadow(mc.textRenderer, hint, cx, y + 16, 0xFF5E5E5E);
        }
    }
}
