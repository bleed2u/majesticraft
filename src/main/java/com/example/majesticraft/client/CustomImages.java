package com.example.majesticraft.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * Pictures the player can replace: PNG files in {@code <game folder>/config/majesticraft/}
 * ({@code side.png} - the picture next to the release notes, {@code background.png} - the main menu background).
 */
public final class CustomImages {
    public static final class Image {
        final Identifier id;
        final int width;
        final int height;
        final long modified;

        Image(Identifier id, int width, int height, long modified) {
            this.id = id;
            this.width = width;
            this.height = height;
            this.modified = modified;
        }
    }

    private static final Map<String, Image> CACHE = new HashMap<>();

    private CustomImages() {
    }

    public static Path folder() {
        return FabricLoader.getInstance().getConfigDir().resolve("majesticraft");
    }

    /** The picture, or null when the file does not exist (or is not a valid PNG). Reloaded when the file changes. */
    public static Image get(String name) {
        Path file = folder().resolve(name + ".png");
        try {
            Files.createDirectories(folder());
            if (!Files.isRegularFile(file)) {
                forget(name);
                return null;
            }
            long modified = Files.getLastModifiedTime(file).toMillis();
            Image cached = CACHE.get(name);
            if (cached != null && cached.modified == modified) {
                return cached;
            }
            forget(name);
            try (InputStream in = Files.newInputStream(file)) {
                NativeImage image = NativeImage.read(in);
                Identifier id = new Identifier("majesticraft", "custom_" + name);
                MinecraftClient.getInstance().getTextureManager().registerTexture(id, new NativeImageBackedTexture(image));
                Image loaded = new Image(id, image.getWidth(), image.getHeight(), modified);
                CACHE.put(name, loaded);
                return loaded;
            }
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static void forget(String name) {
        Image old = CACHE.remove(name);
        if (old != null) {
            MinecraftClient.getInstance().getTextureManager().destroyTexture(old.id);
        }
    }

    /** Draws the picture so that it fills the rectangle completely (the overflow is cropped, aspect is kept). */
    public static void drawCover(DrawContext c, Image img, int x0, int y0, int x1, int y1) {
        int w = x1 - x0;
        int h = y1 - y0;
        float panel = w / (float) h;
        float source = img.width / (float) img.height;
        float rw = img.width;
        float rh = img.height;
        if (source > panel) {
            rw = img.height * panel;
        } else {
            rh = img.width / panel;
        }
        float u = (img.width - rw) / 2.0F;
        float v = (img.height - rh) / 2.0F;
        c.drawTexture(img.id, x0, y0, w, h, u, v, Math.round(rw), Math.round(rh), img.width, img.height);
    }
}
